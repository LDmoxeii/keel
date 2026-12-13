package com.only4.keel.cli

import com.only4.keel.plugin.pipeline.api.ArtifactOwnership
import com.only4.keel.plugin.pipeline.api.ConflictPolicy
import com.only4.keel.plugin.pipeline.api.RenderedArtifact
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class ContractVerificationTest {
    @TempDir lateinit var project: Path

    @Test
    fun compiledMessagesKeepStrictIrAndExpressionChecks() {
        fun write(path: String, text: String) {
            val file = project.resolve(path)
            Files.createDirectories(file.parent)
            Files.writeString(file, text.trimIndent())
        }
        for (path in listOf("gradlew", "gradlew.bat", "gradle/wrapper/gradle-wrapper.jar", "gradle/wrapper/gradle-wrapper.properties")) {
            val file = project.resolve(path)
            Files.createDirectories(file.parent)
            checkNotNull(javaClass.getResourceAsStream("/archetypes/minimal/$path")).use { Files.copy(it, file) }
        }
        write("settings.gradle.kts", """
            pluginManagement { repositories { gradlePluginPortal(); mavenCentral() } }
            dependencyResolutionManagement { repositories { mavenCentral() } }
            rootProject.name = "contract-verify"
        """)
        write("build.gradle.kts", """plugins { kotlin("jvm") version "2.2.20" }""")
        write("src/main/kotlin/meta/Marker.kt", """
            package meta
            annotation class Check
            interface Message<R>
        """)
        val expected = listOf("Valid", "Drift").associate { name ->
            val path = "src/main/kotlin/demo/$name.kt"
            val source = """
                package demo
                import meta.Message
                object $name {
                    const val OPERATION_NAME = "order.find"
                    data class Request(val id: Long, val size: Int = 10) : Message<Response>
                    data class Response(val item: Item) {
                        data class Item(val label: String? = null)
                    }
                }
            """.trimIndent()
            val annotated = source.replace("import meta.Message", "import meta.Check\nimport meta.Message")
                .replace("data class", "@Check data class").replace("val label:", "@field:Check val label:")
            write(path, if (name == "Valid") annotated else annotated
                .replace("order.find", "order.delete").replace("= 10", "= 20")
                .replace("val label: String? = null", "val label: String, val extra: Int"))
            path to RenderedArtifact(path, source, ConflictPolicy.SKIP, ownership = ArtifactOwnership.ANNOTATED)
        }
        val drift = compareVerificationIr(project, expected, false, System.err, endpoints = expected.keys)
        assertTrue(drift.all { it.path.endsWith("/Drift.kt") }, drift.toString())
        assertTrue(drift.any { "delete" in it.actual }, drift.toString())
        assertTrue(drift.any { it.kind == "extra-element" && it.actual.endsWith(".extra") }, drift.toString())
        assertTrue(drift.any { it.kind == "type-mismatch" && it.expected == "kotlin.String?" }, drift.toString())
    }
}
