package com.only4.keel.plugin.pipeline.source.model

import com.only4.keel.model.loader.KeelModelLoader
import com.only4.keel.model.loader.ModelPaths
import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class ModelDesignProjectionTest {

    @TempDir
    lateinit var tempDir: Path

    private fun load() = KeelModelLoader.load(
        ModelPaths(
            Path.of("..", "..", "..", "model", "examples").toAbsolutePath().normalize(),
            listOf(
                "_shared.model.yaml",
                "website-customer.model.yaml",
                "website-demand.model.yaml",
                "website-demand.api.model.yaml",
            ),
        ),
    )

    @Test
    fun `operations project to design entries with default artifacts`() {
        val entries = ModelDesignProjection.project(load()).entries

        val submit = entries.single { it.name == "SubmitWebsiteDemand" }
        assertEquals("command", submit.tag)
        assertEquals("website.demand", submit.packageName)
        // command.kt.peb 在同一文件里同时产出 Request/Response 与 Handler，不再有独立 command-handler 产物。
        assertEquals(listOf("command"), submit.artifacts.orEmpty().map { it.family })
        assertEquals(listOf("domain", "companyName"), submit.fields.map { it.name })
    }

    @Test
    fun `read model list expands to nested item fields`() {
        val page = ModelDesignProjection.project(load()).entries
            .single { it.name == "PageWebsiteDemandFollowUps" }

        assertEquals("List<Item>", page.resultFields.single { it.name == "items" }.typeExpression)
        val demandId = page.resultFields.single { it.name == "items[].demandId" }
        assertEquals("String", demandId.typeExpression)
        assertEquals("items[].demandId", demandId.sourcePath)
    }

    @Test
    fun `domain and integration events keep aggregate and event name`() {
        val entries = ModelDesignProjection.project(load()).entries

        val accepted = entries.single { it.name == "WebsiteDemandAccepted" }
        assertEquals("domain_event", accepted.tag)
        assertEquals(listOf("WebsiteDemand"), accepted.aggregates)
        assertEquals("website.demand", accepted.packageName)

        val submitted = entries.single { it.name == "WebsiteDemandSubmitted" }
        assertEquals("integration_event", submitted.tag)
        assertEquals("website.demand.submitted", submitted.eventName)
        assertTrue(submitted.artifacts.orEmpty().all { it.variant == "outbound" })
    }

    @Test
    fun `http endpoints project to contract and handler artifacts`() {
        val endpoint = ModelDesignProjection.project(load()).entries
            .single { it.name == "SubmitWebsiteDemandEndpoint" }

        assertEquals("endpoint", endpoint.tag)
        assertEquals("website.demand", endpoint.packageName)
        assertEquals(listOf("endpoint", "endpoint-handler"), endpoint.artifacts.orEmpty().map { it.family })
    }

    @Test
    fun `event endpoints project to contract only`() {
        val endpoint = ModelDesignProjection.project(load()).entries
            .single { it.name == "WebsiteDemandCallbackEndpoint" }

        assertEquals("endpoint", endpoint.tag)
        assertEquals(listOf("endpoint"), endpoint.artifacts.orEmpty().map { it.family })
    }

    @Test
    fun `page element expands independently on query and http without guessing explicit lists`() {
        Files.writeString(
            tempDir.resolve("page.model.yaml"),
            """
            project: { name: demo }
            contexts: { demo: {} }
            types:
              Summary:
                kind: read-model
                fields:
                  id: { type: string, required: true }
            operations:
              PageOrders:
                kind: query
                context: demo
                pageElement: Summary
                input: { keyword: { type: string } }
              Custom:
                kind: query
                context: demo
                output: { rows: { type: "list<Summary>" } }
            endpoints:
              Orders:
                transport: http
                method: POST
                path: /orders
                context: demo
                pageElement: Summary
                input: { keyword: { type: string } }
            """.trimIndent(),
        )
        val entries = ModelDesignProjection.project(KeelModelLoader.load(ModelPaths(tempDir, listOf("*.model.yaml")))).entries
        val query = entries.single { it.name == "PageOrders" }
        val endpoint = entries.single { it.tag == "endpoint" }
        assertEquals("page", query.artifacts.orEmpty().first().variant)
        assertEquals(listOf("keyword"), query.fields.map { it.name })
        assertEquals("POST", endpoint.httpRoute?.method)
        assertEquals("/orders", endpoint.httpRoute?.path)
        assertEquals(false, endpoint.httpRoute?.noResponseBody)
        assertEquals(listOf("pageNum", "pageSize", "keyword"), endpoint.fields.map { it.name })
        assertEquals(listOf("1", "10"), endpoint.fields.take(2).map { it.defaultValue })
        for (entry in listOf(query, endpoint)) {
            assertEquals(listOf("pageNum", "pageSize", "totalCount", "items", "items[].id"), entry.resultFields.map { it.name })
            assertEquals(listOf("Int", "Int", "Long", "List<Item>", "String"), entry.resultFields.map { it.typeExpression })
        }
        assertEquals(listOf("rows", "rows[].id"), entries.single { it.name == "Custom" }.resultFields.map { it.name })
    }

    @Test
    fun `paged query selects the page variant`() {
        Files.createDirectories(tempDir)
        Files.writeString(
            tempDir.resolve("slice.model.yaml"),
            """
            project: { name: demo }
            contexts: { demo: {} }
            operations:
              PageOrders:
                kind: query
                context: demo
                paging: true
            """.trimIndent() + "\n",
        )
        val model = KeelModelLoader.load(ModelPaths(tempDir, listOf("*.model.yaml")))

        val page = ModelDesignProjection.project(model).entries.single { it.name == "PageOrders" }
        assertEquals(
            listOf("query:page", "query-handler:"),
            page.artifacts.orEmpty().map { "${it.family}:${it.variant}" },
        )
    }
}
