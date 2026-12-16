package com.only4.keel.regeneration

import com.only4.keel.plugin.pipeline.api.ArtifactAddonId
import com.only4.keel.plugin.pipeline.config.KeelConfigLoader
import com.only4.keel.plugin.pipeline.core.KeelRenderer
import com.only4.keel.plugin.pipeline.core.OutputBatch
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class ModelAddonRegenerationTest {
    @TempDir
    lateinit var root: Path

    private val lock get() = root.resolve("keel.lock")
    private val output get() = root.resolve("application/src/main/kotlin/com/example/application/ValidAccount.kt")
    private val slice get() = root.resolve("model/account.model.yaml")

    private fun configure(installed: Boolean) {
        val config = """
            project: {basePackage: com.example, layout: multi-module}
            modules: {contract: contract, domain: domain, application: application, adapter: adapter, start: start}
        """.trimIndent()
        val binding = "pipelineExtensions: {keel: {contributions: {only-engine-validator: {}}}}"
        Files.writeString(root.resolve("keel.yaml"), if (installed) "$config\n$binding\n" else "$config\n")
    }

    private fun declare(message: String) {
        Files.writeString(slice, """
            extensions:
              keel:
                only-engine-validator:
                  - package: com.example.application
                    name: ValidAccount
                    message: "$message"
                    targets: [FIELD]
                    valueType: String
        """.trimIndent())
    }

    private fun update() = KeelUpdateEngine(root, emptyList(), "test", false, false, System.out, System.err).run()
    private fun accept() = KeelAcceptEngine(root, emptyList(), "test", false, System.out, System.err).run()

    private fun adopt() {
        configure(true)
        Files.writeString(Files.createDirectories(root.resolve("model")).resolve("project.model.yaml"), "project: {name: demo}")
        declare("first")
        assertEquals(0, Git.run(root, "init", "-q").exitCode)
        assertEquals(0, Git.run(root, "-c", "user.name=Test", "-c", "user.email=test@example.org",
            "commit", "--allow-empty", "-qm", "base").exitCode)
        assertEquals(0, update())
    }

    @Test
    fun failedPublicationRestoresPureBaseBeforeChangedInputAndHandwrittenRetry() {
        adopt()
        val pointer = root.resolve("build/keel/regeneration/pending/current")
        val before = listOf(output, lock, pointer).associateWith(Files::readString)
        val parent = KeelLockCodec.read(lock)!!
        declare("interrupted")
        val inputs = GenerationInputs(KeelConfigLoader.load(root), emptyList())
        val candidate = inputs.identity("test")
        val artifact = inputs.plan.renderedArtifacts.single { it.outputPath.endsWith("ValidAccount.kt") }
        val batch = OutputBatch(root).apply { write(artifact.outputPath, artifact.content) }
        val pending = Pending(root)
        val error = assertThrows<KeelPreconditionException> {
            pending.publish(parent, candidate, mapOf(artifact.outputPath to artifact.content), batch = batch) {
                assertEquals(artifact.content, Files.readString(output))
                assertNotEquals(before[pointer], Files.readString(pointer))
                Files.writeString(root, "not a writable file")
            }
        }
        assertTrue(error.message!!.contains("lock unchanged") && error.message!!.contains("rolled back"))
        before.forEach { (path, content) -> assertEquals(content, Files.readString(path)) }
        assertEquals(before[output], pending.read(parent)!!.tree[artifact.outputPath])
        declare("third")
        Files.writeString(output, before.getValue(output) + "// handwritten\n")
        assertEquals(0, update())
        assertTrue(Files.readString(output).endsWith("// handwritten\n"))
        assertEquals(Digests.sha256File(output), KeelLockCodec.read(lock)!!.outputsByPath[artifact.outputPath])
        assertTrue(Files.readString(output).contains("third"))
        assertFalse(Files.readString(output).contains("interrupted"))
    }

    @Test
    fun modelOnlyChangeReplansAndExplicitRemovalUsesManagedDeletion() {
        adopt()
        val before = KeelLockCodec.read(lock)!!
        assertEquals(listOf(ArtifactAddonId("keel", "only-engine-validator")), before.modelAddons)
        declare("second")
        assertEquals(0, update())
        assertNotEquals(before.fingerprint, KeelLockCodec.read(lock)!!.fingerprint)
        assertTrue(Files.readString(output).contains("second"))
        Files.delete(slice)
        assertEquals(0, update())
        assertFalse(Files.exists(output))
        assertTrue(KeelLockCodec.read(lock)!!.modelAddons.isEmpty())
    }

    @Test
    fun absentProviderCannotDropOutputsEvenIfDeclarationIsAlsoRemoved() {
        adopt()
        val pointer = root.resolve("build/keel/regeneration/pending/current")
        val expected = listOf(output, lock, pointer).associateWith { Digests.sha256File(it) }
        configure(false)
        val plan = KeelRenderer(root).plan(KeelConfigLoader.load(root).config)
        assertTrue(plan.warnings.single().contains("account.model.yaml:extensions.keel.only-engine-validator"))
        for (removed in listOf(false, true)) {
            if (removed) Files.delete(slice)
            for (action in listOf(::update, ::accept)) {
                val failure = assertThrows<KeelPreconditionException> { action() }
                assertTrue(failure.message!!.contains("MISSING_MODEL_ADDON: extensions.keel.only-engine-validator"))
                assertEquals(expected, expected.keys.associateWith { Digests.sha256File(it) })
            }
        }
    }

    @Test
    fun movingSlicePreservesIdentityAndTamperedOwnershipFailsClosed() {
        adopt()
        val before = KeelLockCodec.read(lock)!!
        Files.move(slice, slice.resolveSibling("renamed.model.yaml"))
        assertEquals(0, update())
        val after = KeelLockCodec.read(lock)!!
        assertEquals(before.modelDigest, after.modelDigest)
        assertEquals(before.fingerprint, after.fingerprint)
        Files.writeString(lock, Files.readString(lock).replace("only-engine-validator", "other"))
        assertThrows<KeelLockException> { KeelLockCodec.read(lock) }
    }

    @Test
    fun splittingAndReorderingEquivalentSlicesKeepsOneOwnerAndOneSignature() {
        adopt()
        val first = Files.readString(slice)
        val second = first.replace("ValidAccount", "ValidAddress")
        Files.writeString(slice, first + "\n" + second.substringAfter("only-engine-validator:\n"))
        assertEquals(0, update())
        val combined = KeelLockCodec.read(lock)!!
        assertEquals(1, combined.modelAddons.size)
        val other = slice.resolveSibling("other.model.yaml")
        for ((a, b) in listOf(first to second, second to first)) {
            Files.writeString(slice, a)
            Files.writeString(other, b)
            assertEquals(0, update())
            assertEquals(combined, KeelLockCodec.read(lock))
        }
    }

    @Test
    fun ownershipIsOptionalOnlyForModelsWithoutContributionsAndStrictWhenPresent() {
        adopt()
        val initial = KeelLockCodec.read(lock)!!
        val owner = initial.modelAddons.single()
        val other = ArtifactAddonId("acme", "badge")
        for (invalid in listOf(listOf(owner, owner), listOf(owner, other), listOf(owner.copy(extensionId = " ")))) {
            assertThrows<KeelLockException> { KeelLockCodec.write(lock, initial.copy(modelAddons = invalid)) }
        }
        val valid = Files.readString(lock)
        for (invalid in listOf(
            valid.replace("modelAddons:", "modelAddons: []\n  unknown:"),
            valid.replace("contribution:", "other:"),
            valid.replace("contribution:", "contribution: null\n      private:"),
            valid.replace("    - extension:", "    - extension: null\n      extension:"),
        )) {
            Files.writeString(lock, invalid)
            assertThrows<KeelLockException> { KeelLockCodec.read(lock) }
        }
        Files.writeString(lock, valid)
        Files.delete(slice)
        assertEquals(0, update())
        assertFalse(Files.readString(lock).contains("modelAddons"))
        configure(false)
        assertEquals(0, update())
    }
}
