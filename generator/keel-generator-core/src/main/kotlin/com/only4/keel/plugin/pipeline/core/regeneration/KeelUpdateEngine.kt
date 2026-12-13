package com.only4.keel.plugin.pipeline.core.regeneration

import com.only4.keel.model.loader.KeelModelLoader
import com.only4.keel.plugin.pipeline.api.ArtifactOwnership
import com.only4.keel.plugin.pipeline.api.ArtifactOutputKind
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.api.PipelineResult
import com.only4.keel.plugin.pipeline.api.RenderedArtifact
import com.only4.keel.plugin.pipeline.config.KeelConfigLoader
import com.only4.keel.plugin.pipeline.core.KeelRenderer
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path

data class TheirsArtifact(
    val content: String,
    val ownership: ArtifactOwnership,
    val endpoint: Boolean = false,
)

/**
 * `keel update`：预检、重放 Base、六类分类、三方合并、写盘、推进 lock。
 */
class KeelUpdateEngine(
    private val projectDir: Path,
    private val pluginJars: List<Path> = emptyList(),
    private val currentVersion: String,
    private val dryRun: Boolean,
    private val verbose: Boolean,
    private val out: PrintStream,
    private val err: PrintStream,
) {
    private val merger = ThreeWayMerger()
    private var generatedArtifacts: List<RenderedArtifact> = emptyList()

    fun run(): Int {
        val loaded = KeelConfigLoader.load(projectDir)
        val config = loaded.config
        val model = KeelModelLoader.load(loaded.yamlTree, projectDir)
        val modelDigest = Digests.canonicalModelDigest(model.canonicalYaml())
        val lockPath = projectDir.resolve(config.regeneration.lockFile)
        val working = KeelLockCodec.read(lockPath)
        val plan = KeelRenderer(projectDir).plan(config, pluginJars)
        val theirs = renderTheirs(plan)
        theirs.entries.firstOrNull { ConflictMarkerScanner.hasMarkers(it.value.content) }?.let {
            throw KeelConflictException("conflict markers in rendered source: ${it.key}")
        }
        val identity = generationIdentity(
            projectDir, currentVersion, modelDigest, pluginJars, model,
            config.templates.overrideDirs, plan.planItems.map { it.templateId },
        )
        val replay = BaselineRenderer(projectDir, currentVersion, pluginJars)
        val committed by lazy { replay.committed() }
        val lock = working ?: committed
        val pending = try {
            working?.let { Pending(projectDir).read(it) }
        } catch (failure: KeelPreconditionException) {
            err.println(failure.message)
            null
        }
        val conflict = pending?.takeIf { it.conflict }
        plan.requireModelAddons(identity, lock, conflict)
        preflightRegeneration(
            projectDir,
            theirs.keys + lock?.outputs.orEmpty().map { it.path } + conflict?.tree.orEmpty().keys,
            config.regeneration.lockFile,
            generatedArtifacts.map { it.outputPath },
        )
        if (lock == null) return adopt(identity, theirs, lockPath)
        val replayLock = if (pending == null && working?.fingerprint != identity.fingerprint) {
            committed ?: throw KeelPreconditionException(
                "BASELINE_UNAVAILABLE: no valid pending, working inputs changed, missing HEAD lock; restore matching inputs and lock",
            )
        } else null
        val base = when {
            pending != null -> pending.tree
            replayLock != null -> replay.replay(replayLock, generatorHome(config))
            else -> theirs.mapValues { it.value.content }
        }
        return applyRegeneration(identity, lock, base, theirs, lockPath, conflict, replayLock?.outputsByPath)
    }

    private fun adopt(
        identity: KeelLock,
        theirs: Map<String, TheirsArtifact>,
        lockPath: Path,
    ): Int {
        val (kept, writes) = theirs.keys.partition { Files.exists(projectDir.resolve(it)) }
        if (!dryRun) {
            for (path in writes) {
                val target = projectDir.resolve(path)
                Files.createDirectories(target.parent)
                Files.writeString(target, theirs.getValue(path).content)
            }
            writeGeneratedArtifacts()
            val outputs = theirs.keys.sorted().filter { path -> Files.isRegularFile(projectDir.resolve(path)) }
                .map { path -> LockOutput(path, Digests.sha256File(projectDir.resolve(path))) }
            Pending(projectDir).publish(null, identity, theirs.mapValues { it.value.content })
            KeelLockCodec.write(lockPath, identity.copy(outputs = outputs))
        }
        if (verbose || dryRun) {
            writes.forEach { path -> out.println("create $path") }
            kept.forEach { path -> out.println("adopt $path") }
        }
        out.println(
            if (dryRun) "would adopt ${kept.size} existing and create ${writes.size} files"
            else "adopted ${kept.size} existing and created ${writes.size} files; wrote $lockPath; commit with inputs and sources",
        )
        return 0
    }

    private fun applyRegeneration(
        identity: KeelLock,
        lock: KeelLock,
        base: Map<String, String>,
        theirs: Map<String, TheirsArtifact>,
        lockPath: Path,
        conflict: Snapshot?,
        replayedOutputs: Map<String, String>?,
    ): Int {
        val lockOutputs = lock.outputsByPath
        // A conflict writes additions and removals but leaves the lock behind. Conversely,
        // an older HEAD replay supplies merge content, not ownership of paths since removed.
        val managed = conflict?.tree?.keys ?: lockOutputs.keys
        val retainedOwned = mutableSetOf<String>()
        val suppressed = lock.suppressed.toMutableSet()
        val unmanaged = mutableListOf<String>()
        val ownedDrift = mutableListOf<String>()
        val retainedDeletions = mutableListOf<String>()
        val conflicts = mutableListOf<String>()
        val writes = mutableListOf<Pair<String, String>>()
        val deletes = mutableListOf<String>()
        val skipped = mutableListOf<String>()

        val staging = Files.createTempDirectory("keel-merge-")
        try {
            for (path in (managed - theirs.keys - suppressed).sorted()) {
                val target = projectDir.resolve(path)
                if (!Files.isRegularFile(target)) {
                    continue
                }
                if (Files.readString(target).toLf() == base[path]?.toLf()) {
                    deletes += path
                } else {
                    retainedDeletions += path
                    err.println("keep $path (removed from model, but modified on disk)")
                }
            }

            for ((path, artifact) in theirs) {
                val baseContent = base[path]
                val target = projectDir.resolve(path)
                val exists = Files.isRegularFile(target)
                val recorded = lockOutputs[path]
                val baseSha = baseContent?.let(Digests::sha256)
                val theirsSha = Digests.sha256(artifact.content)

                if (!exists) {
                    // 用户主动删掉的受管文件不复活；其它情况按新增产物写出。
                    if (path in managed || path in suppressed) {
                        suppressed += path
                    } else {
                        writes += path to artifact.content
                    }
                    continue
                }

                if (path in suppressed || path !in managed) {
                    unmanaged += path
                    continue
                }
                val annotated = artifact.ownership == ArtifactOwnership.ANNOTATED
                val disk = Files.readString(target)
                val diskNormalizedSha = Digests.sha256(disk.toLf())
                // Even after accept, always rebase local annotations from the pure snapshot,
                // never replace a recorded enhanced file with a fresh projection.
                val mergeableMessage = annotated && baseContent != null &&
                    (diskNormalizedSha == baseSha || contractDifference(baseContent, disk, artifact.endpoint) == null)
                if (artifact.ownership != ArtifactOwnership.SHARED && !mergeableMessage) {
                    val diskSha = Digests.sha256File(target)
                    val expected = if (conflict != null) conflict.expectedOwned(path, recorded) else recorded
                    when {
                        diskSha != expected -> ownedDrift += path
                        diskSha == theirsSha -> skipped += path
                        // Preserve adopted bytes only if the replayed baseline also records them.
                        // After losing pending B, HEAD A may equal Theirs while disk still contains B.
                        baseSha == theirsSha && (replayedOutputs == null || replayedOutputs[path] == diskSha) -> {
                            retainedOwned += path
                            skipped += path
                        }
                        // A lost pending snapshot cannot prove which annotations belong to the user.
                        annotated && (replayedOutputs == null || hasDeclarationAnnotations(disk)) -> ownedDrift += path
                        else -> writes += path to artifact.content
                    }
                    continue
                }

                when {
                    // 磁盘等于 Base：没有手改，直接换成本次生成结果。
                    diskNormalizedSha == baseSha && baseSha != theirsSha -> {
                        val content = if (disk.contains("\r\n")) artifact.content.toLf().replace("\n", "\r\n") else artifact.content
                        writes += path to content
                    }
                    // 磁盘等于本次生成结果：已经对齐，不需要动。
                    diskNormalizedSha == theirsSha -> skipped += path
                    // Base 等于本次生成结果：生成内容没变，保留手改。
                    baseSha == theirsSha -> skipped += path
                    else -> {
                        val merged = merge(path, target, baseContent, artifact.content, staging)
                        writes += path to merged.content
                        if (merged.conflictBlocks > 0) {
                            conflicts += path
                        } else if (annotated && contractDifference(artifact.content, merged.content, artifact.endpoint) != null) {
                            ownedDrift += path
                        }
                    }
                }
            }
        } finally {
            staging.toFile().deleteRecursively()
        }

        if (verbose || dryRun) {
            writes.forEach { (path, _) -> out.println("write $path") }
            deletes.forEach { path -> out.println("delete $path") }
            skipped.forEach { path -> out.println("skip $path") }
            retainedDeletions.forEach { path -> out.println("keep $path") }
            suppressed.sorted().forEach { path -> out.println("suppress $path") }
        }
        if (unmanaged.isNotEmpty()) {
            throw KeelConflictException(
                "UNMANAGED_PATH_OCCUPIED\n" + unmanaged.joinToString("\n") { path -> "  $path" },
            )
        }
        if (ownedDrift.isNotEmpty()) {
            throw KeelConflictException(
                "OWNED_FILE_DRIFT\n" + ownedDrift.joinToString("\n") { path -> "  $path" },
            )
        }

        if (dryRun) {
            out.println("would write ${writes.size}, delete ${deletes.size}, skip ${skipped.size}; lock unchanged")
            return 0
        }
        deletes.forEach { path -> Files.deleteIfExists(projectDir.resolve(path)) }
        writes.forEach { (path, content) ->
            val target = projectDir.resolve(path)
            Files.createDirectories(target.parent)
            Files.writeString(target, content)
        }
        writeGeneratedArtifacts()

        Pending(projectDir).publish(lock, identity, theirs.mapValues { it.value.content }, conflicts.isNotEmpty(), retainedOwned)
        if (conflicts.isNotEmpty()) {
            err.println("conflicts (${conflicts.size}):")
            conflicts.forEach { path -> err.println("  $path") }
            err.println("resolve conflict markers, then run keel accept or keel update; keel.lock unchanged")
            return 3
        }

        val outputs = theirs.keys.sorted()
            .filter { path -> Files.isRegularFile(projectDir.resolve(path)) }
            .map { path -> LockOutput(path, Digests.sha256File(projectDir.resolve(path))) }
        KeelLockCodec.write(lockPath, identity.copy(outputs = outputs, suppressed = suppressed.sorted()))
        out.println(
            "updated ${writes.size} files, deleted ${deletes.size}, suppressed ${suppressed.size}; wrote $lockPath; commit with inputs and sources",
        )
        return 0
    }

    private fun merge(
        path: String,
        ours: Path,
        baseContent: String?,
        theirsContent: String,
        staging: Path,
    ): MergeResult {
        val safeName = path.replace('/', '_')
        val oursCopy = staging.resolve("$safeName.ours")
        val baseFile = staging.resolve("$safeName.base")
        val theirsFile = staging.resolve("$safeName.theirs")
        // 生成内容是 LF，工作区可能是 CRLF（Windows autocrlf）：三方统一成 LF 再合并，
        // 合并结果按磁盘原有换行还原，避免“每行都算改动”的整文件冲突。
        val oursText = Files.readString(ours, Charsets.UTF_8)
        val usesCrlf = oursText.contains("\r\n")
        val sources = MergeSources(oursText.toLf(), baseContent.orEmpty().toLf(), theirsContent.toLf())
        val merged = sources.mergeKotlin(path) { inputs ->
            Files.writeString(oursCopy, inputs.ours)
            Files.writeString(baseFile, inputs.base)
            Files.writeString(theirsFile, inputs.theirs)
            merger.merge(oursCopy, baseFile, theirsFile)
        }
        val content = if (usesCrlf) merged.content.replace("\r\n", "\n").replace("\n", "\r\n") else merged.content
        return MergeResult(content, merged.conflictBlocks)
    }

    private fun String.toLf(): String = replace("\r\n", "\n")

    private fun renderTheirs(result: PipelineResult): Map<String, TheirsArtifact> {
        val endpoints = result.publicMessagePaths()
        generatedArtifacts = result.renderedArtifacts
            .filter { artifact -> artifact.outputKind != ArtifactOutputKind.CHECKED_IN_SOURCE }
        return result.renderedArtifacts
            .filter { artifact -> artifact.outputKind == ArtifactOutputKind.CHECKED_IN_SOURCE }
            .associate { artifact ->
                artifact.outputPath to TheirsArtifact(artifact.content, artifact.ownership, artifact.outputPath in endpoints)
            }
            .toSortedMap().also { tree ->
                tree.keys.firstOrNull { !safeSourcePath(it) }?.let { throw KeelLockException("invalid source path: $it") }
            }
    }

    private fun writeGeneratedArtifacts() {
        generatedArtifacts.forEach { artifact ->
            val target = projectDir.resolve(artifact.outputPath)
            Files.createDirectories(target.parent)
            Files.writeString(target, artifact.content)
        }
    }

    private fun generatorHome(config: ProjectConfig): Path =
        config.regeneration.generatorHome?.let(Path::of)
            ?: Path.of(System.getProperty("user.home"), ".keel", "generators")
}
