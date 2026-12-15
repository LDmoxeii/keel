package com.only4.keel.regeneration

import com.only4.keel.plugin.pipeline.api.ArtifactAddonId
import com.only4.keel.plugin.pipeline.core.OutputBatch
import com.only4.keel.plugin.pipeline.core.OutputWriteException
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.util.Base64

internal data class Snapshot(
    val fingerprint: String,
    val tree: Map<String, String>,
    val conflict: Boolean,
    val retainedOwned: Set<String>,
    val modelAddons: List<ArtifactAddonId>,
) {
    // A conflict leaves the lock behind. Only an unchanged adopted projection
    // is still expected to match that parent instead of the newly written pure file.
    fun expectedOwned(path: String, recorded: String?): String? =
        if (path in retainedOwned) recorded else tree[path]?.let(Digests::sha256)
}

// Windows cannot atomically replace a populated directory. Publish an immutable
// directory by switching its small, checksummed reference in one atomic move.
internal class Pending(private val project: Path) {
    private val root = project.resolve("build/keel/regeneration")
    private val pending = root.resolve("pending")
    private val pointer = pending.resolve("current")
    private val name = Regex("snapshot-[0-9]+")
    private val digest = Regex("sha256:[a-f0-9]{64}")

    fun read(lock: KeelLock): Snapshot? {
        if (Files.notExists(pointer)) return null
        return try {
            val ref = Files.readAllLines(pointer)
            require(ref.size == 2 && name.matches(ref.first()))
            load(pending.resolve(ref.first()), ref.last(), lock.fingerprint)
        } catch (failure: IOException) {
            throw KeelPreconditionException("pending: ${failure.message}")
        } catch (failure: IllegalArgumentException) {
            throw KeelPreconditionException("pending invalid: ${failure.message}")
        }
    }

    private fun load(dir: Path, checksum: String, expected: String): Snapshot {
        val manifest = dir.resolve("manifest")
        require(Digests.sha256File(manifest) == checksum) { "manifest checksum" }
        val lines = Files.readAllLines(manifest)
        require(lines.size >= 7 && lines[0] == "keel.pending/v1")
        val candidate = lines[1]
        // Only a conflict intentionally leaves the parent lock on disk. A successful
        // snapshot left by another checkout must not grant rights under that parent.
        val conflict = lines[2] == "conflict:$expected"
        require(digest.matches(candidate) && (expected == candidate || conflict)) { "unrelated lock" }
        val files = mutableMapOf<String, String>()
        val retainedOwned = mutableSetOf<String>()
        val owners = lines.drop(7).takeWhile { it.startsWith("addon ") }.map {
            val parts = it.split(' ')
            require(parts.size == 3)
            ArtifactAddonId(parts[1], parts[2])
        }
        lines.drop(7 + owners.size).forEachIndexed { index, line ->
            val path = String(Base64.getDecoder().decode(line.substringAfter(' ')), Charsets.UTF_8)
            require(safeSourcePath(path) && path !in files)
            val bytes = Files.readAllBytes(dir.resolve("$index.src"))
            val hash = line.substringBefore(' ')
            if (hash.startsWith("retained:")) retainedOwned += path
            require(Digests.sha256(bytes) == hash.removePrefix("retained:")) { path }
            files[path] = String(bytes, Charsets.UTF_8)
        }
        return Snapshot(candidate, files, conflict, retainedOwned, owners)
    }

    fun publish(
        parent: KeelLock?,
        identity: KeelLock,
        tree: Map<String, String>,
        conflict: Boolean = false,
        retainedOwned: Set<String> = emptySet(),
        batch: OutputBatch = OutputBatch(project),
        finish: () -> Unit,
    ) {
        try {
            Files.createDirectories(pending)
            val previous = if (Files.isRegularFile(pointer)) String(Files.readAllBytes(pointer), Charsets.UTF_8).lineSequence().firstOrNull() else null
            val stage = Files.createTempDirectory(root, "snapshot-")
            val manifest = stage.resolve("manifest")
            val lines = mutableListOf(
                "keel.pending/v1", identity.fingerprint,
                if (conflict) "conflict:${requireNotNull(parent).fingerprint}" else parent?.fingerprint ?: "adoption",
                identity.generatorCoordinate, identity.generatorVersion, identity.extensionsDigest, identity.modelDigest,
            )
            identity.modelAddons.forEach { lines += "addon ${it.extensionId} ${it.contributionId}" }
            tree.entries.forEachIndexed { index, (path, content) ->
                Files.writeString(stage.resolve("$index.src"), content)
                val tag = if (conflict && path in retainedOwned) "retained:" else ""
                lines += tag + Digests.sha256(content) + " " + Base64.getEncoder().encodeToString(path.toByteArray())
            }
            Files.write(manifest, lines)
            val checksum = Digests.sha256File(manifest)
            load(stage, checksum, identity.fingerprint)
            val destination = pending.resolve(stage.fileName)
            Files.move(stage, destination, ATOMIC_MOVE)
            // Publish the pointer with the sources; a failed lock replacement must
            // restore the previous pointer before its immutable snapshot is retired.
            batch.write(project.relativize(pointer).toString(), "${stage.fileName}\n$checksum\n")
            try {
                batch.commit(finish)
            } catch (failure: OutputWriteException) {
                if (Files.notExists(pointer) || Files.readAllLines(pointer).firstOrNull() != stage.fileName.toString()) {
                    destination.toFile().deleteRecursively()
                }
                throw KeelPreconditionException("${failure.message}; lock unchanged")
            }
            if (previous != null && name.matches(previous) && previous != stage.fileName.toString()) {
                val old = pending.resolve(previous)
                if (!Files.isSymbolicLink(old)) old.toFile().deleteRecursively()
            }
        } catch (failure: IOException) {
            throw KeelPreconditionException("pending: ${failure.javaClass.simpleName}; lock unchanged. Fix storage and retry")
        }
    }
}
