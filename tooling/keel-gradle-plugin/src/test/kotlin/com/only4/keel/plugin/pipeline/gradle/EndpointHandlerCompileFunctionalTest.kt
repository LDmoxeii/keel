package com.only4.keel.plugin.pipeline.gradle

import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

/**
 * A15：http 与 rpc 入口各生成一个可编译的 EndpointHandler 骨架，
 * 且骨架不感知 operation。
 */
class EndpointHandlerCompileFunctionalTest {

    @TempDir
    lateinit var projectDir: Path

    @Test
    fun `http and rpc handlers compile and stay operation agnostic`() {
        FunctionalFixtureSupport.copyCompileFixture(projectDir, "endpoint-handler-compile-sample")

        val build = runner("keelGenerate", ":contract:compileKotlin", ":adapter:compileKotlin").build()

        assertEquals(TaskOutcome.SUCCESS, build.task(":keelGenerate")?.outcome, build.output)
        assertEquals(TaskOutcome.SUCCESS, build.task(":contract:compileKotlin")?.outcome, build.output)
        assertEquals(TaskOutcome.SUCCESS, build.task(":adapter:compileKotlin")?.outcome, build.output)

        listOf(HTTP_HANDLER, RPC_HANDLER).forEach { relativePath ->
            val path = projectDir.resolve(relativePath)
            assertTrue(Files.isRegularFile(path), "missing generated handler: $relativePath")
            val content = Files.readString(path)
            val endpoint = path.fileName.toString().removeSuffix("Handler.kt")
            val contract = "com.acme.handler.contract.endpoints.booking.$endpoint"
            assertTrue(content.lines().contains("import $contract"), content)
            assertTrue(content.contains("EndpointHandler<$endpoint.Request, $endpoint.Response>"), content)
            assertTrue(content.contains("override fun handle(request: $endpoint.Request): $endpoint.Response ="), content)
            assertTrue(content.contains("TODO(\"实现 $contract 入口：解析请求、调用应用层、组装响应\")"), content)
            assertTrue(content.contains("TODO("), content)
            assertFalse(content.contains("analysis.metadata"), content)
            assertFalse(content.contains("Cmd"), content)
            assertFalse(content.contains("Qry"), content)
        }
    }

    @Test
    fun `model route changes and deletion leave no stale adapter registration`() {
        FunctionalFixtureSupport.copyCompileFixture(projectDir, "endpoint-handler-compile-sample")
        val model = projectDir.resolve("model/_shared.model.yaml")
        val generated = projectDir.resolve(
            "adapter/build/generated/keel/main/kotlin/com/acme/handler/adapter/endpoints/booking",
        )
        val binding = generated.resolve("CreateBookingEndpointHttpBinding.kt")
        runner("keelGenerate").build()
        assertFalse(Files.exists(binding))
        runner(":adapter:compileKotlin").build()
        assertTrue(Files.readString(binding).contains("path = \"/api/bookings\""))
        assertFalse(Files.exists(generated.resolve("GetBookingEndpointHttpBinding.kt")))

        val original = Files.readString(model)
        Files.writeString(model, original.replace("/api/bookings", "/v2/bookings"))
        runner("keelGenerateSources").build()
        assertTrue(Files.readString(binding).contains("path = \"/v2/bookings\""))
        assertFalse(Files.readString(binding).contains("/api/bookings"))

        Files.writeString(model, original.substringBefore("  CreateBooking:") + "  GetBooking:" + original.substringAfter("  GetBooking:"))
        val removal = runner(":adapter:compileKotlin").build()
        assertEquals(TaskOutcome.SUCCESS, removal.task(":keelGenerateSources")?.outcome, removal.output)
        assertFalse(Files.exists(binding))
    }

    private fun runner(vararg arguments: String): GradleRunner = GradleRunner.create()
        .withProjectDir(projectDir.toFile())
        .withTestKitDir(gradleUserHome().toFile())
        .withArguments(
            *arguments,
            "-Pcap4k.local.path=${FunctionalFixtureSupport.repositoryRoot()}",
            "--stacktrace",
            "--no-configuration-cache",
        )

    private fun gradleUserHome(): Path {
        val configured = System.getenv("GRADLE_USER_HOME")
        return if (configured.isNullOrBlank()) {
            Path.of(System.getProperty("user.home"), ".gradle")
        } else {
            Path.of(configured)
        }
    }

    companion object {
        private const val HTTP_HANDLER =
            "adapter/src/main/kotlin/com/acme/handler/adapter/endpoints/booking/CreateBookingEndpointHandler.kt"
        private const val RPC_HANDLER =
            "adapter/src/main/kotlin/com/acme/handler/adapter/endpoints/booking/GetBookingEndpointHandler.kt"
    }
}
