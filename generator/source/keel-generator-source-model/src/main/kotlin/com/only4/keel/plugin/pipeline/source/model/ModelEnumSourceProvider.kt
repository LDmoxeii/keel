package com.only4.keel.plugin.pipeline.source.model

import com.only4.keel.model.loader.KeelModel
import com.only4.keel.plugin.pipeline.api.EnumManifestSnapshot
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.api.SourceSnapshot

/** 模型里的 `types.kind: enum` 作为共享枚举声明。 */
class ModelEnumSourceProvider(model: KeelModel) : ModelSourceProvider(model, Companion) {
    companion object : Factory("model-enum", ::ModelEnumSourceProvider)

    override fun collect(config: ProjectConfig): SourceSnapshot =
        EnumManifestSnapshot(id = "model", declarations = ModelTypeProjection.enums(model))
}
