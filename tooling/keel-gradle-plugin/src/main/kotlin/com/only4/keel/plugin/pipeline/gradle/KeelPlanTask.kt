package com.only4.keel.plugin.pipeline.gradle

import com.only4.keel.plugin.pipeline.api.PlanOutcome
import com.only4.keel.plugin.pipeline.api.PlanReport
import com.only4.keel.plugin.pipeline.api.PipelineDiagnosticsException
import com.only4.keel.plugin.pipeline.json.PipelineJson
import org.gradle.api.DefaultTask
import org.gradle.api.file.FileCollection
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.options.Option
import org.gradle.work.DisableCachingByDefault

@DisableCachingByDefault(because = "Produces a diagnostic plan from project configuration and undeclared source inputs")
abstract class KeelPlanTask : DefaultTask() {
    private var checkContractDependencies = false

    @Option(option = "check-contract-dependencies", description = "Check JVM contract dependencies, not consumer compilation.")
    fun checkContractDependencies(enabled: Boolean) {
        checkContractDependencies = enabled
    }

    @get:Classpath
    val pipelineExtensionClasspath: FileCollection
        get() = pipelineExtensionClasspath(project)

    @TaskAction
    fun runPlan() {
        val inputs = authoringInputs(project)
        val config = sourceTaskConfig(inputs.config)
        val outputFile = project.layout.buildDirectory.file("keel/plan.json").get().asFile
        outputFile.parentFile.mkdirs()
        try {
            val result = buildSourceRunner(project, config, exportEnabled = false, model = inputs.model).run(config)
            result.diagnostics?.contractLayout?.let { layout ->
                if (checkContractDependencies) verifyContractDependencies(project, layout)
                project.logger.warn(layout.diagnostic())
            }
            writePlanReport(
                outputFile = outputFile,
                report = PlanReport(
                    items = result.planItems,
                    outcome = PlanOutcome.SUCCEEDED,
                    diagnostics = result.diagnostics,
                    evidence = planEvidence(project, config, inputs.model),
                )
            )
        } catch (error: PipelineDiagnosticsException) {
            writePlanReport(
                outputFile = outputFile,
                report = PlanReport(
                    items = emptyList(),
                    outcome = PlanOutcome.FAILED,
                    diagnostics = error.diagnostics,
                    evidence = planEvidence(project, config, inputs.model),
                )
            )
            throw error
        }
    }

    private fun writePlanReport(outputFile: java.io.File, report: PlanReport) {
        val mapper = PipelineJson.newMapper(includeNulls = true)
        outputFile.writeText(PipelineJson.prettyWriter(mapper).writeValueAsString(report))
    }
}
