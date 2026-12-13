package com.only4.keel.plugin.pipeline.agent

import com.fasterxml.jackson.databind.JsonNode
import com.only4.keel.plugin.pipeline.api.AgentAnalysisPartition
import com.only4.keel.plugin.pipeline.api.AgentAnalysisPartitionIds
import com.only4.keel.plugin.pipeline.api.AgentAnalysisDrift
import com.only4.keel.plugin.pipeline.api.AgentAnalysisSource
import com.only4.keel.plugin.pipeline.api.AgentEvidenceFreshness
import com.only4.keel.plugin.pipeline.api.AgentSnapshotStatus

/** Interpret the CLI report independently of Gradle file discovery and diagnostics. */
fun verificationDriftPartition(
    report: JsonNode,
    sourcePath: String,
    redactor: AgentCredentialRedactor,
): AgentAnalysisPartition {
    val items = report.required("drift").also { require(it.isArray) { "drift must be an array" } }
    val drift = items.map { item ->
        fun text(key: String): String = item.required(key).also {
            require(it.isTextual) { "$key must be a string" }
        }.asText()
        val line = item.required("line").also {
            require(it.isIntegralNumber && it.canConvertToInt()) { "line must be an integer" }
        }.asInt()
        AgentAnalysisDrift(
            path = text("path"),
            line = line,
            kind = text("kind"),
            expected = redactor.redact(text("expected")),
            actual = redactor.redact(text("actual")),
        )
    }
    val conflicts = report.get("conflicts")?.let { paths ->
        require(paths.isArray && paths.all { it.isTextual }) { "conflicts must be an array of paths" }
        paths.map(JsonNode::asText)
    }.orEmpty()
    require(conflicts.isEmpty() || drift.isEmpty()) { "conflicted verification cannot also report drift" }
    return AgentAnalysisPartition(
        id = AgentAnalysisPartitionIds.DRIFT,
        requested = true,
        status = if (conflicts.isEmpty()) AgentSnapshotStatus.OK else AgentSnapshotStatus.PARTIAL,
        sources = listOf(AgentAnalysisSource("keel-verify", sourcePath)),
        counts = mapOf("items" to drift.size, "conflicts" to conflicts.size),
        freshness = AgentEvidenceFreshness.UNKNOWN,
        reason = if (conflicts.isEmpty()) null else "Verification stopped at unresolved conflict markers.",
        drift = drift,
        conflicts = conflicts,
    )
}
