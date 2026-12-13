package com.only4.keel.cli

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.SerializationFeature
import com.only4.keel.analyzer.observe.KotlinObservationSource
import com.only4.keel.analyzer.observe.KotlinStructureObserver
import com.only4.keel.analyzer.verification.VerificationDrift
import com.only4.keel.model.loader.KeelModelLoader
import com.only4.keel.plugin.pipeline.api.ArtifactOutputKind
import com.only4.keel.plugin.pipeline.api.ArtifactOwnership
import com.only4.keel.plugin.pipeline.config.KeelConfigLoader
import com.only4.keel.plugin.pipeline.core.KeelRenderer
import com.only4.keel.regeneration.Digests
import com.only4.keel.regeneration.KeelLock
import com.only4.keel.regeneration.KeelLockCodec
import com.only4.keel.regeneration.KeelLockException
import com.only4.keel.regeneration.KeelPreconditionException
import com.only4.keel.regeneration.publicMessagePaths
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.invariantSeparatorsPathString

private val analysisJson = ObjectMapper().enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)

internal fun verifyCommand(arguments: List<String>, runningVersion: String, out: PrintStream, err: PrintStream): Int {
    val parsed = projectArguments("verify", arguments)
    val report = verifyProject(parsed.projectDir, parsed.pluginJars, runningVersion, parsed.verbose, err)
    val payload = linkedMapOf<String, Any>("drift" to report.drift, "generationFingerprint" to report.generationFingerprint)
    if (report.conflicts.isNotEmpty()) payload["conflicts"] = report.conflicts
    out.println(analysisReportJson(payload))
    return report.exitCode
}

/** The same read-only verification report consumed by `keel verify` and the Agent drift section. */
data class VerificationReport(
    val drift: List<VerificationDrift>,
    val conflicts: List<String> = emptyList(),
    val generationFingerprint: String = "",
) {
    val exitCode: Int
        get() = when {
            conflicts.isNotEmpty() -> EXIT_CONFLICT
            drift.isNotEmpty() -> EXIT_DRIFT
            else -> EXIT_SUCCESS
        }
}

fun verifyProject(
    project: Path,
    plugins: List<Path>,
    runningVersion: String,
    verbose: Boolean,
    err: PrintStream,
): VerificationReport {
    val projectDir = project.toAbsolutePath().normalize()
    val loaded = KeelConfigLoader.load(projectDir)
    val model = KeelModelLoader.load(loaded.yamlTree, projectDir)
    val lockPath = projectDir.resolve(loaded.config.regeneration.lockFile)
    val lock = KeelLockCodec.read(lockPath)
        ?: throw KeelPreconditionException("$lockPath: keel.lock 不存在；请先执行 keel update")
    val managedPaths = lock.outputsByPath.keys
    val managedSources = managedKotlinSources(projectDir, managedPaths)
    val conflicts = (managedPaths + managedSources).filter { path ->
        val source = projectDir.resolve(path)
        Files.isRegularFile(source) && conflictMarker(Files.readString(source))
    }
    if (conflicts.isNotEmpty()) {
        return VerificationReport(emptyList(), conflicts.sorted(), lock.fingerprint)
    }

    if (lock.generatorVersion != runningVersion) {
        throw KeelPreconditionException(
            "keel verify requires generator ${lock.generatorVersion}; current generator is $runningVersion",
        )
    }
    val plan = KeelRenderer(projectDir).plan(loaded.config, plugins)
    plan.warnings.forEach(err::println)
    val expected = plan.renderedArtifacts
        .filter { it.outputKind == ArtifactOutputKind.CHECKED_IN_SOURCE && it.outputPath !in lock.suppressed }
        .associateBy { it.outputPath }
    val drift = mutableListOf<VerificationDrift>()
    val currentModelDigest = Digests.canonicalModelDigest(model.canonicalYaml())
    val identity = com.only4.keel.regeneration.generationIdentity(
        projectDir, runningVersion, currentModelDigest, plugins, model,
        loaded.config.templates.overrideDirs, plan.planItems.map { it.templateId },
    )
    if (identity.fingerprint != lock.fingerprint) {
        drift += VerificationDrift("generation", 1, "signature-mismatch", lock.fingerprint, identity.fingerprint)
    }
    if (currentModelDigest != lock.modelDigest) {
        drift += VerificationDrift(
            "model",
            1,
            "signature-mismatch",
            lock.modelDigest,
            currentModelDigest,
        )
    }
    (managedPaths + expected.keys).forEach { path ->
        when {
            path !in expected -> drift += VerificationDrift(path, 1, "extra-element", "not planned", "locked file")
            !Files.isRegularFile(projectDir.resolve(path)) ->
                drift += VerificationDrift(path, 1, "missing-element", "file", "missing")
        }
    }
    // Conventional callback files are project code, not missing model declarations.
    val behaviorFiles = plan.planItems.asSequence()
        .filter { it.templateId == "aggregate/entity.kt.peb" && it.context["aggregateRoot"] == true }
        .map { it.outputPath.removeSuffix(".kt") + "Behavior.kt" }
        .toSet()
    managedSources.asSequence()
        .filterNot { it in behaviorFiles }
        .filter { it !in managedPaths && it !in expected.keys && it !in lock.suppressed }
        .forEach { extra ->
            drift += VerificationDrift(extra, 1, "extra-element", "not declared by the model", "unmanaged file")
        }
    if (drift.isEmpty()) {
        val entities = plan.planItems.filter { it.templateId == "aggregate/entity.kt.peb" }
            .mapTo(mutableSetOf()) { it.outputPath }
        val contracts = expected.filterValues { it.ownership == ArtifactOwnership.ANNOTATED }.keys
        // Never let a project template serve as evidence of its own mappings or message structure.
        val official = if ((entities.isEmpty() && contracts.isEmpty()) || loaded.config.templates.overrideDirs.isEmpty()) expected else {
            val defaults = loaded.config.copy(templates = loaded.config.templates.copy(overrideDirs = emptyList()))
            KeelRenderer(projectDir).plan(defaults, plugins).renderedArtifacts.associateBy { it.outputPath }
        }
        val baseline = expected.filterKeys { it.endsWith(".kt") }.mapValues { (path, artifact) ->
            if (path in entities || path in contracts) official.getValue(path) else artifact
        }
        drift += compareVerificationIr(projectDir, baseline, verbose, err, entities, plan.publicMessagePaths())
    }
    return VerificationReport(drift.distinct().sortedWith(
        compareBy(VerificationDrift::path, VerificationDrift::line, VerificationDrift::kind, VerificationDrift::expected),
    ), generationFingerprint = lock.fingerprint)
}

internal fun observeCommand(arguments: List<String>, out: PrintStream): Int {
    val parsed = projectArguments("observe", arguments)
    val target = parsed.outPath ?: throw KeelUsageException("observe 缺少 --out <file>")
    val loaded = KeelConfigLoader.load(parsed.projectDir)
    KeelModelLoader.load(loaded.yamlTree, parsed.projectDir)
    val lock = requireLock(parsed.projectDir.resolve(loaded.config.regeneration.lockFile))
    val sources = managedKotlinSources(parsed.projectDir, lock.outputsByPath.keys).map { relative ->
        val text = Files.readString(parsed.projectDir.resolve(relative))
        KotlinObservationSource(relative, text, conflictMarker(text))
    }
    val graph = KotlinStructureObserver.observe(sources)
    val payload = linkedMapOf<String, Any?>(
        "complete" to graph.complete,
        "nodes" to graph.nodes.map { node ->
            linkedMapOf("id" to node.id, "kind" to node.kind, "sourceFile" to node.sourceFile, "sourceLine" to node.sourceLine)
        },
        "relationships" to graph.relationships.map { relationship ->
            linkedMapOf(
                "from" to relationship.from,
                "to" to relationship.to,
                "kind" to relationship.kind,
                "sourceFile" to relationship.sourceFile,
                "sourceLine" to relationship.sourceLine,
            )
        },
    )
    Files.createDirectories(target.toAbsolutePath().normalize().parent)
    Files.writeString(target, analysisReportJson(payload) + "\n")
    out.println("observed graph into $target")
    return EXIT_SUCCESS
}

internal fun requireLock(path: Path): KeelLock =
    KeelLockCodec.read(path) ?: throw KeelLockException("$path: keel.lock 不存在；请先执行 keel update")

private fun conflictMarker(text: String): Boolean =
    text.lineSequence().any { line -> line.startsWith("<<<<<<< ") || line == "=======" || line.startsWith(">>>>>>> ") }

private fun managedKotlinSources(project: Path, paths: Set<String>): List<String> {
    val roots = paths.map { path -> project.resolve(path).normalize().parent }.distinct()
    return buildSet {
        roots.filter { root -> roots.none { other -> other != root && root.startsWith(other) } }.forEach { root ->
            if (!Files.isDirectory(root)) return@forEach
            Files.walk(root).use { files ->
                files.filter { Files.isRegularFile(it) && it.fileName.toString().endsWith(".kt") }
                    .forEach { add(project.relativize(it).invariantSeparatorsPathString) }
            }
        }
    }.sorted()
}

internal fun analysisReportJson(value: Any): String = analysisJson.writeValueAsString(value)
