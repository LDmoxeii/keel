package com.only4.keel.plugin.pipeline.gradle

import com.fasterxml.jackson.databind.JsonNode
import com.only4.keel.plugin.pipeline.json.PipelineJson
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.invariantSeparatorsPathString
import kotlin.io.path.writeText

class CausalFlowFunctionalTest {
    private val mapper = PipelineJson.newMapper()

    @Test
    fun `plan and generated pairs preserve event paths and independent RPC root`(@TempDir project: Path) {
        writeGraphFixture(project)
        FunctionalFixtureSupport.runner(project, "keelAnalysisPlan", "keelAnalysisGenerate", "--max-workers=2").build()
        val root = project.resolve("build/keel/views/flows")
        val expected = checkIndex(root)
        val plan = mapper.readTree(project.resolve("build/keel/analysis-plan.json").toFile())
        val planned = plan.get("items").map { it.get("outputPath").asText() }
        assertEquals(expected.map { "build/keel/views/flows/$it" }.sorted(), planned.sorted())
        val actual = Files.walk(root).use { files ->
            files.filter { Files.isRegularFile(it) }.map { root.relativize(it).invariantSeparatorsPathString }.toList()
        }
        assertEquals(expected.sorted(), actual.sorted())
    }

    private fun writeGraphFixture(project: Path) {
        project.resolve("settings.gradle.kts").writeText("rootProject.name = \"flow-evidence\"")
        project.resolve("build.gradle.kts").writeText("""plugins { id("io.github.ldmoxeii.keel.pipeline") }""")
        project.resolve("keel.yaml").writeText(
            """
            project:
              basePackage: demo
              layout: single-module
            analysis:
              inputDirs: [graph]
            generators:
              flow: {}
            """.trimIndent(),
        )
        val graph = Files.createDirectory(project.resolve("graph"))
        graph.resolve("nodes.json").writeText(
            """[
              {"id":"Received","type":"integrationevent"},
              {"id":"Inbox","type":"integrationeventhandler"},
              {"id":"Book","type":"command"},
              {"id":"Handler","type":"commandhandler"},
              {"id":"Alternate","type":"commandhandler"},
              {"id":"Booking::reserve","type":"entitymethod"},
              {"id":"Booking::book","type":"entitymethod"},
              {"id":"Booked","type":"domainevent"},
              {"id":"Listener","type":"domaineventhandler"},
              {"id":"Notify","type":"command"},
              {"id":"endpoint-rpc:booking:notify","type":"endpointrpcproviderbinding"},
              {"id":"endpoint-rpc:booking:get","type":"endpointrpcproviderbinding"},
              {"id":"Get","type":"query"}
            ]""",
        )
        graph.resolve("rels.json").writeText(
            """[
              {"fromId":"Received","toId":"Inbox","type":"IntegrationEventToHandler"},
              {"fromId":"Inbox","toId":"Book","type":"IntegrationEventHandlerToCommand"},
              {"fromId":"Book","toId":"Handler","type":"CommandToCommandHandler"},
              {"fromId":"Handler","toId":"Booking::book","type":"CommandHandlerToEntityMethod"},
              {"fromId":"Booking::book","toId":"Booked","type":"EntityMethodToDomainEvent"},
              {"fromId":"Book","toId":"Alternate","type":"CommandToCommandHandler"},
              {"fromId":"Alternate","toId":"Booking::reserve","type":"CommandHandlerToEntityMethod"},
              {"fromId":"Booking::reserve","toId":"Booked","type":"EntityMethodToDomainEvent"},
              {"fromId":"Booked","toId":"Listener","type":"DomainEventToHandler"},
              {"fromId":"Listener","toId":"Notify","type":"DomainEventHandlerToCommand"},
              {"fromId":"endpoint-rpc:booking:notify","toId":"Notify","type":"EndpointRpcProviderBindingToCommand"},
              {"fromId":"endpoint-rpc:booking:get","toId":"Get","type":"EndpointRpcProviderBindingToQuery"}
            ]""",
        )
    }

    private fun checkIndex(root: Path): Set<String> {
        fun read(path: String) = mapper.readTree(root.resolve(path).toFile())
        val index = read("index.json")
        val skipped = index.get("skipped").single()
        assertEquals("endpoint-rpc:booking:get", skipped.get("entryId").asText())
        assertEquals("not-a-command-entry", skipped.get("reason").asText())
        val flows = index.get("flows")
        assertEquals(listOf("Received", "endpoint-rpc:booking:notify"), flows.map { it.get("entryId").asText() })
        val expected = mutableSetOf("index.json")
        for (row in flows) {
            val json = row.get("json").asText()
            val architecture = row.get("architecture").asText()
            assertEquals(json.removeSuffix(".json") + ".architecture.json", architecture)
            expected.addAll(listOf(json, architecture))
            val flow = read(json)
            val candidate = read(architecture)
            assertEquals(row.get("entryId"), flow.get("entry").get("id"))
            assertEquals("architecture", candidate.get("diagram_type").asText())
            assertEquals(flow.get("nodes").size(), row.get("nodeCount").asInt())
            assertEquals(flow.get("edges").size(), row.get("edgeCount").asInt())
            assertEquals(flow.get("details").size(), row.get("detailCount").asInt())
            assertTrue(flow.get("digest").asText().startsWith("sha256:"))
            if (row.get("entryId").asText() != "Received") {
                assertEquals("endpointrpcproviderbinding", row.get("entryType").asText())
                assertEquals("rpc", flow.get("trigger").asText())
                assertEquals("EndpointRpcProviderBindingToCommand", flow.get("edges").single().get("kind").asText())
                assertEquals(0, flow.get("details").size())
            } else {
                assertEquals("integrationevent", row.get("entryType").asText())
                expected.addAll(checkEventDetails(root, flow, candidate))
            }
        }
        return expected
    }

    private fun checkEventDetails(root: Path, flow: JsonNode, candidate: JsonNode): Set<String> {
        fun read(path: String) = mapper.readTree(root.resolve(path).toFile())
        val expected = mutableSetOf<String>()
        assertEquals("event", flow.get("trigger").asText())
        val nodes = flow.get("nodes")
        assertEquals(setOf("Received", "Book", "Booked", "Notify"),
            nodes.filterNot { it.get("role").asText() == "detail" }.map { it.get("id").asText() }.toSet())
        val links = candidate.get("components").flatMap { it.path("drilldowns").toList() }
        assertEquals(3, links.size)
        val paths = flow.get("details").map { ref ->
            val id = ref.get("id").asText()
            val data = "detail/$id.json"
            val view = "detail/$id.architecture.json"
            expected.addAll(listOf(data, view))
            val detail = read(data)
            assertEquals(id, detail.get("id").asText())
            assertEquals("Received", detail.get("entryId").asText())
            assertTrue(detail.get("digest").asText().startsWith("sha256:"))
            val output = read(view).get("meta").get("output").asText()
            assertEquals("$id.html", output)
            assertEquals(1, links.count { it.get("href").asText() == output })
            val point = nodes.single { it.path("detail").asText() == id }.get("id")
            val edges = flow.get("edges")
            assertEquals(detail.get("from"), edges.single { it.get("to") == point }.get("from"))
            assertEquals(detail.get("to"), edges.single { it.get("from") == point }.get("to"))
            detail
        }
        assertEquals(3, paths.size)
        assertEquals(
            setOf("Received" to "Book", "Book" to "Booked", "Booked" to "Notify"),
            paths.map { it.get("from").asText() to it.get("to").asText() }.toSet(),
        )
        val merged = paths.single { it.get("from").asText() == "Book" }
        assertEquals(
            setOf("Book", "Handler", "Alternate", "Booking::book", "Booking::reserve", "Booked"),
            merged.get("nodes").map { it.get("id").asText() }.toSet(),
        )
        assertEquals(6, merged.get("edges").size())
        return expected
    }
}
