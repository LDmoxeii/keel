package com.only4.keel.regeneration

import com.only4.keel.model.loader.KeelModelLoader
import com.only4.keel.plugin.pipeline.api.ArtifactAddonId
import com.only4.keel.plugin.pipeline.api.PipelineResult
import com.only4.keel.plugin.pipeline.config.KeelProjectConfig
import com.only4.keel.plugin.pipeline.core.KeelRenderer
import com.only4.keel.plugin.pipeline.core.PipelineExtensionLoader
import com.only4.keel.plugin.pipeline.core.declaredAddonInputs
import com.only4.keel.plugin.pipeline.core.safeTemplateId
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes

// Only checked-in source outputs reserve the build directory.
internal fun safeSourcePath(path: String): Boolean =
    safeTemplateId(path) && path.split('/').none { it.equals("build", true) }

/** Validate the complete write set before reading existing sources or applying any part of the plan. */
internal fun preflightRegeneration(
    root: Path,
    sources: Set<String>,
    lockFile: String,
    generated: List<String> = emptyList(),
) {
    // Validate the plan even when the project contains none of its outputs yet.
    val outputs = sources.toList() + generated + lockFile + "build/keel/regeneration/pending/current"
    val files = linkedMapOf<Path, String>()
    val directories = linkedMapOf<Path, String>()
    for (path in outputs) {
        val relative = Path.of(path).normalize()
        if (relative.isAbsolute || relative.startsWith("..") || files.put(relative, path) != null) {
            throw KeelConflictException("UNMANAGED_PATH_OCCUPIED: $path")
        }
        for (depth in 1 until relative.nameCount) {
            directories.putIfAbsent(relative.subpath(0, depth), path)
        }
    }
    files.keys.firstOrNull { it in directories }?.let {
        throw KeelConflictException("UNMANAGED_PATH_OCCUPIED: ${files[it]} is a directory for ${directories[it]}")
    }

    // Parents precede descendants so a link is rejected before accessing its target.
    for ((relative, path) in directories + files) {
        val entry = try {
            Files.readAttributes(root.resolve(relative), BasicFileAttributes::class.java, NOFOLLOW_LINKS)
        } catch (_: NoSuchFileException) {
            continue
        }
        // Windows junctions are reparse points (isOther), not symbolic links.
        val validType = if (relative in files) entry.isRegularFile else entry.isDirectory
        if (!validType || entry.isSymbolicLink || entry.isOther) {
            throw KeelConflictException("UNMANAGED_PATH_OCCUPIED: $path (blocked by $relative)")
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

private val excludedCodegenDirs = setOf("build", ".gradle", ".kotlin")

// Use the old plan's template IDs during replay, even when the model or generator has changed.
internal fun overrideCandidates(root: Path, dirs: List<String>, ids: List<String>): List<List<String>> {
    val project = root.toAbsolutePath().normalize()
    return ids.map { id ->
        require(safeTemplateId(id)) { "Invalid template ID: $id" }
        dirs.map { dir ->
            val file = Path.of(dir).resolve(id).normalize()
            require(file.startsWith(project)) { "Template outside project: $id" }
            project.relativize(file).toString().replace('\\', '/')
        }
    }
}

/** 一次调用只解析一次模型。历史基线先按锁内模板核实身份，不能提前运行当前生成器。 */
class GenerationInputs(private val loaded: KeelProjectConfig, private val plugins: List<Path>) {
    private val model = KeelModelLoader.load(loaded.yamlTree, loaded.projectDir)
    private val renderer = KeelRenderer(loaded.projectDir, model)
    val plan: PipelineResult by lazy { renderer.plan(loaded.config, plugins) }

    fun planWithDefaultTemplates(): PipelineResult {
        val defaults = loaded.config.templates.copy(overrideDirs = emptyList())
        return renderer.plan(loaded.config.copy(templates = defaults), plugins)
    }

    fun identity(version: String): KeelLock = identity(version, plan.planItems.map { it.templateId })

    internal fun identity(version: String, templateIds: List<String>): KeelLock {
        val root = loaded.projectDir
        val overrideDirs = loaded.config.templates.overrideDirs
        val inputs = model.extensions
        val fields = mutableListOf<String>()
        val codegen = root.resolve("codegen")
        if (!Files.notExists(codegen)) {
            Files.walk(codegen).use { paths ->
                paths.filter { Files.isRegularFile(it) }
                    .map { root.relativize(it).toString().replace('\\', '/') }
                    .filter { path -> path.split('/').none { it in excludedCodegenDirs } }
                    .sorted().forEach { path ->
                        fields.addAll(listOf("file", path, Digests.sha256File(root.resolve(path))))
                    }
            }
        }
        // Probe only planned names missed by the codegen walk. An excluded segment can
        // occur in either the override root or the template ID (addons/foo/build/...).
        val codegenRoot = codegen.toAbsolutePath().normalize()
        val hasUnscannedRoot = overrideDirs.any { dir ->
            val path = Path.of(dir)
            !path.startsWith(codegenRoot) || codegenRoot.relativize(path).any { it.toString() in excludedCodegenDirs }
        }
        val ids = if (overrideDirs.isNotEmpty()) {
            templateIds.distinct().filter { id ->
                hasUnscannedRoot || id.split('/').any { it in excludedCodegenDirs }
            }.sorted()
        } else emptyList()
        if (hasUnscannedRoot || ids.isNotEmpty()) {
            fields.add("template-overrides")
            overrideCandidates(root, overrideDirs, ids).forEachIndexed { index, candidates ->
                fields.addAll(listOf("template", ids[index]))
                val selected = candidates.firstOrNull { Files.exists(root.resolve(it)) }
                if (selected != null) {
                    fields.addAll(listOf("override", selected, Digests.sha256File(root.resolve(selected))))
                }
            }
        }
        if (plugins.isNotEmpty()) {
            plugins.map(Digests::sha256File).toSortedSet().forEach { fields.addAll(listOf("plugin", it)) }
            val parent = PipelineExtensionLoader::class.java.classLoader
            PipelineExtensionLoader.classLoader(plugins.map(Path::toFile), parent).use { loader ->
                val extensions = PipelineExtensionLoader.load(loader)
                extensions.providers.map { it.descriptor }.forEach {
                    fields.addAll(listOf("extension", it.id, it.spiVersion.toString()))
                }
                declaredAddonInputs(loaded.config, extensions.artifactAddons).forEach { input ->
                    fields.addAll(listOf(
                        "addon-input", input.owner.extensionId, input.owner.contributionId,
                        input.path, Digests.sha256(input.read(root)),
                    ))
                }
            }
        }
        return KeelLock(
            KeelLockCodec.DEFAULT_GENERATOR_COORDINATE, version, "keel.yaml",
            Digests.sha256(loaded.yamlText), generationDigest(fields), Digests.canonicalModelDigest(model.canonicalYaml()),
            emptyList(), emptyList(),
            inputs.map { ArtifactAddonId(it.extensionId, it.contributionId) }.distinct().sortedWith(addonOrder),
            ids,
        )
    }
}

// A declaration disappearing only proves removal when its provider is still present.
internal fun PipelineResult.requireModelAddons(identity: KeelLock, baseline: KeelLock?, conflict: Snapshot? = null) {
    val missing = (identity.modelAddons + baseline?.modelAddons.orEmpty() + conflict?.modelAddons.orEmpty())
        .toSet() - installedAddons
    if (missing.isNotEmpty()) {
        val ids = missing.joinToString { "extensions.${it.extensionId}.${it.contributionId}" }
        throw KeelPreconditionException("MISSING_MODEL_ADDON: $ids; restore the add-on before updating or accepting")
    }
}
