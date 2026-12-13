package com.only4.keel.plugin.pipeline.gradle

import org.gradle.api.DefaultTask
import org.gradle.api.file.FileCollection
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.LocalState
import org.gradle.api.tasks.OutputDirectories
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import java.io.File

@DisableCachingByDefault(because = "Uses local managed-root history to clean stale generated outputs safely")
abstract class KeelGenerateSourcesTask : DefaultTask() {
    private val authoring by lazy { authoringInputs(project) }
    private val config by lazy { generatedSourceTaskConfig(authoring.inferredConfig()) }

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

    @get:OutputDirectories
    val outputDirectories: FileCollection
        get() = project.files(
            generatedSourceManagedOutputDirectories(
                rootProject = project.rootProject,
                config = config,
            )
        )

    @get:LocalState
    val managedRootsState: File
        get() = generatedSourceManagedRootsStateFile(project.rootProject)

    @TaskAction
    fun generateSources() {
        cleanGeneratedSourceOutputDirectories(project.rootProject, config)
        buildSourceRunner(project, config, exportEnabled = true, generatedSourcesOnly = true, model = authoring.model).run(config)
        ensureGeneratedSourceOutputDirectories(project.rootProject, config)
        recordManagedGeneratedSourceOutputDirectories(project.rootProject, config)
    }
}
