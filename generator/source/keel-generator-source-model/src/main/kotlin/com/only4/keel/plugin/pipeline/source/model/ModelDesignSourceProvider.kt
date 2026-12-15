package com.only4.keel.plugin.pipeline.source.model

import com.only4.keel.model.loader.KeelModel
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.api.SourceSnapshot

/** 模型里的操作、入口与事件作为设计快照输入。 */
class ModelDesignSourceProvider(model: KeelModel) : ModelSourceProvider(model, Companion) {
    companion object : Factory("model-design", ::ModelDesignSourceProvider)

    override fun collect(config: ProjectConfig): SourceSnapshot =
        ModelDesignProjection.project(model, config)
}
