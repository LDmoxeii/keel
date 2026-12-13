package com.only4.keel.model.loader

import java.nio.file.Path

/**
 * 装配并规范化后的完整模型。
 */
class KeelModel(
    val project: ProjectSpec,
    val contexts: Map<String, ContextSpec>,
    val aggregates: Map<String, AggregateSpec>,
    val operations: Map<String, OperationSpec>,
    val events: Map<String, EventSpec>,
    val endpoints: Map<String, EndpointSpec>,
    val types: Map<String, TypeSpec>,
    val sources: List<Path>,
    val extensions: List<ModelExtension> = emptyList(),
) {
    fun canonicalYaml(): String = CanonicalYaml.render(this)
}

/** The contribution owns the entire object or list below its key. */
data class ModelExtension(
    val extensionId: String,
    val contributionId: String,
    val file: String,
    val content: Any,
) {
    val path: String get() = "extensions.$extensionId.$contributionId"
}
