package com.only4.keel.cli

import com.fasterxml.jackson.databind.ObjectMapper
import com.only4.keel.plugin.pipeline.config.KeelConfigLoader
import com.only4.keel.regeneration.Digests
import com.only4.keel.regeneration.GenerationInputs
import com.only4.keel.regeneration.KeelLockCodec
import com.only4.keel.regeneration.LockOutput
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class CliExitCodeTest {
    @Test
    fun indentedConflictBlocksVerificationAndMakesObservationIncomplete(@TempDir project: Path) {
        CliTestSupport.copyParityFixture(project)
        val path = "domain/src/main/kotlin/Item.kt"
        val file = project.resolve(path)
        Files.createDirectories(file.parent)
        val clean = "class Item\n"
        Files.writeString(file, clean)
        val loaded = KeelConfigLoader.load(project)
        KeelLockCodec.write(
            project.resolve(loaded.config.regeneration.lockFile),
            GenerationInputs(loaded, emptyList()).identity("test").copy(
                outputs = listOf(LockOutput(path, Digests.sha256(clean))),
            ),
        )
        val graph = project.resolve("graph.json")
        fun complete(): Boolean {
            val args = listOf("--project", project.toString(), "--out", graph.toString())
            assertEquals(0, observeCommand(args, System.out))
            return ObjectMapper().readTree(graph.toFile()).required("complete").booleanValue()
        }

        assertTrue(complete())
        Files.writeString(file, "/*\n    ========== report\n*/\n$clean")
        assertTrue(complete())
        assertTrue(verifyProject(project, emptyList(), "test", false, System.err).conflicts.isEmpty())
        Files.writeString(file, "    ||||||| keel:base\n$clean")
        assertEquals(3, verifyProject(project, emptyList(), "test", false, System.err).exitCode)
        assertFalse(complete())
        Files.writeString(file, "    <<<<<<< ours\nclass Item\n    =======\nclass Other\n    >>>>>>> theirs\n")
        val report = verifyProject(project, emptyList(), "test", false, System.err)
        assertEquals(3, report.exitCode)
        assertEquals(listOf(path), report.conflicts)
        assertFalse(complete())
    }

    @Test
    fun successWritesSummaryOnly(@TempDir tempDir: Path) {
        val cli = CliTestSupport.run(
            "render",
            "--project", CliTestSupport.parityFixture.toString(),
            "--out", tempDir.resolve("out").toString(),
        )

        assertEquals(0, cli.exit)
        assertEquals("", cli.stderr)
        val lines = cli.stdout.trim().lines()
        assertEquals(1, lines.size)
        assertTrue(lines.single().startsWith("rendered 4 artifacts into "))
    }

    @Test
    fun internalErrorExitsOne(@TempDir projectDir: Path) {
        CliTestSupport.copyParityFixture(projectDir)
        CliTestSupport.enableTemplateOverride(projectDir)
        val template = projectDir.resolve("codegen/templates/design/command.kt.peb")
        Files.writeString(template, "{% if %}")

        val cli = CliTestSupport.run(
            "render",
            "--project", projectDir.toString(),
            "--out", projectDir.resolve("out").toString(),
        )

        assertEquals(1, cli.exit)
        assertEquals("", cli.stdout)
        assertTrue(cli.stderr.contains("keel: internal error"))
        assertFalse(cli.stderr.contains("rendered "))
    }

    @Test
    fun missingProjectArgumentExitsWithTwo(@TempDir tempDir: Path) {
        val cli = CliTestSupport.run("render", "--out", tempDir.resolve("out").toString())

        assertEquals(2, cli.exit)
        assertEquals("", cli.stdout)
        assertTrue(cli.stderr.contains("--project"))
    }

    @Test
    fun missingAnalysisValueCannotConsumeTheNextFlag(@TempDir project: Path) {
        val failure = assertThrows<KeelUsageException> {
            observeCommand(listOf("--project", project.toString(), "--out", "--verbose"), System.out)
        }
        assertTrue(failure.message!!.contains("--out"))
    }

    @Test
    fun evidenceCannotSilentlyWriteToTheDefaultPathForAnUnsupportedDestination(@TempDir project: Path) {
        val failure = assertThrows<KeelUsageException> {
            evidenceCommand(listOf("--project", project.toString(), "--layer", "l0", "--out", "custom.json"), System.out)
        }
        assertTrue(failure.message!!.contains("--out"))
        assertFalse(Files.exists(project.resolve("build/keel/evidence/l0.json")))
    }

    @Test
    fun classesDirectoryRequiresThePackagedDistributionForVersion() {
        val cli = CliTestSupport.run("--version")

        assertEquals(EXIT_PRECONDITION, cli.exit)
        assertEquals("", cli.stdout)
        assertTrue(cli.stderr.contains("发行版"))
        assertTrue(cli.stderr.contains("期望版本"))
    }
}
