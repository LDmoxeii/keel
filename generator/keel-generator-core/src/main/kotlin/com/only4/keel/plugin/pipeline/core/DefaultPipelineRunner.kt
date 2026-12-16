package com.only4.keel.plugin.pipeline.core

import com.only4.keel.plugin.pipeline.api.ArtifactAddonId
import com.only4.keel.plugin.pipeline.api.ArtifactLayoutResolver
import com.only4.keel.plugin.pipeline.api.ArtifactModelInput
import com.only4.keel.plugin.pipeline.api.ArtifactAddonContext
import com.only4.keel.plugin.pipeline.api.ArtifactAddonProvider
import com.only4.keel.plugin.pipeline.api.ArtifactPlanItem
import com.only4.keel.plugin.pipeline.api.ArtifactOutputKind
import com.only4.keel.plugin.pipeline.api.ConflictPolicy
import com.only4.keel.plugin.pipeline.api.ContractLayout
import com.only4.keel.plugin.pipeline.api.PipelineDiagnostics
import com.only4.keel.plugin.pipeline.api.GeneratorProvider
import com.only4.keel.plugin.pipeline.api.PipelineResult
import com.only4.keel.plugin.pipeline.api.PipelineContributionBinding
import com.only4.keel.plugin.pipeline.api.PipelineCapabilityActivation
import com.only4.keel.plugin.pipeline.api.PipelineRunner
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.api.SourceProvider
import com.only4.keel.plugin.pipeline.renderer.api.ArtifactRenderer
import com.only4.keel.plugin.pipeline.source.model.ModelSchemaSourceProvider
import java.nio.file.Path

class DefaultPipelineRunner(
    private val sources: List<SourceProvider>,
    private val generators: List<GeneratorProvider>,
    private val assembler: CanonicalAssembler,
    private val renderer: ArtifactRenderer,
    private val exporter: ArtifactExporter,
    private val transformPlanItem: (ArtifactPlanItem) -> ArtifactPlanItem = { it },
    private val includePlanItem: (ArtifactPlanItem) -> Boolean = { true },
    artifactAddons: List<PipelineContributionBinding<ArtifactAddonProvider>> = emptyList(),
    private val projectDir: Path? = null,
) : PipelineRunner {
    private val artifactAddons = artifactAddons.sortedWith(compareBy({ it.extensionId }, { it.contribution.id }))

    override fun run(config: ProjectConfig): PipelineResult {
        validateAddonProviders(config)
        val localInputs = declaredAddonInputs(config, artifactAddons).groupBy { it.owner }

        val configuredGeneratorIds = config.generators.keys
        val installedGeneratorIds = generators.map { it.id }.toSet()
        val missingGeneratorIds = configuredGeneratorIds
            .filter { it !in installedGeneratorIds }
            .sorted()
        require(missingGeneratorIds.isEmpty()) {
            "configured generators have no registered providers: ${missingGeneratorIds.joinToString(", ")}"
        }

        val snapshots = sources.map { it.collect(config) }

        val modelSchema = sources.filterIsInstance<ModelSchemaSourceProvider>().firstOrNull()
        val assemblyConfig = KeelPipeline.modelConfig(config, modelSchema?.hasAggregates == true)
        val assembly = assembler.assemble(assemblyConfig, snapshots)
        val model = assembly.model

        val builtInPlanItems = generators
            .filter { generator ->
                when (generator.id) {
                    // A non-model schema still requires explicit aggregate configuration.
                    "aggregate" -> modelSchema?.hasAggregates ?: (generator.id in config.generators)
                    else -> generator.descriptor.activation != PipelineCapabilityActivation.EXPLICIT_CONFIGURATION ||
                        generator.id in config.generators
                }
            }
            .flatMap { it.plan(config, model) }
            .map { ProvenancedPlanItem(it) }

        val inputs = modelSchema?.extensions.orEmpty().groupBy { ArtifactAddonId(it.extensionId, it.contributionId) }
        val installed = artifactAddons.map { ArtifactAddonId(it.extensionId, it.contribution.id) }.toSet()
        val warnings = inputs.filterKeys { it !in installed }.values.flatten().map {
            "${it.file}:${it.path}: artifact add-on not installed"
        }
        val addonPlanItems = artifactAddons.flatMap { binding ->
            val provider = binding.contribution
            val owner = ArtifactAddonId(binding.extensionId, provider.id)
            val files = localInputs[owner].orEmpty().associate { file ->
                file.path to file.read(requireNotNull(projectDir) { "Project directory required for $owner" })
            }
            val providerOptions = config.pipelineExtensions[binding.extensionId]
                ?.contributions
                ?.get(provider.id)
                ?.options
                .orEmpty()
            try {
                provider.plan(
                    ArtifactAddonContext(
                        config = config,
                        model = model,
                        options = providerOptions,
                        localInputs = files,
                        modelInputs = inputs[owner].orEmpty()
                            .map { ArtifactModelInput(it.file, it.path, it.content) },
                    )
                )
            } catch (ex: Exception) {
                throw IllegalStateException(
                    "Addon provider ${provider.id} failed while planning artifacts: ${ex.message}",
                    ex,
                )
            }.also { items ->
                items.forEach { item -> validateAddonTemplateNamespace(item, provider.id) }
            }.map { item -> ProvenancedPlanItem(item, addon = owner) }
        }

        val effective = (builtInPlanItems + addonPlanItems)
            .map { item -> item.copy(planItem = transformPlanItem(item.planItem)) }
            .filter { item -> includePlanItem(item.planItem) }
            .onEach { item ->
                item.addon?.let { addon ->
                    validateAddonTemplateNamespace(item.planItem, addon.contributionId)
                }
            }
        checkOutputOwnership(effective.map { item ->
            val owner = item.addon?.let { "${it.extensionId}/${it.contributionId}" } ?: item.originalGeneratorId
            item.planItem.outputPath to "$owner (${item.planItem.templateId})"
        })
        val planItems = effective.map { resolveConflictPolicy(it, config) }
        val layout = contractLayout(config, planItems)
        val diagnostics = if (layout == null) assembly.diagnostics
            else (assembly.diagnostics ?: PipelineDiagnostics()).copy(contractLayout = layout)

        val renderedArtifacts = renderer.render(planItems, config)
        val writtenPaths = exporter.export(renderedArtifacts)

        return PipelineResult(
            planItems = planItems,
            renderedArtifacts = renderedArtifacts,
            writtenPaths = writtenPaths,
            warnings = warnings + listOfNotNull(layout?.diagnostic()),
            installedAddons = installed,
            diagnostics = diagnostics,
        )
    }

    private fun contractLayout(config: ProjectConfig, items: List<ArtifactPlanItem>): ContractLayout? {
        val artifacts = items.filter { it.moduleRole == "contract" }.map { it.outputPath }.sorted()
        if (artifacts.isEmpty()) return null
        // Programmatic ProjectConfig inputs do not pass through the YAML loader. Compare and report
        // the same slash-separated roots as the source paths, including on non-Windows hosts.
        val root = ArtifactLayoutResolver.joinPath(config.requireModuleRoot("contract"))
        val directory = Path.of(root).normalize()
        val shared = listOf("adapter", "application", "domain", "endpoint-client", "start").filter { role ->
            val path = config.modules[role] ?: return@filter false
            Path.of(ArtifactLayoutResolver.joinPath(path)).normalize() == directory
        }
        return ContractLayout(root, shared, artifacts)
    }

    private fun validateAddonProviders(config: ProjectConfig) {
        val duplicate = artifactAddons
            .groupingBy { it.contribution.id }
            .eachCount()
            .entries
            .firstOrNull { it.value > 1 }
            ?.key

        require(duplicate == null) {
            "duplicate artifact addon provider id: $duplicate"
        }

        config.pipelineExtensions.entries
            .firstOrNull { it.key != it.value.id }
            ?.let { (key, extensionConfig) ->
                throw IllegalArgumentException(
                    "Configured pipeline extension key does not match extension id: $key != ${extensionConfig.id}",
                )
            }
        config.pipelineExtensions.values.forEach { extensionConfig ->
            extensionConfig.contributions.entries
                .firstOrNull { it.key != it.value.id }
                ?.let { (key, contributionConfig) ->
                    throw IllegalArgumentException(
                        "Configured pipeline contribution key does not match contribution id in " +
                            "${extensionConfig.id}: $key != ${contributionConfig.id}",
                    )
                }
        }
    }

    private fun validateAddonTemplateNamespace(item: ArtifactPlanItem, providerId: String) {
        require(safeTemplateId(item.templateId)) { "Invalid template ID: ${item.templateId}" }
        require(item.templateId.startsWith("addons/$providerId/")) {
            "Addon $providerId produced template id outside addons/$providerId/: ${item.templateId}"
        }
    }

    private fun resolveConflictPolicy(item: ProvenancedPlanItem, config: ProjectConfig): ArtifactPlanItem {
        val planItem = item.planItem
        val resolvedConflictPolicy = when {
            planItem.outputKind == ArtifactOutputKind.CHECKED_IN_SOURCE -> ConflictPolicy.SKIP
            item.isBuiltInObservationOutput() -> ConflictPolicy.OVERWRITE
            else -> config.templates.templateConflictPolicies[planItem.templateId] ?: planItem.conflictPolicy
        }

        return planItem.copy(conflictPolicy = resolvedConflictPolicy)
    }

    private fun ProvenancedPlanItem.isBuiltInObservationOutput(): Boolean {
        if (addon != null) {
            return false
        }

        return originalGeneratorId in observationOutputGeneratorIds &&
            originalTemplateId in observationOutputTemplateIds
    }

    private companion object {
        val observationOutputGeneratorIds = setOf("flow")
        val observationOutputTemplateIds = setOf(
            "flow/entry.json.peb",
            "flow/entry.architecture.json.peb",
            "flow/detail.json.peb",
            "flow/detail.architecture.json.peb",
            "flow/index.json.peb",
        )
    }

    private data class ProvenancedPlanItem(
        val planItem: ArtifactPlanItem,
        val addon: ArtifactAddonId? = null,
        val originalGeneratorId: String = planItem.generatorId,
        val originalTemplateId: String = planItem.templateId,
    ) {
        val outputKind: ArtifactOutputKind
            get() = planItem.outputKind
    }
}
