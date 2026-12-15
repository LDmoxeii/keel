package com.only4.keel.model.loader

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ArrayNode
import com.fasterxml.jackson.databind.node.JsonNodeFactory
import com.fasterxml.jackson.databind.node.ObjectNode
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory
import com.fasterxml.jackson.dataformat.yaml.YAMLGenerator

/**
 * 规范化输出：键排序、默认值省略、`fields` / `input` / `output` 保留声明顺序、末尾一个换行。
 */
internal object CanonicalYaml {

    private val factory: JsonNodeFactory = JsonNodeFactory.instance

    private val mapper: ObjectMapper = ObjectMapper(
        YAMLFactory.builder()
            .disable(YAMLGenerator.Feature.WRITE_DOC_START_MARKER)
            .disable(YAMLGenerator.Feature.SPLIT_LINES)
            .enable(YAMLGenerator.Feature.MINIMIZE_QUOTES)
            .build(),
    )

    fun render(model: KeelModel): String {
        // Arbitrary private strings (e.g. "123") must not round-trip as numbers.
        val writer = if (model.extensions.isEmpty()) mapper.writer()
            else mapper.writer().without(YAMLGenerator.Feature.MINIMIZE_QUOTES)
        val text = writer.writeValueAsString(toNode(model))
        return text.trimEnd('\n') + "\n"
    }

    private fun toNode(model: KeelModel): ObjectNode = obj(
        "aggregates" to mapNode(model.aggregates) { aggregateNode(it) },
        "contexts" to mapNode(model.contexts) { contextNode(it) },
        "endpoints" to mapNode(model.endpoints) { endpointNode(it) },
        "events" to mapNode(model.events) { eventNode(it) },
        "extensions" to mapNode(model.extensions.groupBy { it.extensionId }) { contributions ->
            mapNode(contributions.groupBy { it.contributionId }) { inputs ->
                // Top-level declarations are a collection across slices; nested lists are private and ordered.
                val first = inputs.first().content
                if (first is List<*>) {
                    val entries = inputs.flatMap { it.content as List<*> }.map(::privateNode)
                    arrayOfNodes(entries.sortedBy { it.toString() })
                } else privateNode(first)
            }!!
        },
        "operations" to mapNode(model.operations) { operationNode(it) },
        "persistence" to mapNode(model.persistence) { obj("kind" to text(it.wire)) },
        "project" to projectNode(model.project),
        "types" to mapNode(model.types) { typeNode(it) },
    )

    private fun privateNode(value: Any?): JsonNode = when (value) {
        is Map<*, *> -> factory.objectNode().also { node ->
            value.entries.sortedBy { it.key as String }.forEach { (key, item) ->
                node.set<JsonNode>(key as String, privateNode(item))
            }
        }
        is List<*> -> arrayOfNodes(value.map(::privateNode))
        else -> mapper.valueToTree(value)
    }

    private fun projectNode(project: ProjectSpec): ObjectNode = obj(
        "description" to text(project.description),
        "name" to text(project.name),
    )

    private fun contextNode(context: ContextSpec): ObjectNode = obj(
        "description" to text(context.description),
    )

    private fun aggregateNode(aggregate: AggregateSpec): ObjectNode = obj(
        "context" to text(aggregate.context),
        "description" to text(aggregate.description),
        "fields" to fieldMap(aggregate.fields) { fieldNode(it) },
        "indexes" to if (aggregate.indexes.isEmpty()) null else arrayOfNodes(
            aggregate.indexes.distinctBy { it.columns to it.name }.map { columnEntryNode(it.columns, it.name) },
        ),
        "table" to text(aggregate.table),
        "unique" to if (aggregate.unique.isEmpty()) null else arrayOfNodes(
            aggregate.unique.distinctBy { it.columns to it.name }.map { columnEntryNode(it.columns, it.name) },
        ),
    )

    private fun fieldNode(field: FieldSpec): ObjectNode = obj(
        "column" to text(field.column),
        "default" to text(field.defaultValue),
        "description" to text(field.description),
        "allocation" to text(field.allocation),
        "max" to integer(field.max),
        "onDelete" to if (field.onDelete == OnDelete.RESTRICT) null else text(field.onDelete.wire),
        "precision" to integer(field.precision),
        "references" to text(field.references),
        "required" to if (field.required) TRUE else null,
        "scale" to integer(field.scale),
        "type" to text(field.type.text),
    )

    private fun valueFieldNode(field: ValueFieldSpec): ObjectNode = obj(
        "description" to text(field.description),
        "max" to integer(field.max),
        "precision" to integer(field.precision),
        "required" to if (field.required) TRUE else null,
        "scale" to integer(field.scale),
        "type" to text(field.type.text),
    )

    private fun columnEntryNode(columns: List<String>, name: String?): ObjectNode = obj(
        "columns" to arrayOfText(columns),
        "name" to text(name),
    )

    private fun operationNode(operation: OperationSpec): ObjectNode = obj(
        "context" to text(operation.context),
        "description" to text(operation.description),
        "input" to fieldMap(operation.input) { valueFieldNode(it) },
        "kind" to text(operation.kind.wire),
        "output" to if (operation.pageElement != null) null else fieldMap(operation.output) { valueFieldNode(it) },
        "pageElement" to text(operation.pageElement),
        "paging" to if (operation.paging) TRUE else null,
    )

    private fun eventNode(event: EventSpec): ObjectNode = obj(
        "aggregate" to text(event.aggregate),
        "description" to text(event.description),
        "eventName" to text(event.eventName),
        "fields" to fieldMap(event.fields) { valueFieldNode(it) },
        "kind" to text(event.kind.wire),
    )

    private fun endpointNode(endpoint: EndpointSpec): ObjectNode = obj(
        "context" to text(endpoint.context),
        "description" to text(endpoint.description),
        "event" to text(endpoint.event),
        "input" to fieldMap(
            if (endpoint.pageElement == null) endpoint.input else endpoint.input - standardPageParameters.keys,
        ) { valueFieldNode(it) },
        "method" to text(endpoint.method),
        "operationId" to if (endpoint.operationId == null || endpoint.operationId == deriveOperationId(endpoint.name)) {
            null
        } else {
            text(endpoint.operationId)
        },
        "output" to if (endpoint.pageElement != null) null else fieldMap(endpoint.output) { valueFieldNode(it) },
        "pageElement" to text(endpoint.pageElement),
        "path" to text(endpoint.path),
        "responseBody" to text(if (endpoint.noResponseBody) "none" else null),
        "transport" to text(endpoint.transport.wire),
    )

    private fun typeNode(type: TypeSpec): ObjectNode = obj(
        "description" to text(type.description),
        "fields" to fieldMap(type.fields) { valueFieldNode(it) },
        "kind" to text(type.kind.wire),
        "storage" to if (type.kind == TypeKind.ENUM && type.storage == EnumStorage.INT) text(EnumStorage.INT.wire) else null,
        "values" to if (type.values.isEmpty()) null else arrayOfNodes(
            type.values.distinctBy { it.name to it.value }.map { enumValueNode(it) },
        ),
    )

    private fun enumValueNode(value: EnumValueSpec): ObjectNode = obj(
        "description" to text(value.description),
        "name" to text(value.name),
        "value" to integer(value.value),
    )

    /**
     * `fields` / `input` / `output` 是唯一保留声明顺序的映射。
     */
    private fun <T> fieldMap(values: Map<String, T>, render: (T) -> JsonNode): ObjectNode? {
        if (values.isEmpty()) return null
        val node = factory.objectNode()
        values.forEach { (key, value) -> node.set<JsonNode>(key, render(value)) }
        return node
    }

    private fun <T> mapNode(values: Map<String, T>, render: (T) -> JsonNode): ObjectNode? {
        if (values.isEmpty()) return null
        val node = factory.objectNode()
        values.toSortedMap().forEach { (key, value) -> node.set<JsonNode>(key, render(value)) }
        return node
    }

    private fun arrayOfNodes(values: List<JsonNode>): ArrayNode {
        val node = factory.arrayNode()
        values.forEach { node.add(it) }
        return node
    }

    private fun arrayOfText(values: List<String>): ArrayNode {
        val node = factory.arrayNode()
        values.forEach { node.add(it) }
        return node
    }

    private fun obj(vararg entries: Pair<String, JsonNode?>): ObjectNode {
        val node = factory.objectNode()
        entries.filter { it.second != null }
            .sortedBy { it.first }
            .forEach { node.set<JsonNode>(it.first, it.second) }
        return node
    }

    private fun text(value: String?): JsonNode? {
        if (value.isNullOrEmpty()) return null
        return factory.textNode(value)
    }

    private fun integer(value: Int?): JsonNode? = value?.let { factory.numberNode(it) }

    private val TRUE: JsonNode = factory.booleanNode(true)
}
