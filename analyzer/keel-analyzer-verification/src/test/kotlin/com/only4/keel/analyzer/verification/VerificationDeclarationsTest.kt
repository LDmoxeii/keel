package com.only4.keel.analyzer.verification

import com.fasterxml.jackson.databind.ObjectMapper
import com.only4.keel.plugin.pipeline.api.ArtifactOwnership
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class VerificationDeclarationsTest {
    private val json = ObjectMapper()
    private fun property(type: String, column: String) = json.readTree(
        """{"kind":"property","fqName":"Order.total","name":"total","sourceLine":12,"type":"$type","mapping":{"Column":[{"name":"$column"}]}}""",
    )

    @Test
    fun entityColumnDriftIsIndependentOfTheCliAndTypeChecks() {
        val expected = listOf(property("Long", "total"))
        fun compare(type: String, column: String) = compareVerificationDeclarations(
            "Order.kt", ArtifactOwnership.SHARED, expected, listOf(property(type, column)), entity = true,
        )
        assertEquals(emptyList<VerificationDrift>(), compare("Long", "total"))
        assertEquals("type-mismatch", compare("Int", "total").single().kind)
        val mapping = compare("Long", "amount").single()
        assertEquals("signature-mismatch", mapping.kind)
        assertEquals(12, mapping.line)
    }
}
