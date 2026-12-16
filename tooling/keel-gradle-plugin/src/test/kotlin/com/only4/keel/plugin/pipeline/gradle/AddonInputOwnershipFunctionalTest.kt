package com.only4.keel.plugin.pipeline.gradle

import com.only4.keel.cli.runCli
import com.only4.keel.plugin.pipeline.api.*
import com.only4.keel.plugin.pipeline.config.KeelConfigLoader
import com.only4.keel.plugin.pipeline.core.KeelRenderer
import com.only4.keel.plugin.pipeline.json.PipelineJson
import com.only4.keel.regeneration.GenerationInputs
import com.only4.keel.regeneration.KeelAcceptEngine
import com.only4.keel.regeneration.KeelPreconditionException
import com.only4.keel.regeneration.KeelUpdateEngine
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream

class AddonInputOwnershipFunctionalTest(@param:TempDir private val project: Path) {
    private val input = project.resolve("local.txt")
    private val output = project.resolve("demo-domain/build/generated/keel/main/kotlin/alpha.kt")
    private val jar = project.resolve("addons.jar")
    private val mapper = PipelineJson.newMapper()
    private fun report(name: String) = mapper.readTree(project.resolve("build/keel/$name.json").toFile())
    private fun freshness() = report("agent/ownership")["evidence"][0]["freshness"].asText()
    private fun runner(vararg tasks: String) =
        FunctionalFixtureSupport.runner(project, *tasks, "--offline", "--max-workers=2")

    private fun setup() {
        FunctionalFixtureSupport.copyFixture(project, "model-sample")
        Files.createDirectories(project.resolve("demo-domain"))
        Files.writeString(project.resolve("settings.gradle.kts"), "include(\"demo-domain\")\n", java.nio.file.StandardOpenOption.APPEND)
        Files.writeString(project.resolve("build.gradle.kts"), """
            dependencies { add("keelPipeline", files("addons.jar")) }
        """.trimIndent(), java.nio.file.StandardOpenOption.APPEND)
        Files.writeString(input, "One")
        Files.writeString(project.resolve("keel.yaml"), """
              overrideDirs: [templates]
            pipelineExtensions:
              first:
                contributions:
                  alpha: {options: {file: local.txt}}
        """.trimIndent(), java.nio.file.StandardOpenOption.APPEND)
        for (id in listOf("alpha", "beta", "gamma")) {
            val dir = Files.createDirectories(project.resolve("templates/addons/$id"))
            Files.writeString(dir.resolve("class.peb"), "class {{ name }}")
        }
        install(false)
    }

    private fun install(reverse: Boolean) {
        val services = if (reverse) listOf(Beta::class.java, Reversed::class.java)
            else listOf(Alpha::class.java, Beta::class.java)
        JarOutputStream(Files.newOutputStream(jar)).use { stream ->
            fun entry(path: String, bytes: ByteArray) {
                stream.putNextEntry(JarEntry(path))
                stream.write(bytes)
                stream.closeEntry()
            }
            for (type in services + LocalAddon::class.java) {
                val path = type.name.replace('.', '/') + ".class"
                entry(path, type.classLoader.getResourceAsStream(path)!!.use { it.readBytes() })
            }
            entry("META-INF/services/" + PipelineExtensionProvider::class.java.name,
                services.joinToString("\n") { it.name }.toByteArray())
        }
    }

    private fun cli(expected: Int): String {
        val errors = ByteArrayOutputStream()
        val exit = runCli(arrayOf("render", "--project", project.toString(), "--out", project.resolve("out").toString(),
            "--plugin", jar.toString()), System.out, PrintStream(errors))
        assertEquals(expected, exit, errors.toString())
        return errors.toString()
    }

    @Test
    fun declaredFileControlsIncrementalGenerationLockAndReadOnlyEvidence() {
        setup()
        fun generate() = runner("keelGenerateSources").build().task(":keelGenerateSources")!!.outcome
        fun fingerprint() = GenerationInputs(KeelConfigLoader.load(project), listOf(jar)).identity("1").fingerprint
        fun planIdentity() = report("plan")["evidence"]["localInputIdentity"].asText()
        runner("keelPlan", "keelGenerateSources", "keelAgentSnapshot").build()
        assertEquals("fresh", freshness())
        val first = fingerprint()
        val original = planIdentity()
        assertEquals("class One", Files.readString(output).trim())
        assertEquals(TaskOutcome.UP_TO_DATE, generate())
        Files.writeString(input, "NoPlan")
        runner("keelAgentSnapshot").build()
        assertEquals("stale", freshness())
        Files.writeString(input, "Two")
        assertEquals(TaskOutcome.SUCCESS, generate())
        assertEquals("class Two", Files.readString(output).trim())
        assertNotEquals(first, fingerprint())
        cli(0)
        assertEquals("class Two", Files.readString(project.resolve("out").resolve(project.relativize(output))).trim())
        runner("keelAgentSnapshot").build()
        assertEquals("stale", freshness())
        runner("keelPlan", "keelAgentSnapshot").build()
        assertNotEquals(original, planIdentity())
        assertEquals("fresh", freshness())
        Files.delete(input)
        for (message in listOf(
            runner("keelGenerateSources").buildAndFail().output,
            runner("keelPlan").buildAndFail().output,
            cli(2),
        )) {
            assertTrue(message.contains("first/alpha") && message.contains("local.txt"), message)
        }
        assertEquals("class Two", Files.readString(output).trim())
        runner("keelAgentSnapshot").buildAndFail()
        assertNotEquals("fresh", freshness())
        val diagnostics = report("agent/diagnostics").toString()
        assertTrue(diagnostics.contains("first/alpha") && diagnostics.contains("local.txt"), diagnostics)
        Files.writeString(input, "One")
        assertEquals(TaskOutcome.SUCCESS, generate())
        assertEquals(first, fingerprint())
        assertEquals("class One", Files.readString(output).trim())
        runner("keelAgentSnapshot").build()
        assertEquals("stale", freshness())
        runner("keelPlan", "keelAgentSnapshot").build()
        assertEquals(original, planIdentity())
        assertEquals("fresh", freshness())
    }

    private fun commitInputs() {
        fun git(vararg args: String) {
            val process = ProcessBuilder("git", "-c", "user.name=test", "-c", "user.email=test@example.com", *args)
                .directory(project.toFile()).redirectErrorStream(true).start()
            val text = process.inputStream.bufferedReader().readText()
            assertEquals(0, process.waitFor(), text)
        }
        git("init")
        git("config", "core.autocrlf", "false")
        git("add", ".")
        git("commit", "-m", "inputs")
        assertEquals(0, update())
        git("add", "keel.lock")
        git("commit", "-m", "baseline")
    }

    private fun update() = KeelUpdateEngine(project, listOf(jar), "1", false, false, System.out, System.err).run()

    @Test
    fun historicalReplayUsesCommittedAddonFileOutsideCodegen() {
        setup()
        commitInputs()
        Files.delete(project.resolve("build/keel/regeneration/pending/current"))
        Files.writeString(input, "Two")
        assertThrows(KeelPreconditionException::class.java) {
            KeelAcceptEngine(project, listOf(jar), "1", false, System.out, System.err).run()
        }
        assertEquals(0, update())
        assertEquals("class Two", Files.readString(output).trim())
    }

    @Test
    fun addonFailurePreservesGenerationAndRetryRefreshesEvidence() {
        setup()
        commitInputs()
        runner("keelGenerateSources", "keelPlan", "keelAgentSnapshot").build()
        val manifest = project.resolve("build/keel/generated-source-managed-roots.json")
        val pointer = project.resolve("build/keel/regeneration/pending/current")
        val lock = project.resolve("keel.lock")
        val before = listOf(output, manifest, pointer, lock).associateWith(Files::readString)
        fun unchanged() = before.forEach { (path, text) -> assertEquals(text, Files.readString(path), path.toString()) }
        Files.writeString(input, "NoPlan")
        runner("keelGenerateSources").buildAndFail()
        unchanged()
        Files.writeString(input, "Two")
        val template = project.resolve("templates/addons/alpha/class.peb")
        val valid = Files.readString(template)
        Files.writeString(template, "PRIVATE_BODY\n{% if %}")
        val errors = listOf(cli(1), runner("keelGenerateSources").buildAndFail().output, runner("keelPlan").buildAndFail().output)
        runner("keelAgentSnapshot").buildAndFail()
        assertEquals("unknown", freshness())
        for (error in errors + report("agent/diagnostics").toString()) {
            for (part in listOf("parse", "first/alpha", "addons/alpha/class.peb", "domain", "alpha.kt")) {
                assertTrue(error.contains(part), error)
            }
            assertFalse(error.contains("PRIVATE_BODY"), error)
        }
        unchanged()
        Files.writeString(template, valid)

        // Windows lets us fail the actual last rename, after the artifact writes.
        if (System.getProperty("os.name").startsWith("Windows")) {
            FileChannel.open(manifest, com.sun.nio.file.ExtendedOpenOption.NOSHARE_DELETE).use {
                val failed = runner("keelGenerateSources").buildAndFail().output
                assertTrue(failed.contains("rolled back") && failed.contains("managed-roots.json"), failed)
            }
            unchanged()
            FileChannel.open(lock, com.sun.nio.file.ExtendedOpenOption.NOSHARE_DELETE).use {
                val failed = assertThrows(KeelPreconditionException::class.java) { update() }
                assertTrue(failed.message!!.contains("rolled back") && failed.message!!.contains("lock unchanged"))
            }
            unchanged()
        }
        cli(0)
        runner("keelGenerateSources", "keelPlan", "keelAgentSnapshot").build()
        assertEquals("fresh", freshness())
        assertEquals("class Two", Files.readString(output).trim())
        assertEquals(Files.readString(project.resolve("out").resolve(project.relativize(output))), Files.readString(output))
        assertEquals(before[lock], Files.readString(lock))
        assertEquals(0, update())
        assertNotEquals(before[lock], Files.readString(lock))
    }

    @Test
    fun agentRejectsDuplicateTargetsInPreviouslySuccessfulPlanWithoutReplanning() {
        setup()
        runner("keelPlan").build()
        val plan = report("plan")
        val items = plan["items"].filter { it["generatorId"].asText() == "custom" }
        val alpha = items.single { it["templateId"].asText().contains("addons/alpha/") }
        val beta = items.single { it["templateId"].asText().contains("addons/beta/") }
        (beta as com.fasterxml.jackson.databind.node.ObjectNode).put(
            "outputPath", alpha["outputPath"].asText().replace("/alpha.kt", "/./alpha.kt"),
        )
        mapper.writeValue(project.resolve("build/keel/plan.json").toFile(), plan)
        runner("keelAgentSnapshot").buildAndFail()
        assertEquals("invalid", report("agent/ownership")["status"].asText())
        assertEquals("unknown", freshness())
        val text = report("agent/diagnostics").toString()
        assertTrue(text.contains("addons/alpha/") && text.contains("addons/beta/"), text)
    }

    @Test
    fun serviceAndContributionOrderDoNotChooseWinners() {
        setup()
        fun plan() = KeelRenderer(project).plan(KeelConfigLoader.load(project).config, listOf(jar))
        val normal = plan()
        install(true)
        val reversed = plan()
        assertEquals(normal.planItems, reversed.planItems)
        assertEquals(normal.diagnostics, reversed.diagnostics)
        assertEquals(normal.renderedArtifacts, reversed.renderedArtifacts)
        runner("keelGenerateSources").build()
        Files.writeString(input, "Conflict")
        val failure = cli(3)
        assertFalse(Files.exists(project.resolve("out")))
        install(false)
        assertEquals(failure, cli(3))
        val messages = listOf("keelGenerateSources", "keelGenerate", "keelPlan").map {
            runner(it).buildAndFail().output
        }
        runner("keelAgentSnapshot").buildAndFail()
        assertEquals("invalid", report("agent/ownership")["status"].asText())
        assertEquals("unknown", freshness())
        for (text in messages + listOf(failure, report("agent/diagnostics").toString())) {
            for (part in listOf("first/alpha", "second/beta", "demo-domain/build/generated/keel/main/kotlin/alpha.kt")) {
                assertTrue(text.contains(part), text)
            }
        }
        assertEquals("class One", Files.readString(output).trim())
    }

    class Alpha : PipelineExtensionProvider {
        override val descriptor = PipelineExtensionDescriptor("first", 1)
        override val contributions = listOf(LocalAddon("alpha"), LocalAddon("gamma"))
    }

    class Reversed : PipelineExtensionProvider {
        override val descriptor = PipelineExtensionDescriptor("first", 1)
        override val contributions = listOf(LocalAddon("gamma"), LocalAddon("alpha"))
    }

    class Beta : PipelineExtensionProvider {
        override val descriptor = PipelineExtensionDescriptor("second", 1)
        override val contributions = listOf(LocalAddon("beta"))
    }

    class LocalAddon(override val id: String) : LocalInputArtifactAddonProvider {
        override fun localInputPaths(options: Map<String, String>) =
            if (id == "alpha") listOf(options.getValue("file")) else listOf("local.txt")
        override fun plan(context: ArtifactAddonContext): List<ArtifactPlanItem> {
            val value = context.localInputs.getValue("local.txt").decodeToString()
            check(value != "NoPlan") { "read-only inspection called plan" }
            val file = if (id == "beta" && value == "Conflict") "other/../alpha" else id
            return listOf(ArtifactPlanItem(
                generatorId = "custom", moduleRole = "domain", templateId = "addons/$id/class.peb",
                outputPath = "demo-domain/build/generated/keel/main/kotlin/$file.kt",
                context = mapOf("name" to if (id == "alpha") value else id),
                conflictPolicy = ConflictPolicy.OVERWRITE, outputKind = ArtifactOutputKind.GENERATED_SOURCE,
            ))
        }
    }
}
