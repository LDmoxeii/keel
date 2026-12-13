package com.only4.keel.plugin.pipeline.source.model

import com.only4.keel.model.loader.KeelModel
import com.only4.keel.plugin.pipeline.api.PipelineCapabilityDescriptor
import com.only4.keel.plugin.pipeline.api.PipelineCapabilityKind
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.api.SourceProvider
import com.only4.keel.plugin.pipeline.api.SourceSnapshot

/** 模型里的聚合作为表快照输入。 */
class ModelSchemaSourceProvider(
    private val model: KeelModel,
) : SourceProvider {
    val extensions get() = model.extensions
    val hasAggregates: Boolean get() = model.aggregates.isNotEmpty()

    override val id: String = "model-schema"

    override val descriptor: PipelineCapabilityDescriptor =
        PipelineCapabilityDescriptor.identityOnly(id, PipelineCapabilityKind.SOURCE)

    override fun collect(config: ProjectConfig): SourceSnapshot =
        ModelSchemaProjection.project(model)
}
