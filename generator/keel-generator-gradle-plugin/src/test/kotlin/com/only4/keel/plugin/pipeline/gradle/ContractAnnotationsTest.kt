package com.only4.keel.plugin.pipeline.gradle

import com.only4.keel.cli.runCli
import com.only4.keel.plugin.pipeline.api.ArtifactOwnership
import com.only4.keel.plugin.pipeline.config.KeelConfigLoader
import com.only4.keel.plugin.pipeline.core.KeelRenderer
import com.only4.keel.plugin.pipeline.core.regeneration.contractDifference
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.copyToRecursively

class ContractAnnotationsTest {
    @TempDir lateinit var root: Path

    private fun cli(command: String, expected: Int = 0) {
        val log = ByteArrayOutputStream()
        val stream = PrintStream(log)
        val exit = runCli(arrayOf(command, "--project", root.toString()), stream, stream)
        assertEquals(expected, exit, log.toString())
    }

    @OptIn(ExperimentalPathApi::class)
    @Test
    fun declaredMessagesRebaseWithoutOpeningOtherProjections() {
        FunctionalFixtureSupport.repositoryRoot().resolve("generator/examples/regeneration")
            .copyToRecursively(root, followLinks = false, overwrite = true)
        fun git(vararg args: String) {
            val process = ProcessBuilder(listOf("git") + args).directory(root.toFile()).redirectErrorStream(true).start()
            val log = process.inputStream.bufferedReader().readText()
            assertEquals(0, process.waitFor(), log)
        }
        val api = root.resolve("model/order.api.model.yaml")
        Files.writeString(api, Files.readString(api)
            .replace("    description: 提交订单", "    input:\n      code: { type: string, required: true }")
            .replace("    description: 分页查询订单", "    output:\n      items: { type: \"list<OrderSummary>\", required: true }"))
        val originalApi = Files.readString(api)
        git("init")
        git("add", "-A")
        git("-c", "user.email=test@example.com", "-c", "user.name=Test", "commit", "-m", "fixture")
        cli("update")
        val plan = KeelRenderer(root).plan(KeelConfigLoader.load(root).config, emptyList())
        val messages = plan.renderedArtifacts.filter { it.ownership == ArtifactOwnership.ANNOTATED }
        assertEquals(setOf("SubmitOrderEndpoint.kt", "PageOrdersEndpoint.kt", "PageOrdersQry.kt", "QuoteInvoice.kt"),
            messages.map { it.outputPath.substringAfterLast('/') }.toSet())
        assertFalse(plan.planItems.any { it.outputPath.endsWith("HttpBinding.kt") })
        val command = root.resolve(plan.planItems.single { it.outputPath.endsWith("/SubmitOrderCmd.kt") }.outputPath)
        Files.writeString(command, Files.readString(command) + "\nfun customized() = Unit\n")
        val fields = mapOf("SubmitOrderEndpoint.kt" to "code", "PageOrdersQry.kt" to "status",
            "PageOrdersEndpoint.kt" to "status", "QuoteInvoice.kt" to "amount")
        val targets = messages.associate { artifact ->
            val file = root.resolve(artifact.outputPath)
            val field = fields.getValue(file.fileName.toString())
            val enhanced = artifact.content.replaceFirst("import ", "import sample.Check\nimport ")
                .replaceFirst("object ", "@Check\nobject ")
                .replaceFirst("val $field:", "@field:Check(\n            42\n        ) val $field:")
            assertTrue("@field:" in enhanced, enhanced)
            Files.writeString(file, enhanced.replace("\n", "\r\n"))
            file to field
        }
        cli("accept")
        val model = root.resolve("model/order.model.yaml")
        val shared = root.resolve("model/_shared.model.yaml")
        val original = Files.readString(model).replace("\r\n", "\n")
        val types = Files.readString(shared)
        for (name in listOf("first", "second")) {
            val neighbor = "      $name: { type: string }\n"
            Files.writeString(api, originalApi.replace("      code:", neighbor + "      code:"))
            Files.writeString(model, original.replace("    input:\n      code:", "    input:\n" + neighbor + "      code:")
                .replace("      amount:", neighbor + "      amount:"))
            Files.writeString(shared, types.replace("      status:", neighbor + "      status:"))
            cli("update")
            for ((path, field) in targets) {
                val text = Files.readString(path)
                assertFalse(text.replace("\r\n", "").contains('\n'))
                assertEquals(1, text.lines().count { it == "import sample.Check" }, text)
                assertEquals(1, text.lines().count { "@field:Check(" in it }, text)
                assertTrue("@Check\r\nobject " in text && ") val $field:" in text && "val $name:" in text, text)
            }
            val updated = Files.readString(command)
            assertTrue("fun customized()" in updated && "val $name:" in updated, updated)
        }
        val lock = root.resolve("keel.lock")
        val before = Files.readString(lock)
        val endpoint = targets.keys.single { it.fileName.toString() == "SubmitOrderEndpoint.kt" }
        val enhanced = Files.readString(endpoint)
        Files.writeString(endpoint, enhanced.replace("order.submit", "wrong"))
        cli("update", 3)
        cli("accept", 3)
        assertEquals(before, Files.readString(lock))
        Files.writeString(endpoint, enhanced)
        Files.writeString(api, Files.readString(api).replace("      code:", "      renamed:"))
        cli("update", 3)
        assertTrue("<<<<<<<" in Files.readString(endpoint), Files.readString(endpoint))
        assertEquals(before, Files.readString(lock))
        cli("accept", 3)
        Files.writeString(endpoint, enhanced.replace("val code:", "val renamed:"))
        cli("accept")
        cli("update")
        assertTrue(") val renamed:" in Files.readString(endpoint))
    }

    @Test
    fun onlyAnnotationsAndExplicitImportsCanChange() {
        val source = """
            package demo
            import com.only4.keel.contract.EndpointRequest
            object Find {
                const val OPERATION_NAME: String = "demo.find"
                data class Request(val id: Long, val limit: Int = 10) : EndpointRequest<Response>
                data class Response(val label: String? = null)
            }
        """.trimIndent()
        for ((from, to) in listOf(
            "demo.find" to "demo.other", "const val" to "val", "data class Request" to "class Request",
            "Request(" to "Other(", "EndpointRequest<Response>" to "EndpointRequest<Unit>",
            "val id: Long, val limit: Int = 10" to "val limit: Int = 10, val id: Long",
            "Long" to "String", "String?" to "String", "= 10" to "= 11",
            "val label" to "val extra: Int, val label", "object Find" to "@org.springframework.stereotype.Component object Find",
            "import " to "import jakarta.persistence.Entity\nimport ", "import " to "import other.Long\nimport ",
            "import " to "import sample.*\nimport ", "import " to "import sample.Tag as Check\nimport ",
        )) {
            assertNotNull(contractDifference(source, source.replace(from, to), true, verify = true), to)
        }
    }
}
