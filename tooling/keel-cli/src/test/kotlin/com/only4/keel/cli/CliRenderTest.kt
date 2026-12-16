package com.only4.keel.cli

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.readText
import kotlin.io.path.exists
import kotlin.io.path.writeText

class CliRenderTest {

    @Test
    fun contractPlacementDoesNotCertifyPublication(@TempDir project: Path) {
        val config = project.resolve("keel.yaml")
        val model = Files.createDirectories(project.resolve("model")).resolve("booking.model.yaml")
        model.writeText("""
            project:
              name: booking
            contexts:
              booking:
                description: Booking
            endpoints:
              CreateBooking:
                transport: http
                context: booking
                method: POST
                path: /bookings
                operationId: booking.create
                description: Create booking
                input:
                  name: { type: string, required: true }
                output:
                  id: { type: string, required: true }
        """.trimIndent())
        fun render(root: String?): CliRun {
            val layout = if (root == null) "single-module" else "multi-module"
            val modules = if (root == null) "" else "modules:\n  adapter: web\n  application: app\n$root"
            config.writeText("project:\n  basePackage: com.acme\n  layout: $layout\nmodel:\n  dir: model\n$modules")
            return CliTestSupport.run("render", "--project", project.toString())
        }
        val missing = render("")
        assertEquals(2, missing.exit, missing.stderr)
        assertTrue("modules.contract" in missing.stderr && "CreateBookingEndpoint" in missing.stderr, missing.stderr)
        for (invalid in listOf("/outside", "../outside", "D:/outside")) {
            val result = render("  contract: $invalid")
            assertEquals(2, result.exit, result.stderr)
            assertTrue("modules.contract" in result.stderr && "Endpoint" in result.stderr, result.stderr)
        }
        for ((root, path) in listOf(null to "", "  contract: app" to "app/", "  contract: libs/api" to "libs/api/")) {
            val result = render(root)
            assertEquals(0, result.exit, result.stderr)
            assertTrue("Independent consumption not verified" in result.stderr, result.stderr)
            val endpoint = "${path}src/main/kotlin/com/acme/contract/endpoints/booking/CreateBookingEndpoint.kt"
            assertTrue(project.resolve(endpoint).exists(), result.stderr)
            assertTrue(endpoint in result.stderr, result.stderr)
            if (path == "app/") {
                assertTrue("shares 'app' with application" in result.stderr, result.stderr)
                assertTrue("Separate modules.contract" in result.stderr)
            }
        }
    }

    @Test
    fun preflightIncludesSchemaAndRetryMatchesCleanGeneration(@TempDir tempDir: Path) {
        val project = CliTestSupport.copyParityFixture(tempDir.resolve("project"))
        val out = tempDir.resolve("out")
        val schema = out.resolve("build/keel/views/schema.sql")
        fun render(dir: Path) = CliTestSupport.run("render", "--project", project.toString(), "--out", dir.toString())
        Files.createDirectories(schema.parent.parent)
        schema.parent.writeText("keep")
        assertEquals(3, render(out).exit)
        assertEquals("keep", schema.parent.readText())
        assertEquals(1, CliTestSupport.fileCount(out))
        Files.delete(schema.parent)
        Files.createDirectories(schema)
        val failure = render(out)
        assertEquals(3, failure.exit)
        assertTrue(failure.stderr.contains("schema.sql"), failure.stderr)
        assertEquals(0, CliTestSupport.fileCount(out))
        Files.delete(schema)
        CliTestSupport.enableTemplateOverride(project)
        assertEquals(0, render(out).exit)
        val clean = tempDir.resolve("clean")
        assertEquals(0, render(clean).exit)
        assertEquals(CliTestSupport.parityHash(clean), CliTestSupport.parityHash(out))
        assertFalse(out.resolve("keel.lock").exists())
    }

    @Test
    fun verboseRenderDoesNotLeakTemplateAndRejectsMissingClassName(@TempDir tempDir: Path) {
        val project = CliTestSupport.copyParityFixture(tempDir.resolve("project"))
        CliTestSupport.enableTemplateOverride(project)
        val out = tempDir.resolve("out")
        for (body in listOf("{% if %}", "class {{ noSuchClassName }}")) {
            project.resolve("codegen/templates/design/command.kt.peb").writeText("// PRIVATE_MARKER\n$body")
            val result = CliTestSupport.run("render", "--project", project.toString(), "--out", out.toString(), "--verbose")
            assertEquals(1, result.exit, result.stderr)
            for (part in listOf("render", "command", "design/command.kt.peb", "application", "SubmitOrderCmd.kt")) {
                assertTrue(result.stderr.contains(part), result.stderr)
            }
            assertFalse(result.stderr.contains("PRIVATE_MARKER") || result.stderr.contains(tempDir.toString()))
            assertFalse(out.exists())
        }
    }

    @Test
    fun rendersFixtureToExpectedTree(@TempDir tempDir: Path) {
        val out = tempDir.resolve("out")
        val cli = CliTestSupport.run(
            "render",
            "--project", CliTestSupport.parityFixture.toString(),
            "--out", out.toString(),
        )

        assertEquals(0, cli.exit, cli.stderr)
        assertEquals("", cli.stderr)

        val expected = CliTestSupport.parityFixture.resolve("expected-tree.sha256").readText().trim()

        // 哈希取自 CLI 自己写出的目录，避免“渲染器算对、CLI 写错”时测试仍然通过。
        assertEquals(4, CliTestSupport.fileCount(out))
        assertEquals(expected, CliTestSupport.parityHash(out))
    }

    @Test
    fun rendersModelViewOnlyUnderSelectedRootAndRefreshesIt(@TempDir tempDir: Path) {
        val project = CliTestSupport.copyParityFixture(tempDir.resolve("project"))
        val model = project.resolve("model/customer.model.yaml")
        model.writeText(
            """
            aggregates:
              Customer:
                context: order.submit
                table: customer
                fields:
                  id: { type: uuid }
                  name: { type: string, max: 50, required: true }
                indexes:
                  - { columns: [name] }
            """.trimIndent()
        )
        val view = "build/keel/views/schema.sql"
        val out = tempDir.resolve("out")
        fun render(vararg args: String) {
            val cli = CliTestSupport.run("render", "--project", project.toString(), *args)
            assertEquals(0, cli.exit, cli.stderr)
        }
        render("--out", out.toString())
        assertFalse(project.resolve(view).exists())
        val sql = out.resolve(view).readText()
        assertTrue(sql.contains("CREATE INDEX idx_customer_name ON customer (name);"))
        render()
        assertEquals(sql, project.resolve(view).readText())
        model.writeText(model.readText().replace("table: customer", "table: buyer"))
        render()
        val updated = project.resolve(view).readText()
        assertTrue(updated.contains("CREATE TABLE IF NOT EXISTS buyer ("))
        assertFalse(updated.contains("CREATE TABLE IF NOT EXISTS customer ("))
        assertEquals(sql, out.resolve(view).readText())
    }
}
