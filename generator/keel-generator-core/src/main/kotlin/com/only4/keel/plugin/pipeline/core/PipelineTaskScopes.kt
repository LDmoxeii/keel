package com.only4.keel.plugin.pipeline.core

import com.only4.keel.plugin.pipeline.api.GeneratorProvider
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.config.KeelConfigException

/**
 * 公开任务各自能看到的能力切面。CLI 与 Gradle 任务共用这里的裁剪规则，
 * 保证同一项目在两个入口渲染出同一批产物。
 */
object PipelineTaskScopes {
    private val sourceTaskGeneratorIds = setOf(
        "command",
        "query",
        "query-handler",
        "capability",
        "capability-handler",
        "endpoint",
        "domain-event",
        "domain-subscriber",
        "domain-service",
        "integration-event",
        "integration-subscriber",
        "types-value-object",
        "aggregate",
    )
    private val generatedSourceTaskGeneratorIds =
        setOf("types-value-object", "aggregate", "endpoint", "endpoint-rpc")

    private val available by lazy {
        (KeelPipeline.authoringGeneratorProviders() + KeelPipeline.analysisGeneratorProviders())
            .mapTo(mutableSetOf(), GeneratorProvider::id)
    }

    // Validate before narrowing: a provider in another lane is fine, an absent one is not.
    fun validateGenerators(config: ProjectConfig) {
        val missing = config.generators.keys.sorted().firstOrNull { it !in available } ?: return
        throw KeelConfigException(
            "generators.$missing",
            "Generator not available. Remove this entry; to use an artifact add-on install its provider " +
                "via keelPipeline (CLI: --plugin) and configure it under pipelineExtensions.",
        )
    }

    fun sourceTaskConfig(config: ProjectConfig): ProjectConfig =
        config.also(::validateGenerators).copy(
            generators = config.generators.filterKeys { it in sourceTaskGeneratorIds },
        )

    fun generatedSourceTaskConfig(config: ProjectConfig): ProjectConfig =
        config.also(::validateGenerators).copy(
            generators = config.generators.filterKeys { it in generatedSourceTaskGeneratorIds },
        )

    fun analysisTaskConfig(config: ProjectConfig): ProjectConfig {
        validateGenerators(config)
        val generatorIds = KeelPipeline.analysisGeneratorProviders().mapTo(linkedSetOf(), GeneratorProvider::id)
        return config.copy(
            generators = config.generators.filterKeys(generatorIds::contains),
        )
    }
}
