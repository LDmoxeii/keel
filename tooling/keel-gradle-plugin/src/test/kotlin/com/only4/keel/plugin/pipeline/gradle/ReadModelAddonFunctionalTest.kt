package com.only4.keel.plugin.pipeline.gradle

import com.only4.keel.ddd.domain.repo.AbstractJpaRepository
import com.only4.keel.cli.runCli
import com.only4.keel.plugin.pipeline.api.PipelineExtensionProvider
import com.only4.keel.plugin.pipeline.json.PipelineJson
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path

class ReadModelAddonFunctionalTest(@param:TempDir private val project: Path) {
    private val mapper = PipelineJson.newMapper()
    private val root = "adapter/build/generated/keel/main/kotlin"
    private val path = "$root/demo/adapter/views/OrderCard.kt"
    private val source = project.resolve(path)
    private val compiled = project.resolve("adapter/build/classes/kotlin/main/demo/adapter/views/OrderCard.class")

    private fun report(name: String) = mapper.readTree(project.resolve("build/keel/$name.json").toFile())
    private fun freshness() = report("agent/ownership")["evidence"].first()["freshness"].asText()
    private fun location(type: Class<*>) = File(type.protectionDomain.codeSource.location.toURI())
    private fun runner(enabled: Boolean, vararg tasks: String) = FunctionalFixtureSupport.runner(
        project, *tasks, "--offline", "--max-workers=2",
        "-PgeneratorApiJar=${location(PipelineExtensionProvider::class.java)}",
        "-PrepositoryJar=${location(AbstractJpaRepository::class.java)}",
        *if (enabled) arrayOf("-PreadModel") else emptyArray(),
    )

    private fun rebuild(enabled: Boolean): String {
        val result = runner(enabled, "keelPlan", ":adapter:compileKotlin", ":adapter:inspectConsumer", "keelAgentSnapshot").build()
        assertEquals(TaskOutcome.SUCCESS, result.task(":keelGenerateSources")?.outcome)
        assertEquals(TaskOutcome.SUCCESS, result.task(":adapter:compileKotlin")?.outcome)
        assertEquals(enabled, Files.exists(source))
        assertEquals(enabled, Files.exists(compiled))
        val capabilities = report("agent/capabilities")
        assertFalse(capabilities.toString().contains("aggregate-projection"))
        assertEquals(enabled, capabilities["effective"].any { it["providerId"].asText() == "order-card" && it["status"].asText() == "ready" })
        assertEquals("fresh", freshness())
        for (report in listOf(report("plan"), report("agent/ownership"))) {
            val items = report["items"]
            val views = items.filter { it["generatorId"].asText() == "order-card" }
            assertEquals(if (enabled) 1 else 0, views.size)
            if (enabled) {
                val view = views.single()
                assertEquals("adapter", view["moduleRole"].asText())
                assertEquals(path, view["outputPath"].asText())
                assertEquals(root, view["resolvedOutputRoot"].asText())
                assertEquals("generated_source", view["outputKind"].asText().lowercase())
            }
        }
        return result.output.lineSequence().single { it.startsWith("consumer-classpath=") }
    }

    @Test
    fun retiredGeneratorIsNotSilentlyFilteredOrReportedAsInstalled() {
        FunctionalFixtureSupport.copyFixture(project, "read-model-addon")
        val config = project.resolve("keel.yaml")
        Files.writeString(config, Files.readString(config) + "\ngenerators:\n  aggregate-projection: {}\n")
        val error = ByteArrayOutputStream()
        assertEquals(2, runCli(arrayOf("render", "--project", project.toString()), System.out, PrintStream(error)))
        val agent = runner(false, "keelAgentSnapshot").buildAndFail()
        assertTrue(Files.exists(project.resolve("build/keel/agent/diagnostics.json")), agent.output)
        for (message in listOf(
            error.toString(), runner(false, "keelPlan").buildAndFail().output,
            runner(false, "keelGenerateSources").buildAndFail().output, report("agent/diagnostics").toString(),
        )) {
            assertTrue(message.contains("generators.aggregate-projection") && message.contains("keelPipeline"), message)
        }
        assertFalse(report("agent/capabilities").toString().contains("aggregate-projection"))
        assertFalse(Files.exists(source))
    }

    @Test
    fun consumeDeclaredFieldThenChangeAndUninstallWithoutChangingWriteSide() {
        FunctionalFixtureSupport.copyFixture(project, "read-model-addon")
        runner(false, "keelGenerate").build()
        val classpath = rebuild(false)
        val plan = report("plan")["items"]
        fun output(template: String, module: String): Path {
            val item = plan.single { it["templateId"].asText() == template }
            assertEquals(module, item["moduleRole"].asText())
            return project.resolve(item["outputPath"].asText())
        }
        val handler = output("design/query_handler.kt.peb", "adapter")
        Files.writeString(handler, Files.readString(handler).replace("TODO(\"set title\")", "\"handwritten\""))
        assertTrue(Files.readString(handler).contains("\"handwritten\""))
        val baseline = listOf(
            handler, output("design/query.kt.peb", "application"), output("aggregate/entity.kt.peb", "domain"),
            output("aggregate/repository.kt.peb", "adapter"),
        ).associateWith(Files::readString)
        fun unchanged() = baseline.forEach { (file, content) -> assertEquals(content, Files.readString(file)) }

        assertEquals(classpath, rebuild(true))
        assertTrue(Files.readString(source).contains("val title: String"))
        unchanged()
        assertEquals(TaskOutcome.UP_TO_DATE, runner(true, ":adapter:compileKotlin").build().task(":keelGenerateSources")?.outcome)
        val original = report("plan")["evidence"]["localInputIdentity"]
        Files.writeString(project.resolve("read-field.txt"), "reference")
        runner(true, "keelAgentSnapshot").build()
        assertEquals("stale", freshness())
        assertEquals(classpath, rebuild(true))
        assertNotEquals(original, report("plan")["evidence"]["localInputIdentity"])
        val generated = Files.readString(source)
        assertTrue(generated.contains("val reference: String"))
        val manifest = project.resolve("build/keel/generated-source-managed-roots.json")
        val before = Files.readString(manifest)
        assertEquals("addons/order-card/card.kt.peb", report("generated-source-managed-roots")["files"][path]["templateId"].asText())
        unchanged()

        runner(false, "keelAgentSnapshot").build()
        assertEquals("stale", freshness())
        assertFalse(report("agent/capabilities").toString().contains("order-card"))
        val edited = generated + "// local edit"
        Files.writeString(source, edited)
        val failure = runner(false, ":adapter:compileKotlin").buildAndFail()
        assertTrue(failure.output.contains("OrderCard.kt"))
        assertEquals(edited, Files.readString(source))
        assertEquals(before, Files.readString(manifest))
        unchanged()
        Files.writeString(source, generated)

        fun git(vararg args: String) {
            val process = ProcessBuilder("git", *args).directory(project.toFile()).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            assertEquals(0, process.waitFor(), output)
        }
        git("init")
        git("add", "-f", path)
        val tracked = runner(false, "keelGenerate").buildAndFail()
        assertTrue(tracked.output.contains("tracked") && tracked.output.contains("OrderCard.kt"))
        assertEquals(generated, Files.readString(source))
        assertEquals(before, Files.readString(manifest))
        git("rm", "--cached", path)
        assertEquals(classpath, rebuild(false))
        assertFalse(report("generated-source-managed-roots")["files"].has(path))
        // A full generation between two identical disabled compile requests must
        // not leave a newly added view invisible to incremental cleanup.
        runner(true, "keelGenerate").build()
        assertTrue(Files.isRegularFile(source))
        val disabled = runner(false, ":adapter:compileKotlin").build()
        assertEquals(TaskOutcome.SUCCESS, disabled.task(":keelGenerateSources")?.outcome)
        assertFalse(Files.exists(source))
        assertFalse(Files.exists(compiled))
        // An unrecorded old output can appear without changing any Gradle input.
        Files.createDirectories(source.parent)
        Files.writeString(source, generated)
        val orphan = runner(false, ":adapter:compileKotlin").buildAndFail()
        assertTrue(orphan.output.contains("unknown owner") && orphan.output.contains("OrderCard.kt"))
        assertEquals(generated, Files.readString(source))
        assertFalse(Files.exists(compiled))
        Files.delete(project.resolve("addon/build/libs/addon.jar"))
        unchanged()
    }
}
