package com.only4.keel.plugin.pipeline.gradle

import com.only4.keel.model.loader.KeelModel
import com.only4.keel.plugin.pipeline.agent.AgentHashing
import com.only4.keel.plugin.pipeline.api.PipelineResult
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.api.ConflictPolicy
import com.only4.keel.plugin.pipeline.core.GeneratedSourcePaths
import com.only4.keel.plugin.pipeline.core.KeelPipeline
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
    val managedConfig = KeelPipeline.modelConfig(config, !model?.aggregates.isNullOrEmpty())
    publishSourceOutputs(project, managedConfig, result, generatedSourcesOnly)
}

internal fun publishSourceOutputs(
    project: Project,
    config: ProjectConfig,
    result: PipelineResult,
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
    val artifacts = result.renderedArtifacts
    checkOutputPaths(project.projectDir.toPath(), artifacts.map { it.outputPath })
    val previous = readGeneratedSourceState(rootProject)
    val managed = generatedSourceManagedOutputDirectories(rootProject, config, previous.roots).map {
        validateGeneratedSourceCleanupTarget(rootProject, it)
        rooted(it.toPath())
    }
    fun relative(path: Path) = root.relativize(path).toFile().invariantSeparatorsPath
    checkOutputPaths(root, emptyList(), managed.map(::relative))
    val targets = artifacts.map { rooted(project.projectDir.toPath().resolve(it.outputPath)) }
    val templates = result.planItems.associate { it.outputPath to it.templateId }
    val current = buildMap {
        artifacts.forEachIndexed { index, artifact ->
            val path = targets[index]
            if (artifact.outputKind in GeneratedSourcePaths.generatedOutputKinds && managed.any(path::startsWith)) {
                put(relative(path), GeneratedFile(
                    templates.getValue(artifact.outputPath), AgentHashing.sha256(artifact.content.toByteArray()),
                ))
            }
        }
    }
    val tracked = trackedGeneratedFiles(root, managed)
    val prune = mutableListOf<Path>()
    // Roots bound the search, not the permission to overwrite or remove a file.
    // A matching current render also accounts for output from keelUpdate.
    for (dir in managed) {
        if (Files.notExists(dir)) continue
        Files.walk(dir).use { paths ->
            paths.forEach { path ->
                if (Files.isDirectory(path, NOFOLLOW_LINKS)) {
                    prune.add(path)
                    return@forEach
                }
                val name = relative(path)
                val prior = previous.files[name]
                val next = current[name]
                require(Files.isRegularFile(path, NOFOLLOW_LINKS) && path !in tracked) {
                    "Keel cannot replace tracked or non-regular output $name; move it outside the generated root and retry"
                }
                val digest = AgentHashing.sha256(Files.readAllBytes(path))
                require(digest == prior?.sha256 || digest == next?.sha256) {
                    "Keel preserved $name (${prior?.templateId ?: "unknown owner"}): " +
                        "move local changes outside the generated root or restore the generated file and retry"
                }
                if (next == null) batch.remove(name)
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
    batch.write(relative(state), generatedSourceManagedRootsContent(rootProject, config, current))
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

private fun trackedGeneratedFiles(root: Path, managed: List<Path>): Set<Path> {
    if (managed.isEmpty() || generateSequence(root) { it.parent }.none { Files.exists(it.resolve(".git")) }) {
        return emptySet()
    }
    val paths = managed.map { root.relativize(it).toFile().invariantSeparatorsPath }
    val git = ProcessBuilder(listOf("git", "--literal-pathspecs", "ls-files", "-z", "--") + paths)
        .directory(root.toFile()).redirectError(ProcessBuilder.Redirect.INHERIT).start()
    val output = git.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    check(git.waitFor() == 0) { "Cannot check which Keel generated files are tracked; check the Git index and retry" }
    return output.split('\u0000').filter(String::isNotEmpty).mapTo(mutableSetOf(), root::resolve)
}
