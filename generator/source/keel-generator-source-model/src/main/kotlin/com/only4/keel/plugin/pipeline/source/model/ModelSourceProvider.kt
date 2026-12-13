package com.only4.keel.plugin.pipeline.source.model

import com.only4.keel.model.loader.KeelModel
import com.only4.keel.plugin.pipeline.api.PipelineCapabilityDescriptor
import com.only4.keel.plugin.pipeline.api.PipelineCapabilityKind
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.api.SourceProvider

/** 描述符不依赖模型实例；四种投影都消费同一组由模型加载器选中的切片。 */
abstract class ModelSourceProvider(
    protected val model: KeelModel,
    factory: Factory,
) : SourceProvider {
    open class Factory(id: String, val create: (KeelModel) -> ModelSourceProvider) {
        val descriptor = PipelineCapabilityDescriptor.identityOnly(id, PipelineCapabilityKind.SOURCE)
    }

    final override val descriptor = factory.descriptor
    final override val id = descriptor.providerId
    final override fun localInputPaths(config: ProjectConfig): List<String> = model.sources.map { it.toString() }
}
