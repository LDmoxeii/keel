package com.only4.keel.plugin.pipeline.core

import com.only4.keel.plugin.pipeline.api.ArtifactOutputKind
import com.only4.keel.plugin.pipeline.api.ConflictPolicy
import com.only4.keel.plugin.pipeline.api.RenderedArtifact
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.nio.file.Files

class FilesystemArtifactExporterTest {

    @Test
    fun `write fault restores creates deletes replacements and manifest and allows equivalent retry`() {
        val root = Files.createTempDirectory("keel-retry")
        val previous = mapOf("alpha.kt" to "old", "stale.kt" to "retired", "manifest" to "prior")
        previous.forEach { (path, text) -> Files.writeString(root.resolve(path), text) }
        fun publish(finish: () -> Unit) = OutputBatch(root).apply {
            remove("stale.kt")
            write("alpha.kt", "new")
            write("beta.kt", "created")
            write("manifest", "current")
        }.commit(finish)
        val failure = assertThrows<OutputWriteException> {
            publish {
                assertEquals("new", Files.readString(root.resolve("alpha.kt")))
                assertEquals("current", Files.readString(root.resolve("manifest")))
                Files.writeString(root, "cannot write a directory")
            }
        }
        assertTrue(failure.message!!.contains("rolled back 4") && failure.message!!.contains("retry"))
        fun tree() = Files.list(root).use { paths ->
            paths.toList().associate { it.fileName.toString() to Files.readString(it) }
        }
        assertEquals(previous, tree())
        publish {}
        assertEquals(mapOf("alpha.kt" to "new", "beta.kt" to "created", "manifest" to "current"), tree())
    }

    @Test
    fun `rollback preserves concurrent handwritten edits and identifies the saved original`() {
        val root = Files.createTempDirectory("keel-edits")
        val source = root.resolve("Shared.kt")
        Files.writeString(source, "previous")
        val error = assertThrows<OutputWriteException> {
            OutputBatch(root).apply { write("Shared.kt", "merged") }.commit {
                Files.writeString(source, "handwritten")
                Files.writeString(root, "cannot write a directory")
            }
        }
        assertEquals("handwritten", Files.readString(source))
        val backup = Files.list(root).use { files -> files.filter { it != source }.toList().single() }
        assertEquals("previous", Files.readString(backup))
        assertTrue(error.message!!.contains("Shared.kt") && error.message!!.contains(backup.fileName.toString()))
    }

    @Test
    fun `validate blocked parent directory target planned collisions and fail policy before writing`() {
        val root = Files.createTempDirectory("keel-boundary")
        Files.writeString(root.resolve("first"), "previous")
        Files.writeString(root.resolve("file"), "keep")
        Files.createDirectory(root.resolve("directory"))
        fun output(path: String) = RenderedArtifact(path, "new", ConflictPolicy.OVERWRITE)
        for (rest in listOf(
            listOf(output("file/blocked")),
            listOf(output("directory")),
            listOf(output("a"), output("a/b")),
            listOf(output("file").copy(conflictPolicy = ConflictPolicy.FAIL)),
            listOf(output("../escape")),
        )) {
            assertThrows<Exception> { FilesystemArtifactExporter(root).export(listOf(output("first")) + rest) }
            assertEquals("previous", Files.readString(root.resolve("first")))
            assertEquals("keep", Files.readString(root.resolve("file")))
            assertFalse(Files.exists(root.resolve("a")))
        }
    }

    @Test
    fun `generated source keeps existing file when conflict policy is skip`() {
        val root = Files.createTempDirectory("cap4k-export-generated-source")
        val target = root.resolve("demo-domain/build/generated/keel/main/kotlin/com/acme/demo/Category.kt")
        Files.createDirectories(target.parent)
        Files.writeString(target, "old")

        val written = FilesystemArtifactExporter(root).export(
            listOf(
                RenderedArtifact(
                    outputPath = "demo-domain/build/generated/keel/main/kotlin/com/acme/demo/Category.kt",
                    content = "new",
                    conflictPolicy = ConflictPolicy.SKIP,
                    outputKind = ArtifactOutputKind.GENERATED_SOURCE,
                    resolvedOutputRoot = "demo-domain/build/generated/keel/main/kotlin",
                )
            )
        )

        assertEquals(emptyList<String>(), written)
        assertEquals("old", Files.readString(target))
    }

    @Test
    fun `checked in source keeps existing file when conflict policy is skip`() {
        val root = Files.createTempDirectory("cap4k-export-checked-in")
        val target = root.resolve("demo-domain/src/main/kotlin/com/acme/demo/CategoryBehavior.kt")
        Files.createDirectories(target.parent)
        Files.writeString(target, "user")

        val written = FilesystemArtifactExporter(root).export(
            listOf(
                RenderedArtifact(
                    outputPath = "demo-domain/src/main/kotlin/com/acme/demo/CategoryBehavior.kt",
                    content = "generated",
                    conflictPolicy = ConflictPolicy.SKIP,
                    outputKind = ArtifactOutputKind.CHECKED_IN_SOURCE,
                    resolvedOutputRoot = "demo-domain/src/main/kotlin",
                )
            )
        )

        assertEquals(emptyList<String>(), written)
        assertEquals("user", Files.readString(target))
    }

    @Test
    fun `filtering exporter delegates only included artifacts and returns written paths`() {
        val root = Files.createTempDirectory("cap4k-filtering-export")
        val exporter = FilteringArtifactExporter(
            delegate = FilesystemArtifactExporter(root),
            include = { it.outputKind == ArtifactOutputKind.GENERATED_SOURCE },
        )

        val written = exporter.export(
            listOf(
                RenderedArtifact(
                    outputPath = "demo-domain/build/generated/keel/main/kotlin/com/acme/demo/Category.kt",
                    content = "class Category",
                    conflictPolicy = ConflictPolicy.OVERWRITE,
                    outputKind = ArtifactOutputKind.GENERATED_SOURCE,
                    resolvedOutputRoot = "demo-domain/build/generated/keel/main/kotlin",
                ),
                RenderedArtifact(
                    outputPath = "demo-domain/src/main/kotlin/com/acme/demo/CategoryBehavior.kt",
                    content = "package com.acme.demo",
                    conflictPolicy = ConflictPolicy.SKIP,
                    outputKind = ArtifactOutputKind.CHECKED_IN_SOURCE,
                    resolvedOutputRoot = "demo-domain/src/main/kotlin",
                ),
            )
        )

        assertEquals(1, written.size)
        assertEquals("class Category", Files.readString(root.resolve("demo-domain/build/generated/keel/main/kotlin/com/acme/demo/Category.kt")))
        assertFalse(Files.exists(root.resolve("demo-domain/src/main/kotlin/com/acme/demo/CategoryBehavior.kt")))
    }
}
