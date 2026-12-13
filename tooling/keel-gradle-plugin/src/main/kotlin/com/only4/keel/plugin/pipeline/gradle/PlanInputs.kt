package com.only4.keel.plugin.pipeline.gradle

import com.only4.keel.model.loader.KeelModel
import com.only4.keel.model.loader.KeelModelLoader
import com.only4.keel.model.loader.ModelException
import com.only4.keel.plugin.pipeline.agent.AgentHashing
import com.only4.keel.plugin.pipeline.agent.AgentIdentity
import com.only4.keel.plugin.pipeline.api.PlanEvidence
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.api.SourceProvider
import com.only4.keel.plugin.pipeline.config.KeelConfigLoader
import org.gradle.api.Project
import java.io.File

/** 分析通道可独立运行；模型缺失或格式有误时，不把模型投影列为可用来源。 */
internal fun optionalModel(project: Project): KeelModel? = try {
    KeelModelLoader.load(project.projectDir.toPath())
} catch (_: ModelException) {
    null
}

internal fun inputProviders(model: KeelModel?): Map<String, SourceProvider> =
    (model?.let(::builtInAuthoringSourceProviders).orEmpty() + builtInAnalysisSourceProviders()).associateBy { it.id }

internal fun planEvidence(
    project: Project,
    config: ProjectConfig,
    model: KeelModel? = optionalModel(project),
): PlanEvidence {
    val identity = AgentIdentity()
    val inputs = collectLocalInputs(project, config, inputProviders(model))
    return PlanEvidence(
        configurationIdentity = identity.configurationIdentity(config),
        localInputIdentity = inputs.ordinary.takeIf { it.isNotEmpty() }?.let(identity::localInputIdentity),
        containsLiveExternalInput = false,
    )
}

/** 计划与快照按同一口径取证。多种投影共享模型切片，只在本次采集内复用文件内容。 */
internal fun collectLocalInputs(
    project: Project,
    config: ProjectConfig,
    sourceProviders: Map<String, SourceProvider>,
): CollectedLocalInputs {
    val root = project.rootProject.projectDir.canonicalFile.toPath()
    val content = mutableMapOf<String, ByteArray>()
    fun read(locations: List<String>): Map<String, ByteArray> = buildMap {
        for (location in locations) {
            val input = project.file(location)
            val files = if (input.isDirectory) input.walkTopDown() else sequenceOf(input)
            for (file in files.filter(File::isFile)) {
                val target = file.canonicalFile.toPath()
                val path = if (target.startsWith(root)) {
                    root.relativize(target).toString().replace('\\', '/')
                } else {
                    "external/${AgentHashing.sha256(target.toString()).take(12)}/${file.name}"
                }
                put(path, content.getOrPut(path) { file.readBytes() })
            }
        }
    }
    val bySource = sourceProviders.filterKeys { isSourceInputsConfigured(config, it) }
        .mapValues { (_, provider) -> read(provider.localInputPaths(config)) }
    val common = listOf(KeelConfigLoader.FILE_NAME) + config.templates.overrideDirs +
        listOfNotNull(config.typeRegistry.registryFile.takeIf { it.isNotBlank() })
    read(common)
    return CollectedLocalInputs(bySource = bySource, ordinary = content, analysis = content)
}

internal data class CollectedLocalInputs(
    val bySource: Map<String, Map<String, ByteArray>>,
    val ordinary: Map<String, ByteArray>,
    val analysis: Map<String, ByteArray>,
)

internal fun sameLocalInputState(
    first: CollectedLocalInputs,
    second: CollectedLocalInputs,
): Boolean {
    fun CollectedLocalInputs.entries(): Map<String, ByteArray> = buildMap {
        bySource.toSortedMap().forEach { (sourceId, inputs) ->
            inputs.toSortedMap().forEach { (path, bytes) ->
                put("source/$sourceId/$path", bytes)
            }
        }
        ordinary.toSortedMap().forEach { (path, bytes) -> put("ordinary/$path", bytes) }
        analysis.toSortedMap().forEach { (path, bytes) -> put("analysis/$path", bytes) }
    }

    val firstEntries = first.entries()
    val secondEntries = second.entries()
    return firstEntries.keys == secondEntries.keys && firstEntries.all { (path, bytes) ->
        bytes.contentEquals(secondEntries.getValue(path))
    }
}
