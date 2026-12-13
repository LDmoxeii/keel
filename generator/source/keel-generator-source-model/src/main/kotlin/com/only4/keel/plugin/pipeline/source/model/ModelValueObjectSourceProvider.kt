package com.only4.keel.plugin.pipeline.source.model

import com.only4.keel.model.loader.KeelModel
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.api.SourceSnapshot
import com.only4.keel.plugin.pipeline.api.ValueObjectManifestSnapshot

/** 模型里的 `types.kind: value-object` 作为值对象声明。 */
class ModelValueObjectSourceProvider(model: KeelModel) : ModelSourceProvider(model, Companion) {
    companion object : Factory("model-value-object", ::ModelValueObjectSourceProvider)

    override fun collect(config: ProjectConfig): SourceSnapshot =
        ValueObjectManifestSnapshot(
            id = "model",
            declarations = ModelTypeProjection.valueObjects(model, config),
        )
}
