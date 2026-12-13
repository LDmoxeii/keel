package com.only4.keel.plugin.pipeline.agent

import com.only4.keel.plugin.pipeline.api.AgentSnapshotStatus
import com.only4.keel.plugin.pipeline.json.PipelineJson
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class VerificationDriftPartitionTest {
    private fun partition(raw: String) = verificationDriftPartition(
        PipelineJson.newMapper().readTree(raw), "verify.json", AgentCredentialRedactor(),
    )

    @Test
    fun conflictsDoNotMasqueradeAsCompletedVerification() {
        assertEquals(AgentSnapshotStatus.OK, partition("""{"drift":[]}""").status)
        assertEquals(AgentSnapshotStatus.PARTIAL, partition("""{"drift":[],"conflicts":["A.kt"]}""").status)
        val drift = """{"path":"A.kt","kind":"type-mismatch","line":8,"expected":"Long","actual":"Int"}"""
        assertEquals("Int", partition("""{"drift":[$drift]}""").drift.single().actual)
        assertThrows(IllegalArgumentException::class.java) {
            partition("""{"drift":[$drift],"conflicts":["A.kt"]}""")
        }
    }
}
