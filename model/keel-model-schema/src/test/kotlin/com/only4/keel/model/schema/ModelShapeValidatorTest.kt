package com.only4.keel.model.schema

import com.fasterxml.jackson.databind.ObjectMapper
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class ModelShapeValidatorTest {

    private val json = ObjectMapper()

    @Test
    fun missingRequiredKeyFailsWithPath() {
        val model = json.readTree(
            """{"aggregates":{"WebsiteCustomer":{"table":"website_customer"}}}""",
        )
        val error = assertThrows<ModelShapeException> { ModelSchema.validate(model, "slice.model.yaml") }
        assertEquals("slice.model.yaml", error.file)
        assertEquals("aggregates.WebsiteCustomer", error.path)
        assertTrue(error.message!!.contains("fields"))
    }

    @Test
    fun acceptsIdentifierAllocation() {
        val model = json.readTree(
            """
            {"aggregates":{"WebsiteCustomer":{"fields":{
              "id":{"type":"uuid","allocation":"assigned"}
            }}}}
            """.trimIndent(),
        )
        ModelSchema.validate(model, "slice.model.yaml")
    }

    @Test
    fun rejectsRetiredManagedKey() {
        val model = json.readTree(
            """{"aggregates":{"WebsiteCustomer":{"fields":{"id":{"type":"uuid","managed":"identifier.uuid7"}}}}}""",
        )
        val error = assertThrows<ModelShapeException> { ModelSchema.validate(model, "slice.model.yaml") }
        assertEquals("aggregates.WebsiteCustomer.fields.id.managed", error.path)
    }

    @Test
    fun unknownTopLevelKeyFails() {
        val model = json.readTree("""{"contracts":{}}""")
        val error = assertThrows<ModelShapeException> { ModelSchema.validate(model, "slice.model.yaml") }
        assertEquals("contracts", error.path)
    }
}
