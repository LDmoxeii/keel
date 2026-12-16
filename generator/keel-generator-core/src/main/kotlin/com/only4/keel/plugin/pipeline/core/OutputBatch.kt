package com.only4.keel.plugin.pipeline.core

import com.only4.keel.plugin.pipeline.api.ConflictPolicy
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.COPY_ATTRIBUTES
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.nio.file.attribute.BasicFileAttributes

class OutputBoundaryException(message: String) :
    IllegalArgumentException("UNMANAGED_PATH_OCCUPIED: $message; correct the target and retry")
class OutputWriteException(message: String) : IllegalStateException(message)

/** Also used by regeneration before reading Ours, including dry runs and suppressed paths. */
fun checkOutputPaths(root: Path, paths: Collection<String>, directories: Collection<String> = emptyList()) {
    val files = linkedMapOf<Path, String>()
    val parents = linkedMapOf<Path, String>()
    fun register(path: String, directory: Boolean) {
        val relative = Path.of(path).normalize()
        if (relative.root != null || relative.startsWith("..") || relative.toString().isBlank()) {
            throw OutputBoundaryException("empty path or outside export root: $path")
        }
        if (!directory && files.put(relative, path) != null) throw OutputBoundaryException(path)
        for (depth in 1 until relative.nameCount) {
            parents.putIfAbsent(relative.subpath(0, depth), path)
        }
        if (directory) parents.putIfAbsent(relative, path)
    }
    paths.forEach { register(it, false) }
    directories.forEach { register(it, true) }
    files.keys.firstOrNull { it in parents }?.let {
        throw OutputBoundaryException("${files[it]} is a directory for ${parents[it]}")
    }

    // Parents first: do not traverse links or Windows junctions to inspect their descendants.
    for ((relative, path) in parents + files) {
        val entry = try {
            Files.readAttributes(root.resolve(relative), BasicFileAttributes::class.java, NOFOLLOW_LINKS)
        } catch (_: NoSuchFileException) {
            continue
        }
        val validType = if (relative in files) entry.isRegularFile else entry.isDirectory
        if (!validType || entry.isSymbolicLink || entry.isOther) {
            throw OutputBoundaryException("$path (blocked by $relative)")
        }
    }
}

/**
 * Prepare every replacement and its undo copy before publishing. Keep the previous
 * generation until the final atomic metadata write succeeds. No cross-root crash
 * atomicity is assumed. Rollback never replaces a file edited after publication.
 */
class OutputBatch(root: Path) {
    private val root = root.toAbsolutePath().normalize()
    private val changes = mutableListOf<Change>()
    private val directories = mutableSetOf<String>()

    private class Change(val path: String, val content: String?, val policy: ConflictPolicy) {
        var staged: Path? = null
        var backup: Path? = null
    }

    fun write(path: String, content: String, policy: ConflictPolicy = ConflictPolicy.OVERWRITE) {
        changes += Change(path, content, policy)
    }

    fun remove(path: String) {
        changes += Change(path, null, ConflictPolicy.OVERWRITE)
    }

    fun ensureDirectory(path: String) {
        directories += path
    }

    fun commit(finish: () -> Unit = {}): List<String> {
        checkOutputPaths(root, changes.map { it.path }, directories)
        val planned = changes.filter { change ->
            val target = root.resolve(change.path).normalize()
            if (Files.notExists(target, NOFOLLOW_LINKS)) return@filter change.content != null
            when (change.policy) {
                ConflictPolicy.SKIP -> false
                ConflictPolicy.FAIL -> error("Target already exists: ${change.path}")
                ConflictPolicy.OVERWRITE -> true
            }
        }
        val applied = mutableListOf<Change>()
        var current = "directories"
        try {
            directories.forEach {
                current = it
                Files.createDirectories(root.resolve(it).normalize())
            }
            for (change in planned) {
                current = change.path
                val target = root.resolve(current).normalize()
                Files.createDirectories(target.parent)
                if (change.policy == ConflictPolicy.OVERWRITE && Files.exists(target, NOFOLLOW_LINKS)) {
                    change.backup = Files.createTempFile(target.parent, ".keel-", ".bak")
                    Files.copy(target, change.backup, REPLACE_EXISTING, COPY_ATTRIBUTES)
                }
                if (change.content != null) {
                    change.staged = Files.createTempFile(target.parent, ".keel-", ".tmp")
                    Files.writeString(change.staged, change.content)
                }
            }
            for (change in planned) {
                current = change.path
                val target = root.resolve(current).normalize()
                val backup = change.backup
                if (backup != null && Files.mismatch(target, backup) != -1L) {
                    throw IOException("Output changed during generation")
                }
                when {
                    change.content == null -> Files.delete(target)
                    backup == null -> Files.move(change.staged, target)
                    else -> Files.move(change.staged, target, ATOMIC_MOVE, REPLACE_EXISTING)
                }
                applied += change
            }
            current = "final metadata"
            finish()
            return applied.map { root.resolve(it.path).normalize().toString() }
        } catch (failure: Exception) {
            val recovery = applied.asReversed().mapNotNull { undo(it) }
            if (failure !is IOException && recovery.isEmpty()) throw failure
            val status = if (recovery.isEmpty()) "rolled back ${applied.size} changes; fix storage and retry"
                else "restore before retry (check local edits): ${recovery.joinToString()}; other changes rolled back"
            throw OutputWriteException("write failed at $current (${failure.javaClass.simpleName}); $status")
        } finally {
            for (change in planned) {
                change.staged?.let { discard(it) }
                change.backup?.let { discard(it) }
            }
        }
    }

    private fun undo(change: Change): String? {
        val target = root.resolve(change.path).normalize()
        val original = change.backup
        return try {
            checkOutputPaths(root, listOf(change.path))
            if (change.content == null) {
                Files.move(original, target)
            } else {
                check(Files.readString(target) == change.content)
                if (original == null) Files.delete(target)
                else Files.move(original, target, ATOMIC_MOVE, REPLACE_EXISTING)
            }
            null
        } catch (failure: Exception) {
            change.backup = null // Keep the only undo copy for manual recovery.
            val action = original?.let { "original: ${root.relativize(it)}" } ?: "new file"
            "${change.path} ($action; ${failure.javaClass.simpleName})"
        }
    }

    private fun discard(path: Path) {
        try {
            Files.deleteIfExists(path)
        } catch (failure: IOException) {
            // The lock may already be committed. A cleanup warning is not a failed publication.
            System.err.println("Keel: remove temporary file ${root.relativize(path)} (${failure.javaClass.simpleName})")
        }
    }
}
