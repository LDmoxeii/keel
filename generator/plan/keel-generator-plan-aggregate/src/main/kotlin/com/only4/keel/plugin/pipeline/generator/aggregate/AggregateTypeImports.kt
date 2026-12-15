package com.only4.keel.plugin.pipeline.generator.aggregate

import com.only4.keel.plugin.pipeline.api.CanonicalModel
import com.only4.keel.plugin.pipeline.api.FieldModel

/** Only fully bound model values can bypass the ambiguous short-name import guard. */
internal fun CanonicalModel.qualifiedValues(fields: List<FieldModel>): Set<String> {
    val bindings = fields.mapNotNull { it.typeBinding }.toSet()
    return valueObjects.asSequence()
        .filter { it.modelElementId != null && it.definition.identity.fqn in bindings }
        .groupBy { it.name }
        .values.filter { it.size > 1 }
        .flatten().mapTo(mutableSetOf()) { it.definition.identity.fqn }
}

internal fun aggregateTypeImports(vararg types: String?): List<String> =
    types
        .filterNotNull()
        .flatMap { type -> aggregateTypeImports(type) }
        .distinct()

internal fun aggregateTypeImports(type: String): List<String> =
    aggregateRenderedType(type).imports

internal data class AggregateRenderedType(
    val renderedType: String,
    val imports: List<String>,
)

internal fun aggregateRenderedType(type: String, qualified: Set<String> = emptySet()): AggregateRenderedType {
    if (type in qualified) return AggregateRenderedType(type, emptyList())
    val normalized = type.removeSuffix("?").trim()
    val rawType = normalized.substringBefore("<")
    val genericSuffix = normalized.removePrefix(rawType)
    val shortType = rawType.substringAfterLast(".")
    return when {
        rawType == "UUID" ->
            AggregateRenderedType("UUID", listOf("java.util.UUID"))

        rawType == "java.util.UUID" ->
            AggregateRenderedType(rawType, emptyList())

        "." !in rawType ->
            AggregateRenderedType(normalized, emptyList())

        rawType.startsWith("kotlin.") || rawType.startsWith("java.lang.") ->
            AggregateRenderedType(shortType + genericSuffix, emptyList())

        else ->
            AggregateRenderedType(shortType + genericSuffix, listOf(rawType))
    }
}

internal fun aggregateRenderedTypeWithModelImports(
    model: CanonicalModel,
    type: String,
    qualified: Set<String>,
): AggregateRenderedType {
    val rendered = aggregateRenderedType(type, qualified)
    return rendered.copy(
        imports = (rendered.imports + aggregateStrongIdImports(model, listOf(type))).distinct()
    )
}
