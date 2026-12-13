package com.only4.keel.plugin.pipeline.core.regeneration

import com.only4.keel.model.loader.KeelModelLoader
import com.only4.keel.plugin.pipeline.api.ArtifactOwnership
import com.only4.keel.plugin.pipeline.api.ArtifactOutputKind
import com.only4.keel.plugin.pipeline.config.KeelConfigLoader
import com.only4.keel.plugin.pipeline.core.KeelRenderer
import java.io.PrintStream
import java.nio.file.Files

/**
 * `keel accept`：零冲突后以磁盘现状推进 lock。它是“我确认这份代码就是新的对齐点”。
 */
class KeelAcceptEngine(
    private val projectDir: java.nio.file.Path,
    private val pluginJars: List<java.nio.file.Path> = emptyList(),
    private val currentVersion: String,
    private val verbose: Boolean,
    private val out: PrintStream,
    private val err: PrintStream,
) {
    fun run(): Int {
        val loaded = KeelConfigLoader.load(projectDir)
        val lockPath = projectDir.resolve(loaded.config.regeneration.lockFile)
        val lock = KeelLockCodec.read(lockPath)
            ?: throw KeelPreconditionException("$lockPath: 期望 存在的 lock；实际 未找到")
        val model = KeelModelLoader.load(loaded.yamlTree, projectDir)
        val plan = KeelRenderer(projectDir).plan(loaded.config, pluginJars)
        val artifacts = plan.renderedArtifacts
            .filter { artifact -> artifact.outputKind == ArtifactOutputKind.CHECKED_IN_SOURCE }
            .associateBy { artifact -> artifact.outputPath }
        val planned = artifacts.keys
        planned.firstOrNull { !safeSourcePath(it) }?.let { throw KeelLockException("invalid source path: $it") }

        preflightRegeneration(projectDir, planned + lock.outputs.map { it.path }, loaded.config.regeneration.lockFile)

        val outputs = planned
            .filter { path -> Files.isRegularFile(projectDir.resolve(path)) }
            .sorted()
            .map { path -> LockOutput(path, Digests.sha256File(projectDir.resolve(path))) }
        val identity = generationIdentity(
            projectDir, currentVersion, Digests.canonicalModelDigest(model.canonicalYaml()), pluginJars, model,
            loaded.config.templates.overrideDirs, plan.planItems.map { it.templateId },
        )
        val pending = try {
            Pending(projectDir).read(lock)
        } catch (failure: KeelPreconditionException) {
            err.println(failure.message)
            null
        }
        plan.requireModelAddons(identity, lock, pending?.takeIf { it.conflict })
        val replayedOutputs = if (pending?.fingerprint != identity.fingerprint) {
            if (pending?.conflict == true) {
                throw KeelPreconditionException("INPUTS_CHANGED_AFTER_RENDER: resolve the conflict and run keel update first")
            }
            val replay = BaselineRenderer(projectDir, currentVersion, pluginJars)
            val committed = replay.committed()
            // Reverting a template to HEAD is also a template change if the working lock
            // still describes a newer rendering. Shared files have no OWNED drift check.
            if (committed?.fingerprint != identity.fingerprint ||
                lock.extensionsDigest != identity.extensionsDigest || lock.configDigest != identity.configDigest
            ) {
                throw KeelPreconditionException("INPUTS_CHANGED_AFTER_RENDER: run keel update first")
            }
            replay.replay(committed, java.nio.file.Path.of("."))
            committed.outputsByPath
        } else null
        val recorded = lock.outputsByPath
        val suppressed = lock.suppressed.toMutableSet()
        val conflict = pending?.takeIf { it.conflict }
        val managed = conflict?.tree?.keys ?: recorded.keys
        val endpoints = plan.publicMessagePaths()
        for (output in outputs) {
            val path = output.path
            if (path in suppressed || path !in managed) throw KeelConflictException("UNMANAGED_PATH_OCCUPIED: $path")
            val artifact = artifacts.getValue(path)
            if (artifact.ownership != ArtifactOwnership.SHARED) {
                val expected = if (conflict != null) conflict.expectedOwned(path, recorded[path]) else recorded[path]
                if (output.merged != expected) {
                    if (artifact.ownership == ArtifactOwnership.OWNED) throw KeelConflictException("OWNED_FILE_DRIFT: $path")
                    val disk = Files.readString(projectDir.resolve(path))
                    contractDifference(artifact.content, disk, path in endpoints)?.let {
                        throw KeelConflictException("OWNED_FILE_DRIFT: $path:${it.line} expected ${it.expected}, found ${it.actual}")
                    }
                }
                if (replayedOutputs != null && lock.fingerprint != identity.fingerprint &&
                    output.merged != replayedOutputs[path] && output.merged != Digests.sha256(artifacts.getValue(path).content)
                ) {
                    throw KeelPreconditionException("INPUTS_CHANGED_AFTER_RENDER: run keel update first: $path")
                }
            }
        }
        // A restored HEAD input cannot turn an unrendered addition into a user deletion.
        val unrendered = planned - managed - suppressed
        if (unrendered.isNotEmpty()) {
            throw KeelPreconditionException("INPUTS_CHANGED_AFTER_RENDER: run keel update first: ${unrendered.sorted()}")
        }
        suppressed += planned - outputs.map { it.path }.toSet()
        if (conflict != null) {
            // Retain the pure tree for further edits, but finish the parent-lock continuation.
            Pending(projectDir).publish(lock, identity, artifacts.mapValues { it.value.content })
        }
        KeelLockCodec.write(lockPath, identity.copy(outputs = outputs, suppressed = suppressed.sorted()))
        if (verbose) {
            outputs.forEach { output -> out.println("accept ${output.path}") }
        }
        out.println("accepted ${outputs.size} outputs; wrote $lockPath")
        return 0
    }
}
