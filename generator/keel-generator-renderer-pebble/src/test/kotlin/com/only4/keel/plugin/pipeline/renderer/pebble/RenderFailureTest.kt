package com.only4.keel.plugin.pipeline.renderer.pebble

import com.only4.keel.plugin.pipeline.api.ArtifactPlanItem
import com.only4.keel.plugin.pipeline.api.ConflictPolicy
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.api.assertThrows
import java.nio.file.Files
import java.nio.file.Path

class RenderFailureTest(@param:TempDir private val overrides: Path) {
    private val renderer = PebbleArtifactRenderer(PresetTemplateResolver("ddd-default", listOf(overrides.toString())))

    private fun render(template: String, body: String): String {
        val file = overrides.resolve(template)
        Files.createDirectories(file.parent)
        Files.writeString(file, body)
        val item = ArtifactPlanItem(
            "command", "application", template, "app/Demo.kt",
            mapOf("secret" to "SECRET /private/path", "blank" to "  ", "imports" to emptyList<String>()),
            ConflictPolicy.SKIP,
        )
        return renderer.render(listOf(item), ProjectConfig()).single().content
    }

    @Test
    fun reportsEachPassWithoutPrintingTemplateOrValues() {
        for (template in listOf("design/command.kt.peb", "addons/widget/class.peb")) {
            for ((phase, reason, source) in listOf(
                Triple("parse", "syntax", "{% if %}"),
                Triple("collect", "use()", "{{ use(secret) }}"),
                Triple("collect", "required()", "{{ required(missing, secret) }}"),
                Triple("collect", "blank", "{{ required(blank, secret) }}"),
                // Only the final context includes the collected imports.
                Triple("evaluate", "required()", """
                    {{ use("java.time.Instant") }}
                    {% if imports is not empty %}{{ required(missing, secret) }}{% endif %}
                """.trimIndent()),
            )) {
                val failure = assertThrows<Exception> { render(template, "PRIVATE_BODY\n$source") }
                val text = failure.stackTraceToString()
                for (part in listOf("render", phase, reason, "command", "application", template, "app/Demo.kt")) {
                    assertTrue(failure.message.orEmpty().contains(part), text)
                }
                for (part in listOf("PRIVATE_BODY", "SECRET", "/private/path", overrides.toString(), "{% if")) {
                    assertFalse(text.contains(part), text)
                }
            }
        }
    }

    @Test
    fun requiredDeclarationNameCannotDisappearButOptionalBranchesAndImportsStillWork() {
        val id = "design/command.kt.peb"
        val error = assertThrows<Exception> { render(id, "class {{ noSuchClassName }}") }
        assertTrue(error.message.orEmpty().contains("required"))
        val text = render(id, """
            {% if optional %}{{ optional }}{% endif %}
            {% for name in imports %}import {{ name }}{% endfor %}
            {{ use("java.time.Instant") }}
            class {{ optional | default("Demo") }}
            class {{ optional }}Suffix
            val sample =
                object : Runnable { override fun run() {} }
        """.trimIndent())
        assertTrue(text.contains("class Demo"), text)
        assertTrue(text.contains("class Suffix"), text)
        assertEquals(1, text.lines().count { it == "import java.time.Instant" })
    }
}
