package com.only4.keel.model.loader

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class KeelModelLoaderTest {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun allocationIsOnlyValidForMatchingPrimaryKeyStorage() {
        fun write(id: String, extra: String = "") = TestModels.write(tempDir, "id.model.yaml", """
            project: { name: demo }
            aggregates:
              Invoice:
                table: invoice
                fields:
                  id: { $id }
                  code: { type: uuid$extra }
        """)
        for (declaration in listOf("type: long", "type: uuid, allocation: database-identity",
            "type: long, allocation: uuid7", "type: uuid, allocation: other")) {
            write(declaration)
            TestModels.assertModelError(ErrorCode.MODEL_SHAPE, "id.model.yaml", "aggregates.Invoice.fields.id.allocation") {
                TestModels.loadDir(tempDir)
            }
        }
        write("type: uuid", ", allocation: assigned")
        TestModels.assertModelError(ErrorCode.MODEL_SHAPE, "id.model.yaml", "aggregates.Invoice.fields.code.allocation") {
            TestModels.loadDir(tempDir)
        }
        for (allocation in listOf("assigned", "database-identity")) {
            write("type: long, allocation: $allocation")
            val model = TestModels.loadDir(tempDir)
            assertEquals(allocation, model.aggregates.getValue("Invoice").fields.getValue("id").allocation)
            assertTrue(model.canonicalYaml().contains(allocation))
        }
    }

    @Test
    fun assemblesFragmentsIntoExpectedModel() {
        val model = TestModels.loadExamples()
        val actual = TestModels.parseYaml(model.canonicalYaml())
        val expected = TestModels.parseYaml(
            Files.readString(TestModels.examplesDir.resolve("expected-full.model.yaml")),
        )
        assertEquals(expected, actual)
    }

    @Test
    fun privateInputsRetainSliceAndStructureWithoutAnInstalledProvider() {
        TestModels.write(tempDir, "a.model.yaml", """
            project: { name: demo }
            extensions:
              acme.test:
                badges: [{custom: [true, 3, "003", "123", "true", null]}]
        """)
        TestModels.write(tempDir, "b.model.yaml", """
            extensions:
              acme.test:
                badges: [{custom: []}]
        """)
        val model = TestModels.loadDir(tempDir)
        assertEquals(listOf("a.model.yaml", "b.model.yaml"), model.extensions.map { it.file })
        assertEquals("extensions.acme.test.badges", model.extensions.first().path)
        val badges = TestModels.parseYaml(model.canonicalYaml())["extensions"]["acme.test"]["badges"]
        assertEquals(TestModels.parseYaml("""[{custom: []}, {custom: [true, 3, "003", "123", "true", null]}]"""), badges)
    }

    @Test
    fun extensionBoundaryDoesNotRelaxCoreValidation() {
        for (invalid in listOf("oops", "{foo: []}", "{foo: {bar: true}}", "{'': {bar: []}}")) {
            TestModels.write(tempDir, "a.model.yaml", "project: { name: demo }\nextensions: $invalid")
            val error = org.junit.jupiter.api.assertThrows<ModelException> { TestModels.loadDir(tempDir) }
            assertEquals(ErrorCode.MODEL_SHAPE, error.code)
            assertEquals("a.model.yaml", error.file)
        }
        TestModels.write(tempDir, "a.model.yaml", """
            project: { name: demo, descrption: typo }
            extensions: {foo: {bar: {descrption: private}}}
        """)
        TestModels.assertModelError(ErrorCode.MODEL_SHAPE, "a.model.yaml", "project.descrption") { TestModels.loadDir(tempDir) }
    }

    @Test
    fun assemblyIsOrderIndependent() {
        val forward = TestModels.loadExamples(TestModels.slices).canonicalYaml()
        val reverse = TestModels.loadExamples(TestModels.slices.reversed()).canonicalYaml()
        val shuffled = TestModels.loadExamples(
            listOf(
                TestModels.slices[2],
                TestModels.slices[0],
                TestModels.slices[3],
                TestModels.slices[1],
            ),
        ).canonicalYaml()
        assertEquals(forward, reverse)
        assertEquals(forward, shuffled)
    }

    @Test
    fun duplicateDefinitionAcrossFilesFails() {
        TestModels.write(
            tempDir, "a-slice.model.yaml",
            """
            aggregates:
              WebsiteCustomer:
                fields:
                  id: { type: uuid }
            """,
        )
        TestModels.write(
            tempDir, "b-slice.model.yaml",
            """
            aggregates:
              WebsiteCustomer:
                fields:
                  id: { type: uuid }
            """,
        )
        val error = TestModels.assertModelError(
            ErrorCode.DUPLICATE_DEFINITION,
            "b-slice.model.yaml",
            "aggregates.WebsiteCustomer",
        ) { TestModels.loadDir(tempDir) }
        assertTrue(error.message!!.contains("a-slice.model.yaml"))
        assertTrue(error.message!!.contains("b-slice.model.yaml") || error.message!!.contains("b-slice"))
    }

    @Test
    fun objectSplitAcrossFilesFails() {
        TestModels.write(
            tempDir, "a-fields.model.yaml",
            """
            aggregates:
              WebsiteCustomer:
                fields:
                  id: { type: uuid }
                  companyName: { type: string }
            """,
        )
        TestModels.write(
            tempDir, "b-unique.model.yaml",
            """
            aggregates:
              WebsiteCustomer:
                fields:
                  id: { type: uuid }
                  companyName: { type: string }
                unique:
                  - { columns: [companyName] }
            """,
        )
        val error = TestModels.assertModelError(
            ErrorCode.DUPLICATE_DEFINITION,
            "b-unique.model.yaml",
            "aggregates.WebsiteCustomer",
        ) { TestModels.loadDir(tempDir) }
        assertTrue(error.message!!.contains("a-fields.model.yaml"))
    }

    @Test
    fun canonicalYamlIsIdempotentAndByteStable() {
        val first = TestModels.loadExamples().canonicalYaml()
        val second = TestModels.loadExamples().canonicalYaml()
        assertEquals(first, second)

        val single = tempDir.resolve("canonical")
        Files.createDirectories(single)
        Files.writeString(single.resolve("model.model.yaml"), first)
        val reloaded = TestModels.loadDir(single).canonicalYaml()
        assertEquals(first, reloaded)
    }

    @Test
    fun resolvesCrossFileFieldAndTypeReferences() {
        val model = TestModels.loadExamples()
        val customerId = model.aggregates.getValue("WebsiteDemand").fields.getValue("customerId")
        assertEquals("WebsiteCustomer", customerId.references)
        val status = model.aggregates.getValue("WebsiteDemand").fields.getValue("status")
        assertEquals("DemandStatus", (status.type as FieldType.Named).name)
        assertEquals(TypeKind.ENUM, model.types.getValue("DemandStatus").kind)
        assertEquals(TypeKind.READ_MODEL, model.types.getValue("DemandSummary").kind)
    }

    @Test
    fun unresolvedReferenceReportsSourceFile() {
        TestModels.write(
            tempDir, "broken.model.yaml",
            """
            project:
              name: broken
            contexts:
              website.demand: {}
            aggregates:
              WebsiteCustomer:
                context: website.demand
                fields:
                  id: { type: uuid }
                  status: { type: MissingStatus }
            """,
        )
        val error = TestModels.assertModelError(
            ErrorCode.UNRESOLVED_REFERENCE,
            "broken.model.yaml",
            "aggregates.WebsiteCustomer.fields.status.type",
        ) { TestModels.loadDir(tempDir) }
        assertTrue(error.message!!.contains("MissingStatus"))
        assertTrue(error.message!!.contains("已定义"))
    }

    @Test
    fun unknownModelKeyFails() {
        TestModels.write(
            tempDir, "keel.yaml",
            """
            model:
              dir: model
              include: ["*.model.yaml"]
              typoKey: x
            """,
        )
        Files.createDirectories(tempDir.resolve("model"))

        val error = TestModels.assertModelError(ErrorCode.CONFIG, "keel.yaml", "model.typoKey") {
            KeelModelLoader.load(tempDir)
        }

        assertTrue(error.message!!.startsWith("[keel.yaml] model.typoKey:"), error.message)
        assertTrue(error.message!!.contains("未知键 typoKey"))
    }

    @Test
    fun modelDirMustStayInsideProject() {
        listOf("../outside", "C:/outside", "C:outside", "/outside").forEach { candidate ->
            TestModels.write(
                tempDir, "keel.yaml",
                """
                model:
                  dir: $candidate
                """,
            )

            val error = TestModels.assertModelError(ErrorCode.CONFIG, "keel.yaml", "model.dir") {
                KeelModelLoader.load(tempDir)
            }

            assertTrue(error.message!!.startsWith("[keel.yaml] model.dir:"), error.message)
        }
    }

    @Test
    fun modelIncludeMustStayInsideProject() {
        TestModels.write(
            tempDir, "keel.yaml",
            """
            model:
              include: ["../outside/*.model.yaml"]
            """,
        )

        val error = TestModels.assertModelError(ErrorCode.CONFIG, "keel.yaml", "model.include") {
            KeelModelLoader.load(tempDir)
        }

        assertTrue(error.message!!.startsWith("[keel.yaml] model.include:"), error.message)
    }
}
