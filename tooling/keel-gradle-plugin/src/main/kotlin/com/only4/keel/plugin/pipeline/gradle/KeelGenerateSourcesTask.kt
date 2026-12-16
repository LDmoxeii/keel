package com.only4.keel.plugin.pipeline.gradle

import com.only4.keel.plugin.pipeline.core.checkOutputPaths
import org.gradle.api.DefaultTask
import org.gradle.api.file.FileCollection
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectories
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS

@DisableCachingByDefault(because = "Uses local managed-root history to clean stale generated outputs safely")
abstract class KeelGenerateSourcesTask : DefaultTask() {
    private val authoring by lazy { authoringInputs(project) }
    private val config by lazy { generatedSourceTaskConfig(authoring.inferredConfig()) }

    init {
        // Gradle ignores additions to output directories. An unrecorded source
        // must still go through ownership checks before the compiler sees it.
        outputs.upToDateWhen {
            val root = project.rootProject.projectDir.canonicalFile.toPath()
            val state = readGeneratedSourceState(project.rootProject)
            val directories = state.roots.values.distinct()
            checkOutputPaths(root, emptyList(), directories)
            directories.all { directory ->
                val dir = root.resolve(directory)
                Files.isDirectory(dir, NOFOLLOW_LINKS) && Files.walk(dir).use { paths ->
                    paths.allMatch { path ->
                        Files.isDirectory(path, NOFOLLOW_LINKS) ||
                            root.relativize(path).toFile().invariantSeparatorsPath in state.files
                    }
                }
            }
        }
    }

    @get:Input
    val inputSnapshot: String
        get() = generatedSourceTaskInputSnapshot(
            rootProject = project.rootProject,
            config = config,
        )

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    val inputFiles: FileCollection
        get() = generatedSourceTaskInputFiles(
            project = project,
            config = config,
            model = authoring.model,
        )

    @get:Classpath
    val pipelineExtensionClasspath: FileCollection
        get() = pipelineExtensionClasspath(project)

    @get:Input
    val addonInputHashes: Map<String, String>
        get() = addonInputHashes(project, config)

    @get:OutputDirectories
    val outputDirectories: FileCollection
        get() = project.files(
            generatedSourceManagedOutputDirectories(
                rootProject = project.rootProject,
                config = config,
            )
        )

    // A full keelGenerate may change ownership between identical compile requests.
    @get:OutputFile
    val managedRootsState: File
        get() = generatedSourceManagedRootsStateFile(project.rootProject)

    @TaskAction
    fun generateSources() {
        exportSourcePlan(project, config, authoring.model, generatedSourcesOnly = true)
    }
}
