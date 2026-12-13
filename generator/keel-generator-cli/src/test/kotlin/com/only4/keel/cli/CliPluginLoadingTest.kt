package com.only4.keel.cli

import com.only4.keel.plugin.pipeline.api.ArtifactAddonContext
import com.only4.keel.plugin.pipeline.api.ArtifactAddonProvider
import com.only4.keel.plugin.pipeline.api.ArtifactPlanItem
import com.only4.keel.plugin.pipeline.api.ConflictPolicy
import com.only4.keel.plugin.pipeline.api.PIPELINE_EXTENSION_SPI_VERSION
import com.only4.keel.plugin.pipeline.api.PipelineContribution
import com.only4.keel.plugin.pipeline.api.PipelineExtensionDescriptor
import com.only4.keel.plugin.pipeline.api.PipelineExtensionProvider
import com.only4.keel.plugin.pipeline.core.regeneration.KeelAcceptEngine
import com.only4.keel.plugin.pipeline.core.regeneration.KeelUpdateEngine
import com.only4.keel.plugin.pipeline.core.regeneration.KeelPreconditionException
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class CliPluginLoadingTest {
    @Test
    fun externalOverrideReplaysAddonBuildSegment(@TempDir tempDir: Path) =
        replayReport(tempDir, "company", "build", ReportProvider::class.java)

    @Test
    fun codegenOverrideTracksBuildTemplateOnly(@TempDir tempDir: Path) =
        replayReport(tempDir, "codegen/templates", "build", ReportProvider::class.java)

    @Test
    fun codegenOverrideTracksKotlinCacheTemplateOnly(@TempDir tempDir: Path) =
        replayReport(tempDir, "codegen/templates", ".kotlin", KotlinReportProvider::class.java)

    private fun replayReport(tempDir: Path, root: String, segment: String, provider: Class<*>) {
        val project = CliTestSupport.copyParityFixture(tempDir.resolve("project"))
        CliTestSupport.enableTemplateOverride(project)
        val config = project.resolve("keel.yaml")
        Files.writeString(config, Files.readString(config).replace("[codegen/templates]", "[$root]"))
        val template = project.resolve("$root/addons/foo/$segment/report.kt.peb")
        Files.createDirectories(template.parent)
        Files.writeString(template, "first")
        val jar = tempDir.resolve("plugin.jar")
        CliTestSupport.createPluginJar(jar, provider.name)
        fun update() = KeelUpdateEngine(project, listOf(jar), "1.0.0", false, false, System.out, System.err).run()
        fun git(vararg args: String) {
            val process = ProcessBuilder("git", "-c", "user.name=test", "-c", "user.email=test@example.com", *args)
                .directory(project.toFile()).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().readText()
            assertEquals(0, process.waitFor(), output)
        }
        git("init")
        git("config", "core.autocrlf", "false")
        git("add", ".")
        git("commit", "-m", "inputs")
        assertEquals(0, update())
        val marker = project.resolve("plugin-marker.txt")
        assertEquals("first", Files.readString(marker).trim())
        git("add", ".", ":!build")
        git("commit", "-m", "baseline")
        val lock = project.resolve("keel.lock")
        val baseline = Files.readString(lock)
        Files.writeString(template.resolveSibling("unrelated.kt.peb"), "ignored")
        assertEquals(0, update())
        assertEquals(baseline, Files.readString(lock))
        assertTrue(project.resolve("build").toFile().deleteRecursively())
        Files.writeString(template, "second")
        assertThrows<KeelPreconditionException> {
            KeelAcceptEngine(project, listOf(jar), "1.0.0", false, System.out, System.err).run()
        }
        assertEquals(0, update())
        assertEquals("second", Files.readString(marker).trim())

        val before = CliTestSupport.treeHash(project)
        CliTestSupport.createPluginJar(jar, TraversalProvider::class.java.name)
        val rejected = assertThrows<IllegalArgumentException> { update() }
        assertTrue(rejected.message!!.contains("addons/foo/build/../build/report.kt.peb"))
        assertEquals(before, CliTestSupport.treeHash(project))
    }

    @Test
    fun loadsPluginJarsAndRendersPluginArtifacts(@TempDir tempDir: Path) {
        val projectDir = CliTestSupport.copyParityFixture(tempDir.resolve("project"))
        CliTestSupport.enableTemplateOverride(projectDir)
        val addonTemplate = projectDir.resolve(
            "codegen/templates/addons/${BasePluginProvider.ADDON_ID}/plugin-marker.peb",
        )
        Files.createDirectories(addonTemplate.parent)
        Files.writeString(addonTemplate, "plugin marker\n")

        val jar = tempDir.resolve("plugin.jar")
        CliTestSupport.createPluginJar(jar, SinglePluginProvider::class.java.name)

        val baselineOut = tempDir.resolve("baseline")
        val baseline = CliTestSupport.run(
            "render",
            "--project", projectDir.toString(),
            "--out", baselineOut.toString(),
        )
        assertEquals(0, baseline.exit, baseline.stderr)
        assertEquals(false, Files.exists(baselineOut.resolve("plugin-marker.txt")))

        val out = tempDir.resolve("out")
        val cli = CliTestSupport.run(
            "render",
            "--project", projectDir.toString(),
            "--out", out.toString(),
            "--plugin", jar.toString(),
        )

        assertEquals(0, cli.exit, cli.stderr)
        assertEquals("", cli.stderr)
        // "生效"= 插件计划项真的参与了渲染并落盘，而不是只被 ServiceLoader 读到。
        assertEquals("plugin marker", Files.readString(out.resolve("plugin-marker.txt")).trim())
        assertEquals(CliTestSupport.fileCount(baselineOut) + 1, CliTestSupport.fileCount(out))
    }

    @Test
    fun externalAddonOwnsPrivateShapeAndReceivesOnlyItsSlice(@TempDir tempDir: Path) {
        val project = CliTestSupport.copyParityFixture(tempDir.resolve("project"))
        CliTestSupport.enableTemplateOverride(project)
        val template = project.resolve("codegen/templates/addons/${BasePluginProvider.ADDON_ID}/plugin-marker.peb")
        Files.createDirectories(template.parent)
        Files.writeString(template, "{{ marker }}")
        val jar = tempDir.resolve("custom.jar")
        CliTestSupport.createPluginJar(jar, SinglePluginProvider::class.java.name)
        val slice = project.resolve("model/custom.model.yaml")
        val out = tempDir.resolve("out")
        fun render(label: String): CliRun {
            Files.writeString(slice, """
                extensions:
                  cli-test-plugin:
                    SinglePluginProvider-addon: { label: "$label" }
            """.trimIndent())
            return CliTestSupport.run("render", "--project", project.toString(), "--out", out.toString(), "--plugin", jar.toString())
        }
        val invalid = render("")
        assertTrue(invalid.exit != 0)
        assertTrue(invalid.stderr.contains("custom.model.yaml:extensions.cli-test-plugin.SinglePluginProvider-addon: label required"), invalid.stderr)
        val valid = render("green")
        assertEquals(0, valid.exit, valid.stderr)
        assertEquals("green", Files.readString(out.resolve("plugin-marker.txt")).trim())
    }

    @Test
    fun validatorRendersFromModelWithoutExternalFiles(@TempDir project: Path) {
        Files.writeString(project.resolve("keel.yaml"), """
            project: {basePackage: com.example, layout: multi-module}
            modules: {contract: contract, domain: domain, application: application, adapter: adapter, start: start}
            pipelineExtensions:
              keel:
                contributions:
                  only-engine-validator: {}
        """.trimIndent())
        Files.writeString(Files.createDirectories(project.resolve("model")).resolve("sample.model.yaml"), """
            project: {name: demo}
            extensions:
              keel:
                only-engine-validator:
                  - package: com.example.application.commands
                    name: ValidConfig
                    message: invalid
                    targets: [FIELD, VALUE_PARAMETER]
                    valueType: com.fasterxml.jackson.databind.JsonNode
        """.trimIndent())
        val out = project.resolve("out")
        val cli = CliTestSupport.run("render", "--project", project.toString(), "--out", out.toString())
        assertEquals(0, cli.exit, cli.stderr)
        val source = Files.readString(out.resolve("application/src/main/kotlin/com/example/application/commands/ValidConfig.kt"))
        assertTrue(source.contains("package com.example.application.commands"))
        assertTrue(source.contains("annotation class ValidConfig("))
        assertTrue(source.contains("class Validator : ConstraintValidator<ValidConfig, JsonNode>"))
    }

    @Test
    fun duplicatePluginIdFails(@TempDir tempDir: Path) {
        val jar = tempDir.resolve("duplicate-plugin.jar")
        CliTestSupport.createPluginJar(
            jar,
            SinglePluginProvider::class.java.name,
            DuplicatePluginProvider::class.java.name,
        )
        val out = tempDir.resolve("out")

        val cli = CliTestSupport.run(
            "render",
            "--project", CliTestSupport.parityFixture.toString(),
            "--out", out.toString(),
            "--plugin", jar.toString(),
        )

        assertEquals(2, cli.exit)
        assertEquals("", cli.stdout)
        assertTrue(cli.stderr.contains("duplicate pipeline extension id: cli-test-plugin"))
    }

    abstract class BasePluginProvider(
        private val addonId: String? = null,
        private val template: String = "plugin-marker.peb",
    ) : PipelineExtensionProvider {
        companion object {
            const val ADDON_ID = "SinglePluginProvider-addon"
        }

        override val descriptor: PipelineExtensionDescriptor = PipelineExtensionDescriptor(
            id = "cli-test-plugin",
            displayName = "CLI Test Plugin",
            spiVersion = PIPELINE_EXTENSION_SPI_VERSION,
        )

        override val contributions: List<PipelineContribution> = listOf(
            object : ArtifactAddonProvider {
                override val id: String = addonId ?: (this@BasePluginProvider.javaClass.simpleName + "-addon")

                override fun plan(context: ArtifactAddonContext): List<ArtifactPlanItem> = listOf(
                    ArtifactPlanItem(
                        generatorId = "cli-test-plugin",
                        moduleRole = "project",
                        templateId = "addons/$id/$template",
                        outputPath = "plugin-marker.txt",
                        context = context.modelInputs.singleOrNull()?.let { input ->
                            val label = (input.content as Map<*, *>)["label"] as? String
                            require(!label.isNullOrBlank()) { "${input.file}:${input.path}: label required" }
                            mapOf("marker" to label)
                        }.orEmpty(),
                        conflictPolicy = ConflictPolicy.SKIP,
                    ),
                )
            }
        )
    }

    class SinglePluginProvider : BasePluginProvider()
    class ReportProvider : BasePluginProvider("foo", "build/report.kt.peb")
    class KotlinReportProvider : BasePluginProvider("foo", ".kotlin/report.kt.peb")
    class TraversalProvider : BasePluginProvider("foo", "build/../build/report.kt.peb")

    class DuplicatePluginProvider : BasePluginProvider()
}
