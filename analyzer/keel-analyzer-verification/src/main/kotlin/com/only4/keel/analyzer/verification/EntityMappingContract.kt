package com.only4.keel.analyzer.verification

import com.fasterxml.jackson.databind.JsonNode

private fun JsonNode.businessColumns(): List<String> {
    val mapping = path("mapping")
    return (mapping.path("Column") + mapping.path("JoinColumn") +
        mapping.path("AttributeOverride").map { it.path("column") })
        .mapNotNull { it.get("name")?.asText() }
}

internal class EntityMappingContract(expected: List<JsonNode>) {
    private val columns = expected.flatMap { it.businessColumns() }.toSet()
    private val fields = expected.filter { it.path("kind").asText() == "property" }
        .mapTo(mutableSetOf()) { it.path("name").asText() }

    fun signature(declaration: JsonNode): Map<String, Any> =
        listOf("mapping", "getterMapping").associateWith { site ->
            declaration.path(site).fields().asSequence().mapNotNull { (name, annotations) ->
                val values = annotations.flatMap { annotation ->
                    when (name) {
                        "AttributeOverrides", "Converts" -> annotation.path("value").toList()
                        else -> listOf(annotation)
                    }
                }.filter { annotation ->
                    // A mapped superclass may supply technical attributes of its own.
                    val target = when (name) {
                        "AttributeOverride", "AttributeOverrides" -> annotation.get("name")
                        "Convert", "Converts" -> annotation.get("attributeName")
                        else -> null
                    }
                    declaration.path("kind").asText() != "class" || target == null ||
                        target.asText().substringBefore('.') in fields
                }
                if (values.isEmpty()) null else name to values.map { it.contract(name, columns) }
            }.toMap()
        }
}

private fun JsonNode.contract(name: String, columns: Set<String>): Map<String, Any> {
    val args = fields().asSequence().associate { it.key to it.value }
    return when (name) {
        "Table" -> mapOf(
            "name" to path("name").asText(),
            // Constraint names and ordering are not part of business uniqueness.
            "unique" to (path("uniqueConstraints").map { key ->
                key.path("columnNames").map { it.asText() }.sorted()
            } + path("indexes").filter { it.path("unique").asBoolean() }.map { index ->
                index.path("columnList").asText().split(',').map { it.trim().substringBefore(' ') }.sorted()
            }).filter { key -> key.all { it in columns } }.toSet(),
        )
        "AttributeOverride" -> mapOf("name" to path("name"), "column" to path("column").contract("Column", columns))
        "Column", "JoinColumn" -> buildMap {
            put("name", path("name").asText())
            for (flag in listOf("nullable", "insertable", "updatable")) put(flag, path(flag).asBoolean(true))
            put("unique", path("unique").asBoolean(false))
            if (name == "Column") put("length", path("length").asInt(255))
            else put("referencedColumnName", path("referencedColumnName").asText(""))
            for (key in listOf("columnDefinition", "table")) put(key, path(key).asText(""))
        }
        "Entity" -> emptyMap()
        else -> args
    }
}
