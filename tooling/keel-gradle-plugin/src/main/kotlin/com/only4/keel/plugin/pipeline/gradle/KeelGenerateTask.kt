package com.only4.keel.plugin.pipeline.gradle

import com.only4.keel.model.loader.KeelModel
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.core.FilesystemArtifactExporter
import org.gradle.api.DefaultTask
import org.gradle.api.Project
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
    cleanGeneratedSourceOutputDirectories(project.rootProject, config)
    FilesystemArtifactExporter(project.projectDir.toPath()).export(result.renderedArtifacts)
    if (generatedSourcesOnly) ensureGeneratedSourceOutputDirectories(project.rootProject, config)
    recordManagedGeneratedSourceOutputDirectories(project.rootProject, config)
}
