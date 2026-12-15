package com.only4.keel.plugin.pipeline.gradle

import com.only4.keel.model.loader.KeelModel
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.api.ConflictPolicy
import com.only4.keel.plugin.pipeline.api.RenderedArtifact
import com.only4.keel.plugin.pipeline.core.GeneratedSourcePaths
import com.only4.keel.plugin.pipeline.core.OutputBatch
import com.only4.keel.plugin.pipeline.core.checkOutputPaths
import org.gradle.api.DefaultTask
import org.gradle.api.Project
import org.gradle.api.file.FileCollection
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import java.io.IOException
import java.nio.file.DirectoryNotEmptyException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path

@DisableCachingByDefault(because = "Generates and merges author-owned source files with conflict-policy side effects")
abstract class KeelGenerateTask : DefaultTask() {
    @get:Classpath
    val pipelineExtensionClasspath: FileCollection
        get() = pipelineExtensionClasspath(project)

    @TaskAction
    fun generate() {
        val inputs = authoringInputs(project)
        val config = sourceTaskConfig(inputs.config)
        exportSourcePlan(project, config, inputs.model, generatedSourcesOnly = false)
    }
}

/** Both tasks must resolve ownership before touching the previous generation. */
internal fun exportSourcePlan(
    project: Project,
    config: ProjectConfig,
    model: KeelModel?,
    generatedSourcesOnly: Boolean,
) {
    val result = buildSourceRunner(
        project, config, exportEnabled = false, generatedSourcesOnly = generatedSourcesOnly, model = model,
    ).run(config)
    result.diagnostics?.contractLayout?.let { project.logger.warn(it.diagnostic()) }
    publishSourceOutputs(project, config, result.renderedArtifacts, generatedSourcesOnly)
}

internal fun publishSourceOutputs(
    project: Project,
    config: ProjectConfig,
    artifacts: List<RenderedArtifact>,
    generatedSourcesOnly: Boolean,
) {
    val rootProject = project.rootProject
    val root = rootProject.projectDir.canonicalFile.toPath()
    // Gradle may expose a Windows short path for buildDirectory and a long
    // path for projectDir. Canonicalize only the root prefix, never a child link.
    fun rooted(path: Path): Path {
        val normalized = path.toAbsolutePath().normalize()
        if (normalized.startsWith(root)) return normalized
        require(normalized.nameCount > root.nameCount)
        val suffix = normalized.subpath(root.nameCount, normalized.nameCount)
        val prefix = normalized.root.resolve(normalized.subpath(0, root.nameCount))
        require(prefix.toFile().canonicalFile.toPath() == root) { "Generated output outside root project" }
        return root.resolve(suffix)
    }
    val batch = OutputBatch(root)
    checkOutputPaths(project.projectDir.toPath(), artifacts.map { it.outputPath })
    val managed = generatedSourceManagedOutputDirectories(rootProject, config).map {
        validateGeneratedSourceCleanupTarget(rootProject, it)
        rooted(it.toPath())
    }
    fun relative(path: Path) = root.relativize(path).toString()
    checkOutputPaths(root, emptyList(), managed.map(::relative))
    val targets = artifacts.map { rooted(project.projectDir.toPath().resolve(it.outputPath)) }
    val keep = targets.toSet()
    val prune = mutableListOf<Path>()
    // Only the reserved generated roots are replaceable. Do not clear them before
    // export: stale files, replacements and the managed-root manifest commit together.
    for (dir in managed) {
        if (Files.notExists(dir)) continue
        Files.walk(dir).use { paths ->
            paths.forEach { path ->
                if (Files.isDirectory(path, NOFOLLOW_LINKS)) prune.add(path)
                else if (path !in keep) batch.remove(relative(path))
            }
        }
    }
    artifacts.forEachIndexed { index, artifact ->
        val path = targets[index]
        val managedOutput = artifact.outputKind in GeneratedSourcePaths.generatedOutputKinds && managed.any(path::startsWith)
        batch.write(relative(path), artifact.content, if (managedOutput) ConflictPolicy.OVERWRITE else artifact.conflictPolicy)
    }
    val required = if (generatedSourcesOnly) generatedSourceOutputDirectories(rootProject, config).map { rooted(it.toPath()) }
        else emptyList()
    required.forEach { batch.ensureDirectory(relative(it)) }
    val state = rooted(generatedSourceManagedRootsStateFile(rootProject).toPath())
    batch.write(relative(state), generatedSourceManagedRootsContent(rootProject, config))
    batch.commit()
    for (dir in prune.asReversed()) {
        if (dir !in required && targets.none { it.startsWith(dir) }) {
            try {
                Files.deleteIfExists(dir)
            } catch (_: DirectoryNotEmptyException) {
                // Never recursively remove a directory that gained files.
            } catch (failure: IOException) {
                project.logger.warn("Could not prune empty Keel directory ${relative(dir)}: ${failure.javaClass.simpleName}")
            }
        }
    }
}
