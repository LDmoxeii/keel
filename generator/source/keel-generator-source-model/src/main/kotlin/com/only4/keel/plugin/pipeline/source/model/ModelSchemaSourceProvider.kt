package com.only4.keel.plugin.pipeline.source.model

import com.only4.keel.model.loader.KeelModel
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.api.SourceSnapshot

/** 模型里的聚合作为表快照输入。 */
class ModelSchemaSourceProvider(model: KeelModel) : ModelSourceProvider(model, Companion) {
    companion object : Factory("model-schema", ::ModelSchemaSourceProvider)

    val extensions get() = model.extensions
    val hasAggregates: Boolean get() = model.aggregates.isNotEmpty()

    override fun collect(config: ProjectConfig): SourceSnapshot =
        ModelSchemaProjection.project(model, config)
}
