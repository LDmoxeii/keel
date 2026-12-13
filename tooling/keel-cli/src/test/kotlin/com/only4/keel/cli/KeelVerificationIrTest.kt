package com.only4.keel.cli

import com.only4.keel.analyzer.verification.VerificationDrift

import com.only4.keel.plugin.pipeline.api.ArtifactOwnership
import com.only4.keel.plugin.pipeline.api.ConflictPolicy
import com.only4.keel.plugin.pipeline.api.RenderedArtifact
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path

class KeelVerificationIrTest {
    @TempDir
    lateinit var project: Path

    @Test
    fun onlyBusinessSettersCanSwitchBetweenPrivateAndInternal() {
        write("build.gradle.kts", """
            plugins { kotlin("jvm") version "2.2.20" }
            dependencies { implementation("jakarta.persistence:jakarta.persistence-api:3.1.0") }
        """)
        val path = "src/main/kotlin/model/Item.kt"
        val source = """
            package model
            import jakarta.persistence.*
            @Entity class Item {
                @Id @Column(name = "id") var id: Long = 0
                    internal set
                @Column(name = "title") var title: String = ""
                    internal set
                @Column(name = "code") var code: String = ""
                    private set
                @ManyToOne var parent: Item? = null
                    internal set
            }
        """.trimIndent()
        val expected = RenderedArtifact(path, source, ConflictPolicy.SKIP)
        write(path, source.replace("internal set", "private set").replace("code: String = \"\"\n        private set", "code: String = \"\""))
        val drift = compareVerificationIr(project, mapOf(path to expected), false, System.err, setOf(path))
        assertEquals(3, drift.size, drift.toString())
        for (name in listOf("id", "parent", "code")) {
            assertEquals(true, drift.any { it.expected.contains("Item.$name") }, drift.toString())
        }
    }

    @Test
    fun entityMappingUsesResolvedCompilerValues() {
        write("build.gradle.kts", """
            plugins { kotlin("jvm") version "2.2.20" }
            dependencies { implementation("jakarta.persistence:jakarta.persistence-api:3.1.0") }
        """)
        write("src/main/kotlin/model/Company.kt", """
            package model
            import jakarta.persistence.AttributeConverter
            open class Company { open val removed: String = "" }
            interface Audit
            annotation class Custom
            annotation class Column(val name: String)
            open class ToText : AttributeConverter<String, String> {
                override fun convertToDatabaseColumn(value: String) = value
                override fun convertToEntityAttribute(value: String) = value
            }
            class Other : ToText()
        """)
        val path = "src/main/kotlin/model/Record.kt"
        val source = """
            package model
            import jakarta.persistence.*
            import jakarta.persistence.Column as Real
            @Entity
            @Table(name = "records", uniqueConstraints = [UniqueConstraint(columnNames = ["code", "title"])])
            class Record {
                @Id @GeneratedValue(strategy = GenerationType.IDENTITY) var id: Long? = null
                @Real(name = "title", nullable = false, length = 1000) var title: String = ""
                @Convert(converter = ToText::class) @Real(name = "code") var code: String = ""
                @ManyToOne @JoinColumn(name = "parent_id", updatable = false) var parent: Record? = null
                @Embedded @AttributeOverride(name = "value", column = Real(name = "ref")) var ref: String = ""
                @Real(name = "removed") var removed: String = ""
                @Real(name = "amount") var amount: Long? = null
            }
        """.trimIndent()
        val expected = RenderedArtifact(path, source, ConflictPolicy.SKIP)
        fun compare(actual: String): List<VerificationDrift> {
            write(path, actual)
            return compareVerificationIr(project, mapOf(path to expected), false, System.err, setOf(path))
        }
        val enhanced = source.replace("class Record {", """@Custom
            @AttributeOverride(name = "technical", column = Real(name = "tenant_id"))
            class Record : Company(), Audit {
                @Real(name = "tenant_id") var tenantId: String = ""
                fun act() = title
            """).replace("])])", """]), UniqueConstraint(columnNames = ["tenant_id", "code"])])""")
        // An inherited property cannot stand in for a directly declared business field.
        val valid = enhanced.replace("var removed:", "override var removed:")
        assertEquals(emptyList<VerificationDrift>(), compare(valid))
        val drift = compare(enhanced
            .replace("records", "wrong_table").replace("\"code\", \"title\"", "\"code\"")
            .replace("IDENTITY", "AUTO").replace("nullable = false, length = 1000", "nullable = true, length = 255")
            .replace("ToText::class", "Other::class")
            .replace("parent_id", "wrong_id").replace("updatable = false", "updatable = true")
            .replace("Real(name = \"ref\")", "Real(name = \"wrong_ref\")")
            .replace("@Real(name = \"removed\") var removed: String = \"\"", "")
            .replace("amount: Long?", "amount: Int?"))
        assertEquals(8, drift.size, drift.toString())
        for (fragment in listOf("wrong_table", "AUTO", "255", "model.Other", "wrong_id", "wrong_ref", "missing", "kotlin.Int?"))
            assertEquals(true, drift.any { it.actual.contains(fragment) }, drift.toString())
        val weakened = compare(valid.replace("\"code\", \"title\"", "\"code\""))
        assertEquals(1, weakened.size)
        assertEquals(true, weakened.single().expected.contains("unique"))
        val extra = compare(valid.replace("@Real(name = \"tenant_id\")", "@Id @Real(name = \"tenant_id\")"))
        assertEquals("extra-element", extra.single().kind)
        val fake = compare(valid.replace("@Real(name = \"amount\")", "@Column(name = \"amount\")"))
        assertEquals(1, fake.size)
        assertEquals(true, fake.single().expected.contains("amount"))
    }

    private fun write(relative: String, content: String) {
        val file = project.resolve(relative)
        Files.createDirectories(file.parent)
        Files.writeString(file, content.trimIndent() + "\n")
    }

    @org.junit.jupiter.api.BeforeEach
    fun setup() {
        for (relative in listOf(
            "gradlew", "gradlew.bat", "gradle/wrapper/gradle-wrapper.jar", "gradle/wrapper/gradle-wrapper.properties",
        )) {
            val file = project.resolve(relative)
            Files.createDirectories(file.parent)
            checkNotNull(javaClass.getResourceAsStream("/archetypes/minimal/$relative")).use { Files.copy(it, file) }
        }
        write(
            "settings.gradle.kts",
            """
                pluginManagement { repositories { gradlePluginPortal(); mavenCentral() } }
                dependencyResolutionManagement { repositories { mavenCentral() } }
                rootProject.name = "verify-fixture"
            """,
        )
        write("build.gradle.kts", """plugins { kotlin("jvm") version "2.2.20" }""")
    }

    @Test
    fun `verify compares resolved nullable reference types and leaves handwritten members untouched`() {
        write("src/main/kotlin/same/One.kt", "package same\nclass Reference")
        write("src/main/kotlin/other/Two.kt", "package other\nclass Reference")
        val artifactPath = "src/main/kotlin/model/Example.kt"
        write(
            artifactPath,
            """
                package model
                import other.Reference
                class Example(private val dependency: String) {
                    val value: List<Reference?>? = null
                    fun customBusinessSignature(): Reference? = null
                }
            """,
        )
        val expected = RenderedArtifact(
            artifactPath,
            """
                package model
                import same.Reference
                class Example {
                    val value: List<Reference>? = null
                }
            """.trimIndent(),
            ConflictPolicy.SKIP,
            ownership = ArtifactOwnership.SHARED,
        )
        val diagnostics = ByteArrayOutputStream()
        val before = Files.readString(project.resolve(artifactPath))
        val drift = PrintStream(diagnostics).use { err ->
            compareVerificationIr(project, mapOf(artifactPath to expected), false, err)
        }
        assertEquals(
            listOf(
                VerificationDrift(
                    artifactPath, 4, "type-mismatch",
                    "kotlin.collections.List<same.Reference>?", "kotlin.collections.List<other.Reference?>?",
                ),
            ),
            drift,
            diagnostics.toString(),
        )
        val aligned = expected.copy(
            content = expected.content.replace("import same.Reference", "import other.Reference")
                .replace("List<Reference>", "List<Reference?>"),
        )
        PrintStream(diagnostics).use { err ->
            assertEquals(emptyList<VerificationDrift>(), compareVerificationIr(project, mapOf(artifactPath to aligned), false, err))
        }
        assertEquals(before, Files.readString(project.resolve(artifactPath)))
        assertEquals(false, Files.exists(project.resolve("build")))
        assertEquals(false, Files.exists(project.resolve(".gradle")))
    }
}
