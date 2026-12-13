package com.only4.keel.cli

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.readText
import kotlin.io.path.writeText

class WebJpaScaffoldTest {
    @Test
    fun `model alone drives aggregate authoring and managed files`(@TempDir project: Path) {
        assertEquals(0, scaffold(listOf("--project", project.toString(), "--artifact", "demo"), System.out))
        assertFalse(project.resolve("keel.yaml").readText().contains("aggregate"))
        assertTrue("build/" in project.resolve(".gitignore").readText().lines())
        fun render(name: String): Set<String> {
            val out = project.resolve(name)
            val result = CliTestSupport.run("render", "--project", project.toString(), "--out", out.toString())
            assertEquals(0, result.exit, result.stderr)
            if (!Files.exists(out)) return emptySet()
            return Files.walk(out).use { paths ->
                paths.filter { it.toString().endsWith(".kt") }.map { it.fileName.toString() }.toList().toSet()
            }
        }
        assertTrue(render("empty").isEmpty())
        project.resolve("model/invoice.model.yaml").writeText(
            """
            contexts:
              sales:
                description: Sales
            aggregates:
              Invoice:
                context: sales
                table: invoice
                fields:
                  id: { type: uuid, managed: identifier.uuid7 }
                  code: { type: string, max: 64, required: true }
            """.trimIndent()
        )
        val expected = setOf(
            "Invoice.kt", "InvoiceId.kt", "InvoiceFactory.kt", "InvoiceBehavior.kt",
            "SInvoice.kt", "InvoiceRepository.kt", "ManagedFieldCatalogContribution.kt",
        )
        assertEquals(expected, render("implicit"))
        project.resolve("keel.yaml").toFile().appendText("\ngenerators:\n  aggregate: {}\n")
        assertEquals(expected, render("explicit"))
    }

    @Test
    fun `web jpa dependencies belong to their consumer modules`(@TempDir project: Path) {
        assertEquals(0, scaffold(listOf("--project", project.toString(), "--artifact", "demo"), System.out))
        fun script(module: String) = project.resolve(module).resolve("build.gradle.kts").readText()
        assertTrue(script("").contains("alias(libs.plugins.keel.pipeline)"))
        val domain = script("domain")
        assertTrue(domain.contains("api(platform(libs.spring.boot.dependencies))"))
        for (dependency in listOf("keel.jpa", "spring.data.jpa", "jakarta.persistence")) {
            assertTrue(domain.contains("api(libs.$dependency)"))
        }
        assertTrue(script("adapter").contains("implementation(libs.keel.http)"))
        assertFalse(script("adapter").contains("starter"))
        assertTrue(script("start").contains("implementation(libs.keel.http.starter)"))
    }
}
