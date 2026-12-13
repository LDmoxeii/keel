package com.only4.keel.plugin.pipeline.core.regeneration

import com.only4.keel.plugin.pipeline.core.PipelineExtensionLoader
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes

internal fun safeSourcePath(path: String): Boolean =
    path.none { it == '\\' || it == ':' || it.isISOControl() } &&
        path.split('/').none { it.isBlank() || it == "." || it == ".." || it.equals("build", true) || it.equals(".git", true) }

/** Validate the complete write set before reading existing sources or applying any part of the plan. */
internal fun preflightRegeneration(
    root: Path,
    sources: Set<String>,
    lockFile: String,
    generated: List<String> = emptyList(),
) {
    val directories = mutableSetOf<Path>()
    val outputs = sources.toList() + generated + lockFile + "build/keel/regeneration/pending/current"
    val targets = mutableSetOf<Path>()
    for (path in outputs) {
        val relative = Path.of(path)
        if (relative.isAbsolute || relative.normalize().startsWith("..") || !targets.add(relative.normalize())) {
            throw KeelConflictException("UNMANAGED_PATH_OCCUPIED: $path")
        }
        val target = root.resolve(relative)
        var current = root
        for (part in relative) {
            current = current.resolve(part)
            if (current != target && !directories.add(current)) continue
            val entry = try {
                Files.readAttributes(current, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
            } catch (_: NoSuchFileException) {
                break
            }
            // Windows junctions are reparse points (isOther), not symbolic links.
            val validType = if (current == target) entry.isRegularFile else entry.isDirectory
            if (!validType || entry.isSymbolicLink || entry.isOther) {
                throw KeelConflictException("UNMANAGED_PATH_OCCUPIED: $path (blocked by ${root.relativize(current)})")
            }
        }
    }
    val unresolved = sources.filter { ConflictMarkerScanner.hasMarkers(root.resolve(it)) }
    if (unresolved.isNotEmpty()) {
        throw KeelConflictException("conflict markers found: ${unresolved.sorted()}; keel.lock unchanged")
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
