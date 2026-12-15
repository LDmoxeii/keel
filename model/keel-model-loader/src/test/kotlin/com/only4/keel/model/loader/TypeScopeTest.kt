package com.only4.keel.model.loader

import java.nio.file.Path
import kotlin.io.path.writeText
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir

class TypeScopeTest {
    @TempDir lateinit var dir: Path

    private val bill = """
        project: { name: billing }
        aggregates:
          Bill:
            table: bill
            fields:
              id: { type: uuid }
              total: { type: Money }
    """.trimIndent()
    private val money = "{ kind: value-object, fields: { cents: { type: long } } }"
    private val local = "types:\n  Bill::Money: $money"
    private val both = "$local\n  Money: $money"

    private fun load(first: String, second: String): KeelModel {
        dir.resolve("a.model.yaml").writeText(first)
        dir.resolve("b.model.yaml").writeText(second)
        return KeelModelLoader.load(ModelPaths(dir, listOf("*.model.yaml")))
    }

    @Test
    fun scopedAndExplicitSharedReferencesSurviveReorderingAndReplay() {
        val use = bill.replace("type: Money", "type: Bill::Money") + "\n      fee: { type: shared::Money }"
        val declarations = "$both\npersistence:\n  Bill::Money: { kind: json }"
        val model = load(use, declarations)
        val fields = model.aggregates.getValue("Bill").fields
        assertEquals("Bill::Money", (fields.getValue("total").type as FieldType.Named).name)
        assertEquals("Money", (fields.getValue("fee").type as FieldType.Named).name)
        assertEquals(mapOf("Bill::Money" to ValueStorage.JSON), model.persistence)
        assertEquals(model.canonicalYaml(), load(declarations, use).canonicalYaml())
        assertEquals(model.canonicalYaml(), load(model.canonicalYaml(), "{}").canonicalYaml())
    }

    @Test
    fun ambiguousReferenceListsUseAndCandidates() {
        val error = assertThrows<ModelException> { load(bill, both) }
        assertEquals("aggregates.Bill.fields.total.type", error.path)
        assertEquals("a.model.yaml", error.file)
        for (token in listOf("歧义", "types.Bill::Money", "types.Money", "b.model.yaml")) {
            assertTrue(token in error.message.orEmpty(), error.message)
        }
    }

    @Test
    fun localCannotEscapeThroughOtherAggregateOrNestedContainer() {
        val refund = "\n  Refund:\n    fields: { id: { type: uuid }, amount: { type: Bill::Money } }"
        val error = assertThrows<ModelException> { load(bill + refund, local) }
        assertEquals("aggregates.Refund.fields.amount.type", error.path)
        assertTrue("types.Bill::Money" in error.message.orEmpty())
        val nested = "\n  Quote: { kind: value-object, fields: { totals: { type: list<Money> } } }"
        val container = assertThrows<ModelException> { load(bill, local + nested) }
        assertEquals("types.Quote.fields.totals.type", container.path)
        assertTrue("不可见" in container.message.orEmpty())
    }

    @Test
    fun duplicateDeclarationsAndMappingsAreNotMerged() {
        for (input in listOf(local, "persistence:\n  Bill::Money: { kind: json }")) {
            val error = assertThrows<ModelException> { load("$bill\n$input", input) }
            assertEquals(ErrorCode.DUPLICATE_DEFINITION, error.code)
            assertEquals(input.substringBefore(':') + ".Bill::Money", error.path)
            assertTrue("a.model.yaml" in error.message.orEmpty() && "b.model.yaml" in error.message.orEmpty())
        }
    }

    @Test
    fun mappingRequiresExactDeclarationAndExplicitJson() {
        for (mapping in listOf("Money: { kind: json }", "Bill::Money: { kind: xml }", "Bill::Money: { kind: json, x: 1 }")) {
            val error = assertThrows<ModelException> { load(bill, "$local\npersistence:\n  $mapping") }
            assertTrue(error.path.startsWith("persistence."), error.message)
        }
        val error = assertThrows<ModelException> { load(bill, local.replace("Bill::", "Other::")) }
        assertEquals("types.Other::Money", error.path)
    }
}
