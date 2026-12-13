package com.only4.keel.cli

import com.fasterxml.jackson.databind.ObjectMapper
import com.only4.keel.plugin.pipeline.config.KeelConfigLoader
import com.only4.keel.regeneration.GenerationInputs
import com.only4.keel.regeneration.Digests
import com.only4.keel.regeneration.KeelLockCodec
import com.only4.keel.model.loader.KeelModelLoader
import com.only4.keel.regeneration.LockOutput
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path

class KeelEvidenceTest {
    @Test
    fun planAndLockUseTheSameConfigurationAndModelUntilNextInvocation(@TempDir project: Path) {
        CliTestSupport.copyParityFixture(project)
        val loaded = KeelConfigLoader.load(project)
        val before = GenerationInputs(loaded, emptyList())
        val originalDigest = Digests.sha256File(project.resolve("keel.yaml"))
        val originalModel = KeelModelLoader.load(loaded.yamlTree, project)
        Files.writeString(project.resolve("model/extra.model.yaml"), """
            operations:
              ExtraOrder:
                kind: command
                context: order.submit
                input:
                  orderId: { type: long, required: true }
        """.trimIndent())
        Files.writeString(project.resolve("keel.yaml"), "\n# next invocation\n", java.nio.file.StandardOpenOption.APPEND)

        val lock = before.identity("test")
        assertEquals(originalDigest, lock.configDigest)
        assertEquals(Digests.canonicalModelDigest(originalModel.canonicalYaml()), lock.modelDigest)
        val next = GenerationInputs(KeelConfigLoader.load(project), emptyList())
        assertTrue(next.identity("test").modelDigest != lock.modelDigest)
        assertTrue(next.identity("test").configDigest != lock.configDigest)
        assertEquals(before.plan.planItems.size + 1, next.plan.planItems.size)
    }

    @Test
    fun evidenceSeparatesCurrentModelFromLockedGenerationUntilUpdate(@TempDir project: Path) {
        CliTestSupport.copyParityFixture(project)
        val source = project.resolve("model/extra.model.yaml")
        fun writeModel(field: String) = Files.writeString(source, """
            operations:
              ExtraOrder:
                kind: command
                context: order.submit
                input:
                  $field: { type: long, required: true }
        """.trimIndent())
        fun lockCurrentModel() {
            val loaded = KeelConfigLoader.load(project)
            KeelLockCodec.write(
                project.resolve(loaded.config.regeneration.lockFile),
                GenerationInputs(loaded, emptyList()).identity("test"),
            )
        }
        fun read(layer: String): com.fasterxml.jackson.databind.JsonNode {
            val output = ByteArrayOutputStream()
            val args = listOf("--project", project.toString(), "--layer", layer, "--stdout") +
                if (layer == "l2") listOf("--element", "operations.ExtraOrder") else emptyList()
            PrintStream(output).use { assertEquals(0, evidenceCommand(args, it)) }
            return ObjectMapper().readTree(output.toByteArray())
        }
        writeModel("orderId")
        lockCurrentModel()
        val old = read("l2")
        assertEquals("lock-backed", old["verification"].asText())
        writeModel("skuId")
        val changed = listOf("l0", "l1", "l2").map(::read)
        assertEquals("model-drift", changed.last()["verification"].asText())
        assertTrue(changed.last()["fields"].toString().contains("skuId"))
        lockCurrentModel()
        val current = read("l2")
        assertEquals("lock-backed", current["verification"].asText())
        assertTrue(old["modelDigest"] != current["modelDigest"])
        for (layer in changed) {
            assertEquals(current["modelDigest"], layer["modelDigest"])
            assertEquals(old["modelDigest"], layer["lockedModelDigest"])
            assertEquals(old["generationFingerprint"], layer["generationFingerprint"])
        }
    }

    @Test
    fun l2ReportsOnlyLockedArtifactsOwnedByTheExactModelElement(@TempDir project: Path) {
        CliTestSupport.copyParityFixture(project)
        Files.writeString(
            project.resolve("model/items.model.yaml"),
            """
            aggregates:
              Item:
                context: order.submit
                table: catalog_item
                fields:
                  id: { type: uuid }
              Extra:
                context: order.submit
                table: catalog_item_extra
                fields:
                  id: { type: uuid }
            """.trimIndent(),
        )
        Files.writeString(
            project.resolve("model/order-submit-extra.model.yaml"),
            """
            operations:
              SubmitOrderExtra:
                kind: command
                context: order.submit
                input:
                  orderId: { type: long, required: true }
            """.trimIndent(),
        )
        val loaded = KeelConfigLoader.load(project)
        val inputs = GenerationInputs(loaded, emptyList())
        val plan = inputs.plan
        val paths = plan.planItems.map { it.outputPath }
        val submitPath = paths.single { it.endsWith("/SubmitOrderCmd.kt") }
        val otherPath = paths.single { it.endsWith("/SubmitOrderExtraCmd.kt") }
        val unlockedPath = paths.single { it.endsWith("/FindOrderQryHandler.kt") }
        val stalePath = submitPath.replace("/SubmitOrderCmd.kt", "/OldSubmitOrderCmd.kt")
        KeelLockCodec.write(
            project.resolve(loaded.config.regeneration.lockFile),
            inputs.identity("test").copy(
                outputs = (paths - unlockedPath + stalePath).filterNot { "build" in it.split('/') }
                    .map { LockOutput(it, Digests.sha256(it)) },
            ),
        )

        fun l2(id: String): List<String> {
            val output = ByteArrayOutputStream()
            PrintStream(output, true, Charsets.UTF_8).use { stream ->
                assertEquals(0, evidenceCommand(
                    listOf("--project", project.toString(), "--layer", "l2", "--element", id, "--stdout"),
                    stream,
                ))
            }
            assertTrue(output.size() <= 8192)
            val evidence = ObjectMapper().readTree(output.toByteArray())
            assertEquals(KeelLockCodec.read(project.resolve(loaded.config.regeneration.lockFile))!!.fingerprint, evidence["generationFingerprint"].asText())
            return evidence.get("generatedPaths").map { it.asText() }
        }

        assertEquals(listOf(submitPath), l2("operations.SubmitOrder"))
        assertEquals(listOf(otherPath), l2("operations.SubmitOrderExtra"))
        assertEquals(listOf(paths.single { it.endsWith("/FindOrderQry.kt") }), l2("operations.FindOrder"))
        val itemPaths = l2("aggregates.Item")
        assertEquals(
            listOf("CatalogItem.kt", "CatalogItemFactory.kt"),
            itemPaths.map { it.substringAfterLast('/') }.sorted(),
        )
    }
}
