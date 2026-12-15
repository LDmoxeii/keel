package com.only4.keel.cli

import com.fasterxml.jackson.core.JsonToken
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory
import com.only4.keel.model.loader.FieldType
import com.only4.keel.model.loader.KeelModel
import com.only4.keel.model.loader.KeelModelLoader
import com.only4.keel.model.loader.TypeKind
import com.only4.keel.plugin.pipeline.api.ArtifactOrigin
import com.only4.keel.plugin.pipeline.config.KeelConfigLoader
import com.only4.keel.plugin.pipeline.core.KeelRenderer
import com.only4.keel.regeneration.Digests
import com.only4.keel.regeneration.KeelLockException
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path
import java.util.LinkedHashMap
import kotlin.io.path.invariantSeparatorsPathString

/** 比较当前模型与已锁定的生成结果。这里不编译源码，也不推断业务实现是否正确。 */
internal fun evidenceCommand(arguments: List<String>, out: PrintStream): Int {
    val parsed = projectArguments("evidence", arguments)
    val layer = parsed.layer ?: throw KeelUsageException("evidence 缺少 --layer l0|l1|l2")
    if (layer !in setOf("l0", "l1", "l2")) throw KeelUsageException("evidence --layer 只支持 l0、l1、l2")
    if (layer == "l2" && parsed.element == null) throw KeelUsageException("evidence --layer l2 缺少 --element <id>")
    val loaded = KeelConfigLoader.load(parsed.projectDir)
    val model = KeelModelLoader.load(loaded.yamlTree, parsed.projectDir)
    val lock = requireLock(parsed.projectDir.resolve(loaded.config.regeneration.lockFile))
    val currentDigest = Digests.canonicalModelDigest(model.canonicalYaml())
    fun anchors() = linkedMapOf<String, Any?>(
        "modelDigest" to currentDigest,
        "lockedModelDigest" to lock.modelDigest,
        "generationFingerprint" to lock.fingerprint,
    )
    val payload = when (layer) {
        "l0" -> {
            val contexts = model.contexts.keys.sorted()
            boundedEvidence(8192, contexts.size) { retained ->
                anchors().apply {
                    put("project", model.project.name)
                    put("contexts", contexts.take(retained))
                    put("counts", linkedMapOf(
                        "aggregates" to model.aggregates.size,
                        "operations" to model.operations.size,
                        "endpoints" to model.endpoints.size,
                        "events" to model.events.size,
                    ))
                }
            }
        }
        "l1" -> {
            val items = evidenceItems(model, parsed.projectDir).map(EvidenceItem::index)
            boundedEvidence(65536, items.size) { retained ->
                anchors().apply {
                    put("items", items.take(retained))
                }
            }
        }
        else -> {
            val item = evidenceItems(model, parsed.projectDir).firstOrNull { it.id == parsed.element }
                ?: throw KeelLockException("${parsed.element}: evidence element 不存在")
            val fields = item.fields
            val references = item.references
            val plan = KeelRenderer(parsed.projectDir, model).plan(loaded.config, parsed.pluginJars)
            val lockedPaths = lock.outputsByPath.keys
            val paths = plan.planItems.asSequence()
                .filter { it.origin == item.origin && it.outputPath in lockedPaths }
                .map { it.outputPath }
                .distinct()
                .sorted()
                .toList()
            boundedEvidence(8192, fields.size + references.size + paths.size) { retained ->
                anchors().apply {
                    put("element", item.index())
                    put("fields", fields.take(retained))
                    put("references", references.take((retained - fields.size).coerceAtLeast(0)))
                    put("generatedPaths", paths.take((retained - fields.size - references.size).coerceAtLeast(0)))
                    put("verification", if (currentDigest == lock.modelDigest) "lock-backed" else "model-drift")
                }
            }
        }
    }
    emitEvidence(parsed, analysisReportJson(payload), out, layer)
    return EXIT_SUCCESS
}

private fun boundedEvidence(
    byteLimit: Int,
    count: Int,
    payload: (Int) -> LinkedHashMap<String, Any?>,
): Map<String, Any?> {
    fun candidate(retained: Int): LinkedHashMap<String, Any?> = payload(retained).apply {
        if (retained < count) {
            put("truncated", true)
            put("omitted", count - retained)
        }
    }
    // Allow for the line terminator on both the file and stdout surfaces.
    fun fits(value: Map<String, Any?>) = analysisReportJson(value).toByteArray(Charsets.UTF_8).size + 2 <= byteLimit
    val complete = candidate(count)
    if (fits(complete)) return complete

    var lower = 0
    var upper = count - 1
    val minimum = candidate(lower)
    if (!fits(minimum)) {
        throw KeelUsageException("evidence 元素标识与定位信息超过 $byteLimit 字节")
    }
    while (lower < upper) {
        val middle = lower + (upper - lower + 1) / 2
        if (fits(candidate(middle))) lower = middle else upper = middle - 1
    }
    return candidate(lower)
}

private fun emitEvidence(parsed: ProjectArguments, content: String, out: PrintStream, layer: String) {
    if (parsed.stdout) {
        out.println(content)
        return
    }
    val target = parsed.projectDir.resolve("build/keel/evidence/$layer.json")
    Files.createDirectories(target.parent)
    Files.writeString(target, content + "\n")
    out.println("wrote $target")
}

private data class EvidenceItem(
    val id: String,
    val type: String,
    val name: String,
    val context: String?,
    val path: String,
    val line: Int,
    val fields: List<String>,
    val references: List<String>,
    val origin: ArtifactOrigin,
) {
    fun index(): Map<String, Any?> = linkedMapOf(
        "id" to id,
        "type" to type,
        "name" to name,
        "path" to path,
        "context" to context,
        "line" to line,
    )
}

private fun evidenceItems(model: KeelModel, project: Path): List<EvidenceItem> {
    val locations = evidenceLocations(project, model.sources)
    val result = mutableListOf<EvidenceItem>()
    fun references(type: FieldType): List<String> = when (type) {
        is FieldType.Named -> when {
            model.types[type.name]?.kind == TypeKind.VALUE_OBJECT -> listOf("types.${type.name}")
            '.' in type.name && type.name !in model.types -> listOf(type.name)
            else -> emptyList()
        }
        is FieldType.AggregateId -> listOf(type.aggregate)
        is FieldType.ListOf -> references(type.element)
        is FieldType.MapOf -> references(type.key) + references(type.value)
    }
    model.types.filterValues { it.kind == TypeKind.VALUE_OBJECT }.forEach { (id, type) ->
        result += modelItem(
            id, "type", type.simpleName, type.owner?.let { model.aggregates.getValue(it).context },
            type.fields.keys, type.fields.values.flatMap { references(it.type) }, locations,
        )
    }
    model.aggregates.forEach { (id, value) ->
        result += modelItem(
            id, "aggregate", value.name, value.context, value.fields.keys,
            value.fields.values.flatMap { listOfNotNull(it.references) + references(it.type) }, locations,
            ArtifactOrigin.AggregateTable(checkNotNull(value.table)),
        )
    }
    model.operations.forEach { (id, value) ->
        val referencedTypes = (value.input.values + value.output.values).flatMap { references(it.type) }
        result += modelItem(
            id, "operation", value.name, value.context,
            value.input.keys + value.output.keys, referencedTypes, locations,
        )
    }
    model.endpoints.forEach { (id, value) ->
        result += modelItem(
            id, "endpoint", value.name, value.context, value.input.keys + value.output.keys,
            listOfNotNull(value.event) + (value.input.values + value.output.values).flatMap { references(it.type) }, locations,
        )
    }
    model.events.forEach { (id, value) ->
        result += modelItem(
            id, "event", value.name, model.aggregates[value.aggregate]?.context, value.fields.keys,
            listOf(value.aggregate) + value.fields.values.flatMap { references(it.type) }, locations,
        )
    }
    return result.sortedBy(EvidenceItem::id)
}

private fun modelItem(
    id: String,
    type: String,
    name: String,
    context: String?,
    fields: Collection<String>,
    references: Collection<String>,
    locations: Map<Pair<String, String>, Pair<String, Int>>,
    origin: ArtifactOrigin = ArtifactOrigin.ModelElement("${type}s.$id"),
): EvidenceItem {
    val section = "${type}s"
    val location = locations.getValue(section to id)
    return EvidenceItem(
        "$section.$id", type, name, context, location.first, location.second,
        fields.distinct().sorted(),
        references.filter { it.isNotBlank() }.distinct().sorted(),
        origin,
    )
}

private fun evidenceLocations(project: Path, sources: List<Path>): Map<Pair<String, String>, Pair<String, Int>> {
    val factory = YAMLFactory()
    val sections = setOf("aggregates", "operations", "endpoints", "events", "types")
    return buildMap {
        for (source in sources.sorted()) {
            val path = project.relativize(source).invariantSeparatorsPathString
            factory.createParser(source.toFile()).use { parser ->
                if (parser.nextToken() != JsonToken.START_OBJECT) return@use
                while (parser.nextToken() == JsonToken.FIELD_NAME) {
                    val section = parser.currentName()
                    val valueToken = parser.nextToken()
                    if (section !in sections || valueToken != JsonToken.START_OBJECT) {
                        parser.skipChildren()
                        continue
                    }
                    while (parser.nextToken() == JsonToken.FIELD_NAME) {
                        put(section to parser.currentName(), path to parser.currentTokenLocation().lineNr)
                        parser.nextToken()
                        parser.skipChildren()
                    }
                }
            }
        }
    }
}
