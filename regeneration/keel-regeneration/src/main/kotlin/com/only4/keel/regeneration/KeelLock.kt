package com.only4.keel.regeneration

import com.only4.keel.plugin.pipeline.core.safeTemplateId

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory
import com.only4.keel.plugin.pipeline.api.ArtifactAddonId
import java.nio.file.Files
import java.nio.file.Path

internal val addonOrder = compareBy<ArtifactAddonId>({ it.extensionId }, { it.contributionId })

data class LockOutput(
    val path: String,
    val merged: String,
)

/**
 * `keel.lock`：只记输入与产物指纹，不存内容。
 *
 * 字段固定，未知键视为损坏——lock 是再生成的判据，读错比读不到更危险。
 */
data class KeelLock(
    val generatorCoordinate: String,
    val generatorVersion: String,
    val configFile: String,
    val configDigest: String,
    val extensionsDigest: String,
    val modelDigest: String,
    val outputs: List<LockOutput>,
    val suppressed: List<String>,
    val modelAddons: List<ArtifactAddonId> = emptyList(),
    val templateIds: List<String> = emptyList(),
) {
    // Keep the v2 five-field signature. Only model consumers add ownership to extension identity.
    private val effectiveExtensionsDigest: String
        get() = if (modelAddons.isEmpty()) extensionsDigest else generationDigest(
            listOf(extensionsDigest) + modelAddons.flatMap { listOf(it.extensionId, it.contributionId) },
        )

    val fingerprint: String
        get() = generationDigest(listOf(generatorCoordinate, generatorVersion, configDigest, modelDigest, effectiveExtensionsDigest))

    val outputsByPath: Map<String, String>
        get() = outputs.associate { output -> output.path to output.merged }
}

class KeelLockException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

object KeelLockCodec {
    const val SCHEMA = "keel.lock/v2"
    const val DEFAULT_GENERATOR_COORDINATE = "io.github.ldmoxeii:keel-generator"

    private val json = ObjectMapper()
    private val mapper = ObjectMapper(YAMLFactory().enable(com.fasterxml.jackson.core.JsonParser.Feature.STRICT_DUPLICATE_DETECTION))
        .enable(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
    private val lockKeys = setOf("schema", "generator", "config", "model", "extensions", "generation", "outputs", "suppressed")
    private val generatorKeys = setOf("coordinate", "version")
    private val configKeys = setOf("file", "digest")
    private val modelKeys = setOf("digest")
    private val outputKeys = setOf("path", "merged")

    fun read(path: Path): KeelLock? {
        if (Files.notExists(path, java.nio.file.LinkOption.NOFOLLOW_LINKS)) return null
        if (!Files.isRegularFile(path, java.nio.file.LinkOption.NOFOLLOW_LINKS)) throw KeelLockException("$path: invalid lock")
        val root = try {
            mapper.readTree(path.toFile())
        } catch (failure: Exception) {
            throw KeelLockException("$path: 期望 合法 YAML；实际 ${failure.message}", failure)
        } ?: throw KeelLockException("$path: 期望 YAML 映射；实际 空文档")
        if (!root.isObject) {
            throw KeelLockException("$path: 期望 YAML 映射；实际 ${root.nodeType}")
        }
        rejectUnknownKeys(root, lockKeys, path, "")
        val schema = root.get("schema")?.asText()
        if (schema != SCHEMA) {
            throw KeelLockException("$path: schema: 期望 $SCHEMA；实际 ${schema ?: "缺少"}")
        }
        val generator = requireObject(root, "generator", path)
        rejectUnknownKeys(generator, generatorKeys, path, "generator")
        val config = requireObject(root, "config", path)
        rejectUnknownKeys(config, configKeys, path, "config")
        val model = requireObject(root, "model", path)
        rejectUnknownKeys(model, modelKeys, path, "model")

        val outputsNode = root.get("outputs") ?: throw KeelLockException("$path: outputs: 期望 数组；实际 缺少")
        if (!outputsNode.isArray) {
            throw KeelLockException("$path: outputs: 期望 数组；实际 ${outputsNode.nodeType}")
        }
        val outputs = outputsNode.mapIndexed { index, node ->
            if (!node.isObject) {
                throw KeelLockException("$path: outputs[$index]: 期望 映射；实际 ${node.nodeType}")
            }
            rejectUnknownKeys(node, outputKeys, path, "outputs[$index]")
            val outputPath = requireText(node, "path", path, "outputs[$index]")
            val merged = requireText(node, "merged", path, "outputs[$index]")
            LockOutput(outputPath, merged)
        }
        val suppressedNode = root.get("suppressed") ?: throw KeelLockException("$path: suppressed: 期望 数组；实际 缺少")
        if (!suppressedNode.isArray || suppressedNode.any { node -> !node.isTextual }) {
            throw KeelLockException("$path: suppressed: 期望 字符串数组；实际 $suppressedNode")
        }
        val extensions = requireObject(root, "extensions", path)
        rejectUnknownKeys(extensions, setOf("digest", "modelAddons", "templateIds"), path, "extensions")
        val templateIds = extensions.get("templateIds")?.let { ids ->
            if (!ids.isArray || ids.isEmpty || ids.any { !it.isTextual }) {
                throw KeelLockException("$path: invalid extensions.templateIds")
            }
            ids.map { it.asText() }
        }.orEmpty()
        val modelAddons = extensions.get("modelAddons")?.let { owners ->
            if (!owners.isArray || owners.isEmpty) throw KeelLockException("$path: invalid extensions.modelAddons")
            owners.mapIndexed { index, node ->
                val location = "extensions.modelAddons[$index]"
                rejectUnknownKeys(node, setOf("extension", "contribution"), path, location)
                ArtifactAddonId(requireText(node, "extension", path, location), requireText(node, "contribution", path, location))
            }
        }.orEmpty()
        val generation = requireObject(root, "generation", path)
        rejectUnknownKeys(generation, setOf("fingerprint"), path, "generation")
        val lock = KeelLock(
            generatorCoordinate = requireText(generator, "coordinate", path, "generator"),
            generatorVersion = requireText(generator, "version", path, "generator"),
            configFile = requireText(config, "file", path, "config"),
            configDigest = requireText(config, "digest", path, "config"),
            extensionsDigest = requireText(extensions, "digest", path, "extensions"),
            modelDigest = requireText(model, "digest", path, "model"),
            outputs = outputs,
            modelAddons = modelAddons,
            templateIds = templateIds,
            suppressed = suppressedNode.map { node -> node.asText() },
        )
        validate(path, lock)
        if (lock.fingerprint != requireText(generation, "fingerprint", path, "generation")) {
            throw KeelLockException("$path: generation.fingerprint mismatch")
        }
        return lock
    }

    private fun validate(path: Path, lock: KeelLock) {
        fun checkField(ok: Boolean, key: String) {
            if (!ok) throw KeelLockException("$path: invalid $key")
        }
        checkField(lock.generatorCoordinate == DEFAULT_GENERATOR_COORDINATE, "generator.coordinate")
        checkField(lock.generatorVersion.matches(Regex("[A-Za-z0-9][A-Za-z0-9._+-]*")), "generator.version")
        checkField(lock.configFile == "keel.yaml", "config.file")
        val digest = Regex("sha256:[0-9a-f]{64}")
        checkField(lock.configDigest.matches(digest), "config.digest")
        checkField(lock.modelDigest.matches(digest), "model.digest")
        checkField(lock.extensionsDigest.matches(digest), "extensions.digest")
        checkField(lock.templateIds == lock.templateIds.distinct().sorted() &&
            lock.templateIds.all(::safeTemplateId), "extensions.templateIds")
        checkField(lock.modelAddons == lock.modelAddons.distinct().sortedWith(addonOrder) &&
            lock.modelAddons.all { owner ->
                listOf(owner.extensionId, owner.contributionId).all { id ->
                    id.isNotEmpty() && id.none { it.isWhitespace() || it.isISOControl() }
                }
            }, "extensions.modelAddons")
        checkField(lock.outputs.all { it.merged.matches(digest) }, "outputs.merged")
        val paths = lock.outputs.map { it.path } + lock.suppressed
        checkField(paths.all(::safeSourcePath) && paths.map { file ->
            try {
                Path.of(file)
            } catch (failure: java.nio.file.InvalidPathException) {
                throw KeelLockException("$path: invalid outputs/suppressed path: $file", failure)
            }
        }.distinct().size == paths.size, "outputs/suppressed path")
    }

    fun write(path: Path, lock: KeelLock) {
        validate(path, lock)
        val text = buildString {
            appendLine("schema: $SCHEMA")
            appendLine("generator:")
            appendLine("  coordinate: ${lock.generatorCoordinate.yamlScalar()}")
            appendLine("  version: ${lock.generatorVersion.yamlScalar()}")
            appendLine("config:")
            appendLine("  file: ${lock.configFile.yamlScalar()}")
            appendLine("  digest: ${lock.configDigest.yamlScalar()}")
            appendLine("model:")
            appendLine("  digest: ${lock.modelDigest.yamlScalar()}")
            appendLine("extensions:")
            appendLine("  digest: ${lock.extensionsDigest.yamlScalar()}")
            if (lock.templateIds.isNotEmpty()) {
                appendLine("  templateIds: ${json.writeValueAsString(lock.templateIds)}")
            }
            if (lock.modelAddons.isNotEmpty()) {
                appendLine("  modelAddons:")
                for (owner in lock.modelAddons) {
                    appendLine("    - extension: ${json.writeValueAsString(owner.extensionId)}")
                    appendLine("      contribution: ${json.writeValueAsString(owner.contributionId)}")
                }
            }
            appendLine("generation:")
            appendLine("  fingerprint: ${lock.fingerprint.yamlScalar()}")
            if (lock.outputs.isEmpty()) {
                appendLine("outputs: []")
            } else {
                appendLine("outputs:")
                lock.outputs.sortedBy { output -> output.path }.forEach { output ->
                    appendLine("  - path: ${output.path.yamlScalar()}")
                    appendLine("    merged: ${output.merged.yamlScalar()}")
                }
            }
            if (lock.suppressed.isEmpty()) {
                appendLine("suppressed: []")
            } else {
                appendLine("suppressed:")
                lock.suppressed.sorted().forEach { suppressedPath ->
                    appendLine("  - ${suppressedPath.yamlScalar()}")
                }
            }
        }
        Files.createDirectories(path.toAbsolutePath().normalize().parent)
        val temp = Files.createTempFile(path.toAbsolutePath().parent, ".keel-", ".tmp")
        try {
            Files.writeString(temp, text)
            Files.move(temp, path, java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(temp)
        }
    }

    private fun requireObject(root: JsonNode, key: String, file: Path): JsonNode {
        val node = root.get(key) ?: throw KeelLockException("$file: $key: 期望 映射；实际 缺少")
        if (!node.isObject) {
            throw KeelLockException("$file: $key: 期望 映射；实际 ${node.nodeType}")
        }
        return node
    }

    private fun requireText(root: JsonNode, key: String, file: Path, parent: String): String {
        val node = root.get(key) ?: throw KeelLockException("$file: $parent.$key: 期望 非空字符串；实际 缺少")
        if (!node.isTextual || node.asText().isBlank()) {
            throw KeelLockException("$file: $parent.$key: 期望 非空字符串；实际 $node")
        }
        return node.asText()
    }

    private fun rejectUnknownKeys(node: JsonNode, allowed: Set<String>, file: Path, parent: String) {
        node.fieldNames().forEach { name ->
            if (name !in allowed) {
                val path = if (parent.isEmpty()) name else "$parent.$name"
                throw KeelLockException("$file: $path: 期望 已知键；实际 未知键")
            }
        }
    }

    private fun String.yamlScalar(): String {
        val needsQuote = isEmpty() || first().isDigit() ||
            any { char -> char in ":#{}[],&*?|-<>=!%@`\"'" || char.isWhitespace() } ||
            this == "null" || this == "true" || this == "false"
        if (!needsQuote) {
            return this
        }
        return "\"" + replace("\\", "\\\\").replace("\"", "\\\"") + "\""
    }
}
