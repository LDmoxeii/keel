package com.only4.keel.plugin.pipeline.generator.design

import com.only4.keel.plugin.pipeline.api.ArtifactOutputKind
import com.only4.keel.plugin.pipeline.api.ConflictPolicy
import com.only4.keel.plugin.pipeline.api.PipelineExecutionLane
import com.only4.keel.plugin.pipeline.api.PipelinePublicTasks
import com.only4.keel.plugin.pipeline.api.ArtifactLayoutResolver
import com.only4.keel.plugin.pipeline.api.ArtifactPlanItem
import com.only4.keel.plugin.pipeline.api.ArtifactOwnership
import com.only4.keel.plugin.pipeline.api.CanonicalModel
import com.only4.keel.plugin.pipeline.api.GeneratorProvider
import com.only4.keel.plugin.pipeline.api.PipelineCapabilityDescriptor
import com.only4.keel.plugin.pipeline.api.ProjectConfig

class DesignEndpointArtifactPlanner : GeneratorProvider {
    override val id: String = "endpoint"
    override val descriptor: PipelineCapabilityDescriptor = designDescriptor(
        providerId = id,
        displayName = "Endpoint Generator",
        tacticalCarrier = "Endpoint",
        boundaries = runtimeDesignBoundaries(providerOwned = true),
    ).copy(
        executionLanes = listOf(PipelineExecutionLane.AUTHORING, PipelineExecutionLane.GENERATED_SOURCE),
        tasks = listOf(PipelinePublicTasks.PLAN, PipelinePublicTasks.GENERATE, PipelinePublicTasks.GENERATE_SOURCES),
        outputKinds = listOf(ArtifactOutputKind.CHECKED_IN_SOURCE, ArtifactOutputKind.GENERATED_SOURCE),
    )

    override fun plan(config: ProjectConfig, model: CanonicalModel): List<ArtifactPlanItem> {
        val blocks = model.designBlocks.filter { block -> block.selects(id) }
        if (blocks.isEmpty()) {
            return emptyList()
        }

        val contractRoot = config.requireModuleRoot("contract") {
            blocks.map { it.endpointTypeName() }.sorted().joinToString()
        }
        val artifactLayout = ArtifactLayoutResolver(config.basePackage, config.artifactLayout)

        val bindings = blocks.mapNotNull { block ->
            val route = block.httpRoute ?: return@mapNotNull null
            require(route.method in setOf("GET", "POST", "PUT", "PATCH", "DELETE")) {
                "Unsupported Endpoint HTTP method '${route.method}' for ${block.operationName}"
            }
            val adapter = config.requireModuleRoot("adapter") { "${block.endpointTypeName()}HttpBinding" }
            val pkg = artifactLayout.designEndpointHandlerPackage(block.packageName)
            val type = block.endpointTypeName()
            val owner = "${artifactLayout.designEndpointPackage(block.packageName)}.$type"
            ArtifactPlanItem(
                generatorId = id,
                moduleRole = "adapter",
                templateId = "design/endpoint-http.kt.peb",
                outputPath = artifactLayout.generatedKotlinSourcePath(adapter, pkg, "${type}HttpBinding"),
                context = mapOf(
                    "packageName" to pkg,
                    "imports" to buildList {
                        add(owner)
                        add("com.only4.keel.ddd.endpoint.http.EndpointMvcBinding")
                        if (block.fields.isEmpty()) add("com.only4.keel.ddd.endpoint.http.EndpointMvcRequestMapper")
                        if (route.noResponseBody) add("com.only4.keel.ddd.endpoint.http.EndpointMvcResponsePolicy")
                        add("org.springframework.context.annotation.Bean")
                        add("org.springframework.context.annotation.Configuration")
                        add("org.springframework.http.HttpMethod")
                    },
                    "owner" to owner,
                    "type" to type,
                    "method" to route.method,
                    "pathLiteral" to route.path.toKotlinStringLiteral(),
                    "hasInput" to block.fields.isNotEmpty(),
                    "noBody" to route.noResponseBody,
                ),
                origin = block.artifactOrigin(),
                conflictPolicy = ConflictPolicy.OVERWRITE,
                outputKind = ArtifactOutputKind.GENERATED_SOURCE,
                resolvedOutputRoot = artifactLayout.generatedKotlinSourceRoot(adapter),
                ownership = ArtifactOwnership.OWNED,
            )
        }
        return bindings + blocks.map { block ->
            val typeName = block.endpointTypeName()
            val packageName = artifactLayout.designEndpointPackage(block.packageName)
            val renderModel = DesignPayloadRenderModelFactory.createForEndpointBlock(
                packageName = packageName,
                block = block,
            )

            ArtifactPlanItem(
                generatorId = id,
                moduleRole = "contract",
                templateId = "design/endpoint.kt.peb",
                outputPath = artifactLayout.kotlinSourcePath(contractRoot, packageName, typeName),
                context = renderModel.toContextMap() + mapOf(
                    "buildingBlock" to block.buildingBlockContext(id),
                    "operationName" to block.operationName,
                    "operationNameKotlinStringLiteral" to block.operationName.toKotlinStringLiteral(),
                ),
                origin = block.artifactOrigin(),
                conflictPolicy = config.templates.conflictPolicy,
                ownership = ArtifactOwnership.ANNOTATED,
            )
        }
    }
}
