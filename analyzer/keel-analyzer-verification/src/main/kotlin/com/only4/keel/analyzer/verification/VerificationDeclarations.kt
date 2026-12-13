package com.only4.keel.analyzer.verification

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.only4.keel.plugin.pipeline.api.ArtifactOwnership

data class VerificationDrift(
    val path: String,
    val line: Int,
    val kind: String,
    val expected: String,
    val actual: String,
)

private val snapshotJson = ObjectMapper()

fun compareVerificationDeclarations(
    path: String,
    ownership: ArtifactOwnership,
    expected: List<JsonNode>,
    actual: List<JsonNode>,
    entity: Boolean = false,
): List<VerificationDrift> = buildList {
    fun anchor(declaration: JsonNode) = declaration.path("kind").asText() to declaration.path("fqName").asText()
    fun line(declaration: JsonNode) = declaration.path("sourceLine").asInt()
    val mapping = if (entity) EntityMappingContract(expected) else null
    fun signature(declaration: JsonNode): Map<String, Any> = declaration.fields().asSequence()
        .filterNot { (key, _) ->
            // Kotlin build plugins may adjust modality/backend storage independently of the declared Kotlin type.
            key in setOf("sourceFile", "sourceLine", "modality", "backingFieldType", "mapping", "getterMapping") ||
                (entity && key == "supertypes")
        }
        .associate { (key, value) ->
            // Existing same-module extensions can still write business scalars. Identity and
            // association setters must retain the access required by generated collaborators.
            if (entity && key == "setterVisibility" && value.asText() in setOf("private", "internal") &&
                declaration.path("mapping").has("Column") && !declaration.path("mapping").has("Id")
            ) key to "restricted" else key to value
        } + mapping?.signature(declaration).orEmpty()
    fun typeFace(declaration: JsonNode) = listOf(declaration.get("type"), declaration.get("supertypes"))
    val actualGroups = actual.groupBy(::anchor).mapValues { (_, group) -> group.toMutableList() }.toMutableMap()
    val expectedGroups = expected.filterNot { declaration ->
        // A SHARED skeleton's default constructor is not a model parameter list.
        // Authors can inject collaborators while preserving model-backed properties/methods.
        ownership == ArtifactOwnership.SHARED && declaration.path("kind").asText() == "constructor" &&
            declaration.path("primary").asBoolean() && declaration.path("visibility").asText() == "public" &&
            declaration.path("parameters").isEmpty
    }.groupBy(::anchor)
    for ((key, declarations) in expectedGroups) {
        val unmatched = actualGroups[key].orEmpty().toMutableList()
        val remaining = declarations.filterNot { wanted ->
            val index = unmatched.indexOfFirst { signature(it) == signature(wanted) }
            if (index >= 0) unmatched.removeAt(index)
            index >= 0
        }
        for (wanted in remaining) {
            val found = unmatched.removeFirstOrNull()
            if (found == null) {
                add(VerificationDrift(path, line(wanted), "missing-element", key.second, "missing"))
            } else {
                val typeMismatch = key.first in setOf("property", "field") && typeFace(wanted) != typeFace(found)
                val left = if (typeMismatch) wanted.path("type").asText() else snapshotJson.writeValueAsString(signature(wanted))
                val right = if (typeMismatch) found.path("type").asText() else snapshotJson.writeValueAsString(signature(found))
                add(VerificationDrift(path, line(found), if (typeMismatch) "type-mismatch" else "signature-mismatch", left, right))
            }
        }
        actualGroups[key] = unmatched
    }
    if (entity) {
        val entityNames = expected.filter { it.path("kind").asText() == "class" }
            .map { it.path("fqName").asText() }
        for (extra in actualGroups.values.flatten()) {
            if (extra.path("owner").asText() !in entityNames) continue
            for (site in listOf("mapping", "getterMapping")) {
                val annotations = extra.path(site)
                if (annotations.has("Id") || annotations.has("EmbeddedId")) {
                    add(VerificationDrift(path, line(extra), "extra-element", "no additional primary key", anchor(extra).second))
                }
            }
        }
    }
    if (ownership != ArtifactOwnership.SHARED) {
        for ((key, declarations) in actualGroups) {
            for (found in declarations) {
                add(VerificationDrift(path, line(found), "extra-element", "not declared by the model", key.second))
            }
        }
    }
}
