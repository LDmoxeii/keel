package com.only4.keel.plugin.pipeline.source.model

import com.only4.keel.model.loader.FieldType
import com.only4.keel.model.loader.KeelModel
import com.only4.keel.model.loader.TypeKind
import com.only4.keel.model.loader.TypeSpec
import com.only4.keel.plugin.pipeline.api.AggregateNaming
import com.only4.keel.plugin.pipeline.api.ArtifactLayoutResolver
import com.only4.keel.plugin.pipeline.api.CanonicalTypeIdentity
import com.only4.keel.plugin.pipeline.api.CanonicalTypeKind
import com.only4.keel.plugin.pipeline.api.ProjectConfig

/** Project the loader's resolved declaration keys identically for values, columns and messages. */
internal class ModelValueTypes(model: KeelModel, config: ProjectConfig) {
    private val layout by lazy { ArtifactLayoutResolver(config.basePackage, config.artifactLayout) }
    private val sharedPackage = ModelTypeProjection.sharedTypePackage(config)
    val identities = model.types.filterValues { it.kind == TypeKind.VALUE_OBJECT }.toSortedMap()
        .mapValues { (_, type) -> identity(model, type) }
    private val byFqn = identities.keys.groupBy { identities.getValue(it).fqn }.mapValues { (fqn, keys) ->
        require(keys.size == 1) { "duplicate value object $fqn: ${keys.joinToString { "types.$it" }}" }
        keys.single()
    }

    private fun identity(model: KeelModel, type: TypeSpec): CanonicalTypeIdentity {
        val table = type.owner?.let { owner ->
            requireNotNull(model.aggregates.getValue(owner).table) {
                "types.${type.name}: aggregate $owner is missing its table name"
            }
        }
        val pkg = if (table == null) sharedPackage else layout.aggregateEntityPackage(AggregateNaming.tableSegment(table))
        val entity = table?.let(AggregateNaming::entityName)
        require(type.simpleName != entity) {
            "types.${type.name} and aggregates.${type.owner} both declare $pkg.$entity"
        }
        return CanonicalTypeIdentity(pkg, listOf(type.simpleName), CanonicalTypeKind.VALUE_OBJECT, entity)
    }

    fun expression(type: FieldType, path: String): String = when (type) {
        is FieldType.Named -> when (val name = type.name) {
            "uuid", "string", "text" -> "String"
            "json" -> "com.fasterxml.jackson.databind.JsonNode"
            "int" -> "Int"
            "long" -> "Long"
            "boolean" -> "Boolean"
            "decimal" -> "java.math.BigDecimal"
            "date" -> "java.time.LocalDate"
            "datetime" -> "java.time.LocalDateTime"
            else -> {
                require(name !in byFqn) { "$path: native $name conflicts with types.${byFqn.getValue(name)}" }
                identities[name]?.fqn ?: name
            }
        }
        is FieldType.ListOf -> "List<${expression(type.element, path)}>"
        is FieldType.MapOf -> "Map<${expression(type.key, path)}, ${expression(type.value, path)}>"
        is FieldType.AggregateId -> type.text
    }
}

internal fun String.withModelNullability(required: Boolean): String = if (required) this else "$this?"
