package com.only4.keel.plugin.pipeline.source.model

import com.only4.keel.model.loader.KeelModelLoader
import com.only4.keel.model.loader.ModelException
import com.only4.keel.model.loader.ModelPaths
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import java.nio.file.Path
import kotlin.io.path.writeText
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir

class ModelValueBindingTest {
    @TempDir lateinit var dir: Path
    private val config = ProjectConfig(basePackage = "demo")
    private val project = """
        project: { name: billing }
        aggregates:
          Bill:
            table: billing_row
            fields:
              id: { type: uuid }
              total: { type: Money, required: true }
        types:
          Money:
            kind: value-object
            fields:
              amount: { type: decimal, precision: 18, scale: 2, required: true }
    """.trimIndent()

    private fun load(yaml: String) = dir.resolve("billing.model.yaml").let {
        it.writeText(yaml)
        KeelModelLoader.load(ModelPaths(dir, listOf("*.model.yaml")))
    }

    @Test
    fun pureValueIsIndependentOfMappedColumn() {
        val model = load(project)
        val value = ModelTypeProjection.valueObjects(model, config).single()
        assertNull(value.persistence)
        assertEquals("java.math.BigDecimal", value.fields.single().typeExpression)
        val error = assertThrows<ModelException> { ModelSchemaProjection.project(model, config) }
        assertEquals("billing.model.yaml", error.file)
        assertEquals("aggregates.Bill.fields.total.type", error.path)
        assertTrue("persistence.Money" in error.message.orEmpty())

        val mapped = load("$project\npersistence: { Money: { kind: json } }")
        val projected = ModelTypeProjection.valueObjects(mapped, config).single()
        assertEquals(value, projected.copy(persistence = null))
        assertEquals("json", projected.persistence?.kind)
        val column = ModelSchemaProjection.project(mapped, config).tables.single().columns.last()
        assertEquals("demo.domain.shared.Money", column.kotlinType)
        assertEquals(column.kotlinType, column.typeBinding)
        assertEquals(1_000_000, column.columnSize)
    }

    @Test
    fun localUsesPhysicalEntityIdentityAndLogicalEvidenceKey() {
        val yaml = project.replace("  Money:", "  Bill::Money:") + "\npersistence:\n  Bill::Money: { kind: json }"
        val model = load(yaml)
        val value = ModelTypeProjection.valueObjects(model, config).single()
        assertEquals("types.Bill::Money", value.modelElementId)
        assertEquals(listOf("BillingRow"), value.aggregates)
        val column = ModelSchemaProjection.project(model, config).tables.single().columns.last()
        assertEquals("demo.domain.aggregates.billing_row.Money", column.typeBinding)
        assertEquals("${value.packageName}.${value.name}", column.typeBinding)
    }

    @Test
    fun sameOutputIdentityAndNativeBypassAreRejected() {
        val local = project.replace("  Money:", "  Bill::Money:")
        val sameAsEntity = local.replace("Money", "BillingRow")
        val entity = assertThrows<IllegalArgumentException> { ModelTypeProjection.valueObjects(load(sameAsEntity), config) }
        assertTrue("types.Bill::BillingRow and aggregates.Bill" in entity.message.orEmpty())
        val collision = local.replace("types:", "  Refund: { table: billing_row, fields: { id: { type: uuid } } }\ntypes:") +
            "\n  Refund::Money: { kind: value-object, fields: { cents: { type: long } } }"
        val duplicate = assertThrows<IllegalArgumentException> { ModelTypeProjection.valueObjects(load(collision), config) }
        for (token in listOf("types.Bill::Money", "types.Refund::Money", "demo.domain.aggregates.billing_row.Money")) {
            assertTrue(token in duplicate.message.orEmpty(), duplicate.message)
        }
        val spoof = local + "\n  Quote: { kind: value-object, fields: { price: { type: demo.domain.aggregates.billing_row.Money } } }"
        val error = assertThrows<IllegalArgumentException> { ModelTypeProjection.valueObjects(load(spoof), config) }
        assertTrue("types.Quote.fields.price" in error.message.orEmpty())
        assertTrue("types.Bill::Money" in error.message.orEmpty())
    }
}
