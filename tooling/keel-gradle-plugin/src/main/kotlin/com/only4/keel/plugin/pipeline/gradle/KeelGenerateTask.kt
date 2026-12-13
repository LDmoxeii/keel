package com.only4.keel.plugin.pipeline.gradle

import org.gradle.api.DefaultTask
import org.gradle.api.file.FileCollection
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

@DisableCachingByDefault(because = "Generates and merges author-owned source files with conflict-policy side effects")
abstract class KeelGenerateTask : DefaultTask() {
    @get:Classpath
    val pipelineExtensionClasspath: FileCollection
        get() = pipelineExtensionClasspath(project)

    @TaskAction
    fun generate() {
        val inputs = authoringInputs(project)
        val config = sourceTaskConfig(inputs.config)
        cleanGeneratedSourceOutputDirectories(project.rootProject, config)
        buildSourceRunner(project, config, exportEnabled = true, model = inputs.model).run(config)
        recordManagedGeneratedSourceOutputDirectories(project.rootProject, config)
    }
}
