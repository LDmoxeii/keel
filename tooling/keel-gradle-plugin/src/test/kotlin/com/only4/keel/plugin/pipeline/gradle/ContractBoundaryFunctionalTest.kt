package com.only4.keel.plugin.pipeline.gradle

import com.only4.keel.plugin.pipeline.json.PipelineJson
import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.appendText
import kotlin.io.path.createDirectories
import kotlin.io.path.readText
import kotlin.io.path.writeText

class ContractBoundaryFunctionalTest {
    @TempDir lateinit var root: Path

    private val provider get() = root.resolve("provider")

    private fun runner(directory: Path, vararg arguments: String): GradleRunner = GradleRunner.create()
        .withProjectDir(directory.toFile())
        .withTestKitDir(System.getenv("GRADLE_USER_HOME")?.let { Path.of(it) }?.toFile()
            ?: Path.of(System.getProperty("user.home"), ".gradle").toFile())
        .withArguments(*arguments, "-Pcap4k.local.path=${FunctionalFixtureSupport.repositoryRoot()}",
            "--max-workers=2", "--no-configuration-cache", "--stacktrace")

    @Test
    fun `publish to a private fixture repository then compile a separate JVM consumer`() {
        FunctionalFixtureSupport.copyCompileFixture(provider, "endpoint-handler-compile-sample")
        val config = provider.resolve("keel.yaml")
        config.writeText(config.readText().replace("contract: contract", "contract: nested\\api"))
        provider.resolve("settings.gradle.kts").appendText("\nproject(\":contract\").projectDir = file(\"nested/api\")\n")
        val contract = provider.resolve("nested/api").createDirectories().resolve("build.gradle.kts")
        contract.writeText("""
            plugins {
                `java-library`
                `maven-publish`
                alias(libs.plugins.kotlin.jvm)
            }
            group = "com.acme"
            version = "1.0"
            dependencies { api(libs.keel.contract.api) }
            publishing {
                repositories { maven { url = rootProject.uri("../repository") } }
                publications { create<MavenPublication>("contract") { from(components["java"]) } }
            }
        """.trimIndent())
        val plan = runner(provider, "keelPlan", "--check-contract-dependencies", "keelGenerate", "keelAgentSnapshot").build()
        assertTrue("Checked :contract java-api" in plan.output, plan.output)
        assertTrue("Checked :contract java-runtime" in plan.output, plan.output)
        assertTrue("Independent consumption not verified" in plan.output, plan.output)
        val diagnostics = provider.resolve("build/keel/agent/diagnostics.json").readText()
        assertTrue("contract-consumption-unverified" in diagnostics, diagnostics)
        assertTrue("nested/api/src/main/kotlin" in diagnostics, diagnostics)
        val capabilities = PipelineJson.newMapper().readTree(provider.resolve("build/keel/agent/capabilities.json").readText())
        val endpoint = capabilities.get("effective").single { it.get("providerId").asText() == "endpoint" }
        assertTrue(endpoint.get("status").asText() != "ready", endpoint.toString())
        val published = runner(provider, ":contract:publish").build()
        assertEquals(TaskOutcome.SUCCESS, published.task(":contract:compileKotlin")?.outcome, published.output)
        val consumer = root.resolve("consumer")
        FunctionalFixtureSupport.copyCompileFixture(consumer, "contract-consumer")
        val consumed = runner(consumer, "checkConsumption").build()
        assertEquals(TaskOutcome.SUCCESS, consumed.task(":compileKotlin")?.outcome, consumed.output)
        assertEquals(TaskOutcome.SUCCESS, consumed.task(":checkConsumption")?.outcome, consumed.output)

        contract.appendText("\ndependencies { runtimeOnly(project(\":adapter\")) }\n")
        val failed = runner(provider, "keelPlan", "--check-contract-dependencies").buildAndFail()
        assertTrue(":contract java-runtime depends on :adapter" in failed.output, failed.output)
        val report = provider.resolve("build/keel/plan.json").readText()
        assertTrue("FAILED" in report && "CreateBookingEndpoint" in report, report)
        contract.writeText(contract.readText().replace("runtimeOnly(project", "implementation(project"))
        val compile = runner(provider, "keelPlan", "--check-contract-dependencies").buildAndFail()
        assertTrue(":contract compileClasspath depends on :adapter" in compile.output, compile.output)
        contract.writeText(contract.readText().substringBefore("dependencies { implementation(project")
            .replace("api(libs.keel", "implementation(libs.keel"))
        val hiddenApi = runner(provider, "keelPlan", "--check-contract-dependencies").buildAndFail()
        assertTrue("Missing keel-contract-api on java-api" in hiddenApi.output, hiddenApi.output)
    }

    @Test
    fun `mixed roles warn locally and fail strict checks like missing Gradle evidence`() {
        FunctionalFixtureSupport.copyCompileFixture(provider, "endpoint-handler-compile-sample")
        val config = provider.resolve("keel.yaml")
        val original = config.readText()
        config.writeText(original.replace("contract: contract", "contract: adapter"))
        val local = runner(provider, "keelPlan", "keelGenerate", "keelAgentSnapshot").build()
        assertTrue("modules.contract shares 'adapter' with adapter" in local.output, local.output)
        val diagnostics = provider.resolve("build/keel/agent/diagnostics.json").readText()
        assertTrue("Separate modules.contract" in diagnostics && "CreateBookingEndpoint" in diagnostics, diagnostics)
        fun strictFailure() = runner(provider, "keelPlan", "--check-contract-dependencies").buildAndFail().output
        val mixed = strictFailure()
        assertTrue("A separate contract module is required" in mixed, mixed)
        config.writeText(original.replace("contract: contract", "contract: not-in-settings"))
        val missing = strictFailure()
        assertTrue("No unique Gradle project" in missing, missing)
        config.writeText(original.substringBefore("  layout:") + "  layout: single-module\nmodel:" + original.substringAfter("model:"))
        val single = strictFailure()
        assertTrue("single-module project root" in single, single)
        config.writeText(original.replace("  contract: contract", ""))
        val missingRole = strictFailure()
        assertTrue("modules.contract required by" in missingRole, missingRole)
        val model = provider.resolve("model/_shared.model.yaml")
        model.writeText(model.readText().substringBefore("endpoints:"))
        val empty = runner(provider, "keelPlan", "--check-contract-dependencies").build()
        assertEquals(TaskOutcome.SUCCESS, empty.task(":keelPlan")?.outcome, empty.output)
    }
}
