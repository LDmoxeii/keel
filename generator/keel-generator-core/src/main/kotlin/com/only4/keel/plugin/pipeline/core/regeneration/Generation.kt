package com.only4.keel.plugin.pipeline.core.regeneration

import com.only4.keel.plugin.pipeline.core.PipelineExtensionLoader
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.file.Files
import java.nio.file.Path

internal fun safeSourcePath(path: String): Boolean =
    path.none { it == '\\' || it == ':' || it.isISOControl() } &&
        path.split('/').none { it.isBlank() || it == "." || it == ".." || it.equals("build", true) || it.equals(".git", true) }

/** A missing file may be a deliberate deletion. A directory or blocked parent never is. */
internal fun checkSourceTargets(root: Path, paths: Collection<String>) {
    for (path in paths) {
        val target = root.resolve(path)
        if (Files.isRegularFile(target)) continue
        var current = root
        for (part in Path.of(path)) {
            current = current.resolve(part)
            if (Files.notExists(current, java.nio.file.LinkOption.NOFOLLOW_LINKS)) break
            if (current == target || !Files.isDirectory(current)) {
                throw KeelConflictException("UNMANAGED_PATH_OCCUPIED: $path (blocked by ${root.relativize(current)})")
            }
        }
    }
}

internal fun generationDigest(fields: List<String>): String {
    val bytes = ByteArrayOutputStream()
    DataOutputStream(bytes).use { stream ->
        fields.forEach { field ->
            val value = field.toByteArray()
            stream.writeInt(value.size)
            stream.write(value)
        }
    }
    return Digests.sha256(bytes.toByteArray())
}

fun generationIdentity(
    root: Path,
    version: String,
    modelDigest: String,
    plugins: List<Path>,
): KeelLock {
    val fields = mutableListOf<String>()
    val codegen = root.resolve("codegen")
    if (!Files.notExists(codegen)) {
        Files.walk(codegen).use { paths ->
            paths.filter { Files.isRegularFile(it) }
                .map { root.relativize(it).toString().replace('\\', '/') }
                .filter { path -> path.split('/').none { it == "build" || it == ".gradle" || it == ".kotlin" } }
                .sorted().forEach { path ->
                    fields.addAll(listOf("file", path, Digests.sha256File(root.resolve(path))))
                }
        }
    }
    if (plugins.isNotEmpty()) {
        plugins.map(Digests::sha256File).toSortedSet().forEach { fields.addAll(listOf("plugin", it)) }
        val parent = PipelineExtensionLoader::class.java.classLoader
        PipelineExtensionLoader.classLoader(plugins.map(Path::toFile), parent).use { loader ->
            PipelineExtensionLoader.load(loader).providers.map { it.descriptor }.sortedBy { it.id }.forEach {
                fields.addAll(listOf("extension", it.id, it.spiVersion.toString()))
            }
        }
    }
    return KeelLock(
        KeelLockCodec.DEFAULT_GENERATOR_COORDINATE, version, "keel.yaml",
        Digests.sha256File(root.resolve("keel.yaml")), generationDigest(fields), modelDigest,
        emptyList(), emptyList(),
    )
}
