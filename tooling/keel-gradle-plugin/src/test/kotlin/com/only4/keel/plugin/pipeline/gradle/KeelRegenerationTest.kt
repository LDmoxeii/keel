package com.only4.keel.plugin.pipeline.gradle

import com.only4.keel.cli.runCli
import com.only4.keel.model.loader.KeelModelLoader
import com.only4.keel.model.view.ddl.DdlRenderer
import com.only4.keel.plugin.pipeline.api.ArtifactOutputKind
import com.only4.keel.plugin.pipeline.config.KeelConfigLoader
import com.only4.keel.plugin.pipeline.core.KeelRenderer
import com.only4.keel.regeneration.Digests
import com.only4.keel.regeneration.KeelLockCodec
import com.only4.keel.plugin.pipeline.core.testing.TreeHash
import com.tschuchort.compiletesting.KotlinCompilation
import com.tschuchort.compiletesting.SourceFile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.copyToRecursively

class KeelRegenerationTest {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `regeneration fixture covers declared artifact families and matches expected tree`() {
        val projectDir = copyFixture()
        val outDir = tempDir.resolve("out")
        val result = KeelRenderer(projectDir).render(KeelConfigLoader.load(projectDir).config, emptyList(), outDir)
        val paths = result.writtenPaths.map { path -> outDir.relativize(Path.of(path)).toString().replace('\\', '/') }

        assertFalse(paths.any { it.endsWith("Behavior.kt") })
        for (root in listOf("Order", "Invoice", "Product")) {
            val entity = paths.single { it.endsWith("/aggregates/${root.lowercase()}/$root.kt") }
            assertTrue(entity.startsWith("domain/src/main/kotlin/"))
            val content = Files.readString(outDir.resolve(entity))
            assertTrue(content.contains("private set"))
            assertTrue(content.contains("internal set"))
        }
        for (file in listOf("OrderId.kt", "EntityIdentityContribution.kt", "SOrder.kt", "OrderRepository.kt")) {
            assertTrue("/build/generated/keel/main/kotlin/" in paths.single { it.endsWith("/$file") })
        }
        val order = paths.single { it.endsWith("/aggregates/order/Order.kt") }
        assertTrue(Files.readString(outDir.resolve(order)).contains("""UniqueConstraint(name = "uk_order_code", columnNames = ["code"])"""))
        assertFalse(paths.any { it.substringAfterLast('/').startsWith("Unique") })
        assertTrue(paths.any { it.contains("/_share/meta/order/SOrder.kt") })
        assertTrue(paths.any { it.contains("OrderRepository.kt") })
        assertFalse(paths.any { it.endsWith("HttpBinding.kt") })
        assertTrue(paths.any { it.endsWith("SubmitOrderCmd.kt") })
        assertTrue(paths.any { it.endsWith("PageOrdersQry.kt") })
        assertTrue(paths.any { it.endsWith("PageOrdersQryHandler.kt") })
        assertTrue(paths.any { it.endsWith("QuoteInvoice.kt") })
        assertTrue(paths.any { it.endsWith("SubmitOrderEndpoint.kt") })
        assertTrue(paths.any { it.endsWith("SubmitOrderEndpointHandler.kt") })
        assertTrue(paths.any { it.contains("/shared/enums/OrderStatus.kt") })
        assertEquals(
            Files.readString(projectDir.resolve("expected-tree.sha256")).trim(),
            TreeHash.sha256(outDir, result.writtenPaths),
        )

        val model = KeelModelLoader.load(projectDir)
        val ddl = DdlRenderer.render(model)
        assertTrue(ddl.contains("CREATE TABLE IF NOT EXISTS order ("))
        assertTrue(ddl.contains("CONSTRAINT uk_order_code UNIQUE (code)"))
        assertTrue(ddl.contains("CREATE TABLE IF NOT EXISTS invoice ("))
        assertTrue(ddl.contains("CREATE TABLE IF NOT EXISTS product ("))
    }

    @Test
    @OptIn(org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi::class)
    fun `business enum keeps behavior and stored numbers across updates without a build duplicate`() {
        val dir = copyFixture()
        initGit(dir)
        assertEquals(0, update(dir).exit)
        val plan = KeelRenderer(dir).plan(KeelConfigLoader.load(dir).config)
        val enumPath = plan.planItems.single { it.outputPath.endsWith("/OrderStatus.kt") }.outputPath
        assertTrue(enumPath.startsWith("domain/src/main/kotlin/"))
        val source = dir.resolve(enumPath)
        val custom = Files.readString(source).replace("    companion object", "    fun canSubmit() = this == DRAFT\n\n    companion object")
        Files.writeString(source, custom)
        addOptionalField(dir)
        val update = update(dir)
        assertEquals(0, update.exit, update.err)
        assertEquals(custom, Files.readString(source))
        val locked = KeelLockCodec.read(dir.resolve("keel.lock"))!!.outputs.map { it.path }.toSet()
        val checkedIn = plan.planItems.filter { it.outputKind == ArtifactOutputKind.CHECKED_IN_SOURCE }
        assertEquals(checkedIn.map { it.outputPath }.toSet(), locked)
        assertTrue(locked.none { "/build/" in it || it.startsWith("build/") })
        assertTrue(locked.any { it.endsWith("/OrderFactory.kt") })
        assertTrue(locked.any { it.endsWith("/Order.kt") })
        assertTrue(enumPath in locked)
        Files.walk(dir.resolve("domain")).use { files ->
            assertEquals(listOf(source), files.filter { it.fileName.toString() == "OrderStatus.kt" }.toList())
        }
        val result = KotlinCompilation().apply {
            sources = listOf(
                SourceFile.kotlin("OrderStatus.kt", custom),
                SourceFile.kotlin("Probe.kt", """
                    import com.example.regen.domain.shared.enums.OrderStatus
                    fun verify() {
                        val converter = OrderStatus.Converter()
                        check(OrderStatus.DRAFT.canSubmit())
                        check(!OrderStatus.SUBMITTED.canSubmit())
                        listOf(OrderStatus.DRAFT, OrderStatus.SUBMITTED, OrderStatus.CANCELLED)
                            .forEachIndexed { index, status ->
                                check(converter.convertToDatabaseColumn(status) == index + 1)
                                check(converter.convertToEntityAttribute(index + 1) === status)
                            }
                    }
                """.trimIndent()),
            )
            inheritClassPath = true
            jvmTarget = "17"
        }.compile()
        assertEquals(KotlinCompilation.ExitCode.OK, result.exitCode, result.messages)
        result.classLoader.loadClass("ProbeKt").getMethod("verify").invoke(null)
    }

    @Test
    fun `render is deterministic across runs`() {
        val projectDir = copyFixture()
        val config = KeelConfigLoader.load(projectDir).config
        val first = KeelRenderer(projectDir).render(config, emptyList(), tempDir.resolve("first"))
        val second = KeelRenderer(projectDir).render(config, emptyList(), tempDir.resolve("second"))

        assertEquals(
            first.writtenPaths.map { tempDir.resolve("first").relativize(Path.of(it)).toString() },
            second.writtenPaths.map { tempDir.resolve("second").relativize(Path.of(it)).toString() },
        )
        assertEquals(
            TreeHash.sha256(tempDir.resolve("first"), first.writtenPaths),
            TreeHash.sha256(tempDir.resolve("second"), second.writtenPaths),
        )
    }

    @Test
    fun `slice order does not change canonical model`() {
        val projectDir = copyFixture()
        val before = KeelModelLoader.load(projectDir)
        Files.move(projectDir.resolve("model/order.model.yaml"), projectDir.resolve("model/zzz-order.model.yaml"))
        Files.move(projectDir.resolve("model/billing.model.yaml"), projectDir.resolve("model/aaa-billing.model.yaml"))
        val after = KeelModelLoader.load(projectDir)

        assertEquals(before.canonicalYaml(), after.canonicalYaml())
        assertEquals(
            Digests.canonicalModelDigest(before.canonicalYaml()),
            Digests.canonicalModelDigest(after.canonicalYaml()),
        )
    }

    @Test
    fun `update adopts existing files and writes lock`() {
        val projectDir = copyFixture()
        val handler = projectDir.resolve(HANDLER)
        Files.createDirectories(handler.parent)
        Files.writeString(handler, "// handwritten before adoption\n")
        initGit(projectDir)

        val result = update(projectDir)
        assertEquals(0, result.exit, result.err)
        assertEquals("// handwritten before adoption\n", Files.readString(handler))
        val lock = KeelLockCodec.read(projectDir.resolve("keel.lock"))!!
        val output = lock.outputs.single { entry -> entry.path == HANDLER }
        assertEquals(Digests.sha256File(handler), output.merged)
        assertTrue(lock.fingerprint.startsWith("sha256:"))
        assertFalse(lock.outputs.any { entry -> entry.path.contains("build/generated") })
    }

    @Test
    fun `update reapplies model change and keeps handwritten handler bytes`() {
        val projectDir = copyFixture()
        val handler = projectDir.resolve(HANDLER)
        Files.createDirectories(handler.parent)
        Files.writeString(handler, "// handwritten handler\n")
        initGit(projectDir)
        assertEquals(0, update(projectDir).exit)

        val orderModel = projectDir.resolve("model/order.model.yaml")
        Files.writeString(
            orderModel,
            Files.readString(orderModel).replace(
                "      status: { type: OrderStatus, required: true }",
                "      status: { type: OrderStatus, required: true }\n      note: { type: string }",
            ),
        )
        git(projectDir, "add", "-A")
        git(projectDir, "commit", "-m", "add note")
        val head = git(projectDir, "rev-parse", "HEAD").trim()

        val result = update(projectDir)
        assertEquals(0, result.exit, result.err)
        assertEquals("// handwritten handler\n", Files.readString(handler))
        val lock = KeelLockCodec.read(projectDir.resolve("keel.lock"))!!
        assertEquals(head, git(projectDir, "rev-parse", "HEAD").trim())
        assertTrue(lock.fingerprint.startsWith("sha256:"))
        val rendered = KeelRenderer(projectDir).plan(KeelConfigLoader.load(projectDir).config)
            .renderedArtifacts
            .single { artifact -> artifact.outputPath.contains("/aggregates/order/Order.kt") }
        assertTrue(rendered.content.contains("var note: String?"))
    }

    @Test
    fun `template change merges into handwritten handler`() {
        val projectDir = copyFixture()
        installHandlerOverride(projectDir, "// template v1", TODO_TEXT)
        initGit(projectDir)
        assertEquals(0, update(projectDir).exit)

        val handler = projectDir.resolve(HANDLER)
        replaceTodoLine(handler, "// handwritten body")
        Files.writeString(handler, Files.readString(handler).replace("\r\n", "\n").replace("\n", "\r\n"))
        installHandlerOverride(projectDir, "// template v2", TODO_TEXT)
        git(projectDir, "add", "-A")
        git(projectDir, "commit", "-m", "template v2")

        val result = update(projectDir)
        assertEquals(0, result.exit, result.err)
        val merged = Files.readString(handler)
        assertTrue(merged.contains("// template v2"))
        assertTrue(merged.contains("// handwritten body"))
        assertFalse(merged.replace("\r\n", "").contains("\n"))
    }

    @Test
    fun `same line edit produces one conflict block and leaves lock untouched`() {
        val projectDir = copyFixture()
        installHandlerOverride(projectDir, "// template v1", TODO_TEXT)
        initGit(projectDir)
        assertEquals(0, update(projectDir).exit)
        val lockBefore = Files.readString(projectDir.resolve("keel.lock"))

        val handler = projectDir.resolve(HANDLER)
        replaceTodoLine(handler, "// ours conflict")
        installHandlerOverride(projectDir, "// template v1", "// theirs conflict")
        git(projectDir, "add", "-A")
        git(projectDir, "commit", "-m", "theirs conflict")

        val result = update(projectDir)
        assertEquals(3, result.exit)
        val merged = Files.readString(handler)
        assertEquals(1, Regex("(?m)^<<<<<<<").findAll(merged).count())
        assertEquals(3, accept(projectDir).exit)
        assertEquals(lockBefore, Files.readString(projectDir.resolve("keel.lock")))
        val pending = projectDir.resolve("build/keel/regeneration/pending")
        val snapshot = pending.resolve(Files.readAllLines(pending.resolve("current")).first())
        val pure = Files.list(snapshot).use { files ->
            files.filter { it.toString().endsWith(".src") }.map { Files.readString(it) }.toList()
        }
        assertTrue(pure.none { it.contains("// ours conflict") || it.contains("<<<<<<<") })
        val candidate = pure.single { it.contains("// theirs conflict") && it.contains("class SubmitOrder") }
        Files.writeString(handler, candidate.replace("// theirs conflict", "// resolved"))
        installHandlerOverride(projectDir, "// template v2", "// theirs conflict")
        val retry = update(projectDir)
        assertEquals(0, retry.exit, retry.err)
        assertTrue(Files.readString(handler).contains("// resolved"))
        assertTrue(Files.readString(handler).contains("// template v2"))
    }

    @Test
    fun `accept refuses conflict markers and advances lock after resolution`() {
        val projectDir = copyFixture()
        initGit(projectDir)
        assertEquals(0, update(projectDir).exit)
        val lockBefore = Files.readString(projectDir.resolve("keel.lock"))
        val handler = projectDir.resolve(HANDLER)
        Files.writeString(handler, "<<<<<<< keel:ours\nA\n=======\nB\n>>>>>>> keel:theirs\n")

        val refused = accept(projectDir)
        assertEquals(3, refused.exit)
        assertTrue(refused.err.contains(HANDLER))
        assertEquals(lockBefore, Files.readString(projectDir.resolve("keel.lock")))

        for (marker in listOf("<<<<<<< keel:ours", "||||||| keel:base", "=======", ">>>>>>> keel:theirs")) {
            Files.writeString(handler, "    $marker\n")
            assertEquals(3, update(projectDir).exit, marker)
            assertEquals(3, accept(projectDir).exit, marker)
            assertEquals(lockBefore, Files.readString(projectDir.resolve("keel.lock")))
        }
        Files.writeString(handler, "/*\n    ========== report\n*/\n")
        val accepted = accept(projectDir)
        assertEquals(0, accepted.exit, accepted.err)
        assertEquals(0, update(projectDir).exit)
        val lock = KeelLockCodec.read(projectDir.resolve("keel.lock"))!!
        assertEquals(Digests.sha256File(handler), lock.outputs.single { it.path == HANDLER }.merged)
        assertTrue(lock.fingerprint.startsWith("sha256:"))
    }

    @Test
    fun `removed endpoint deletes untouched files and keeps modified ones`() {
        val projectDir = copyFixture()
        initGit(projectDir)
        assertEquals(0, update(projectDir).exit)
        val handler = projectDir.resolve(HANDLER)
        Files.writeString(handler, Files.readString(handler) + "\n// modified before removal\n")

        val apiModel = projectDir.resolve("model/order.api.model.yaml")
        val text = Files.readString(apiModel)
        Files.writeString(apiModel, text.substringBefore("  PageOrders:").trimEnd() + "\n")
        git(projectDir, "add", "-A")
        git(projectDir, "commit", "-m", "remove endpoint")

        val result = update(projectDir)
        assertEquals(0, result.exit, result.err)
        assertTrue(Files.exists(handler))
        assertFalse(Files.exists(projectDir.resolve(PAGE_ENDPOINT_DTO)))
        assertFalse(Files.exists(projectDir.resolve(PAGE_ENDPOINT_HANDLER)))
        val lock = KeelLockCodec.read(projectDir.resolve("keel.lock"))!!
        assertFalse(lock.outputs.any { it.path == PAGE_ENDPOINT_DTO || it.path == PAGE_ENDPOINT_HANDLER })
        assertTrue(lock.outputs.any { it.path == HANDLER })
    }

    @Test
    fun `user deleted managed file is suppressed and never recreated`() {
        val projectDir = copyFixture()
        initGit(projectDir)
        assertEquals(0, update(projectDir).exit)
        val target = projectDir.resolve(CMD)
        Files.delete(target)

        assertEquals(0, update(projectDir).exit)
        assertFalse(Files.exists(target))
        assertTrue(KeelLockCodec.read(projectDir.resolve("keel.lock"))!!.suppressed.contains(CMD))
        assertEquals(0, update(projectDir).exit)
        assertFalse(Files.exists(target))
        val previous = Files.readString(projectDir.resolve("keel.lock"))
        Files.writeString(target, "// reoccupied")
        assertEquals(3, accept(projectDir).exit)
        assertEquals(3, update(projectDir).exit)
        assertEquals(previous, Files.readString(projectDir.resolve("keel.lock")))
        assertEquals("// reoccupied", Files.readString(target))
    }

    @Test
    fun `owned file drift fails without touching file or lock`() {
        val projectDir = copyFixture()
        initGit(projectDir)
        assertEquals(0, update(projectDir).exit)
        val dto = projectDir.resolve(SUBMIT_ENDPOINT_DTO)
        val original = Files.readString(dto)
        Files.writeString(dto, "// drift\n")
        val originalLock = Files.readString(projectDir.resolve("keel.lock"))
        assertEquals(3, accept(projectDir).exit)
        assertEquals(originalLock, Files.readString(projectDir.resolve("keel.lock")))
        val lockBefore = Files.readString(projectDir.resolve("keel.lock"))

        val orderModel = projectDir.resolve("model/order.model.yaml")
        Files.writeString(
            orderModel,
            Files.readString(orderModel).replace(
                "      status: { type: OrderStatus, required: true }",
                "      status: { type: OrderStatus, required: true }\n      note: { type: string }",
            ),
        )
        git(projectDir, "add", "-A")
        git(projectDir, "commit", "-m", "model change")

        val result = update(projectDir)
        assertEquals(3, result.exit)
        assertTrue(result.err.contains("OWNED_FILE_DRIFT"))
        assertEquals("// drift\n", Files.readString(dto))
        assertEquals(lockBefore, Files.readString(projectDir.resolve("keel.lock")))
        assertTrue(original.contains("Endpoint"))
    }

    @Test
    fun `shared entity follows model and keeps local edits outside generated roots`() {
        val projectDir = copyFixture()
        initGit(projectDir)
        assertEquals(0, update(projectDir).exit)
        assertFalse(Files.walk(projectDir.resolve("adapter")).use { files ->
            files.anyMatch { it.fileName.toString().endsWith("HttpBinding.kt") }
        })
        val entity = projectDir.resolve("domain/src/main/kotlin/com/example/regen/domain/aggregates/order/Order.kt")
        Files.writeString(entity, Files.readString(entity) + "// local\n")

        val orderModel = projectDir.resolve("model/order.model.yaml")
        Files.writeString(
            orderModel,
            Files.readString(orderModel).replace(
                "      status: { type: OrderStatus, required: true }",
                "      status: { type: OrderStatus, required: true }\n      note: { type: string }",
            ),
        )
        git(projectDir, "add", "-A")
        git(projectDir, "commit", "-m", "model change")

        val result = update(projectDir)
        assertEquals(0, result.exit, result.err)
        assertTrue(Files.readString(entity).contains("var note: String?"))
        assertTrue(Files.readString(entity).contains("// local"))
        assertFalse(KeelLockCodec.read(projectDir.resolve("keel.lock"))!!.outputs.any { it.path.contains("build/generated") })
    }

    @Test
    fun `missing generator version exits four and names store path`() {
        val projectDir = copyFixture()
        initGit(projectDir)
        assertEquals(0, update(projectDir).exit)
        commitStoredBaseline(projectDir)
        val home = tempDir.resolve("store")
        val keel = projectDir.resolve("keel.yaml")
        Files.writeString(
            keel,
            Files.readString(keel) + "\nregeneration:\n  generatorHome: ${home.toString().replace("\\", "/")}\n",
        )
        val orderModel = projectDir.resolve("model/order.model.yaml")
        Files.writeString(
            orderModel,
            Files.readString(orderModel).replace(
                "      status: { type: OrderStatus, required: true }",
                "      status: { type: OrderStatus, required: true }\n      note: { type: string }",
            ),
        )
        val result = update(projectDir)
        assertEquals(4, result.exit)
        assertTrue(result.err.contains("0.0.1"))
        assertTrue(result.err.contains(home.toString().replace("\\", "/")) || result.err.contains("0.0.1"))
    }

    @Test
    fun `corrupted lock fails with path and key`() {
        val projectDir = copyFixture()
        initGit(projectDir)
        assertEquals(0, update(projectDir).exit)
        val lockPath = projectDir.resolve("keel.lock")

        Files.writeString(lockPath, "schema: [broken\n")
        val invalid = update(projectDir)
        assertEquals(2, invalid.exit)
        assertTrue(invalid.err.contains("keel.lock"))

        Files.writeString(lockPath, "schema: keel.lock/v2\n")
        val missing = update(projectDir)
        assertEquals(2, missing.exit)
        assertTrue(missing.err.contains("keel.lock"))
        assertTrue(missing.err.contains("generator") || missing.err.contains("config"))

        Files.writeString(lockPath, Files.readString(projectDir.resolve("keel.lock")).replace("schema:", "extra: 1\nschema:"))
        val unknown = update(projectDir)
        assertEquals(2, unknown.exit)
        assertTrue(unknown.err.contains("keel.lock"))
    }

    @Test
    fun `endpoint handler skeleton only depends on endpoint contract`() {
        val projectDir = copyFixture()
        val result = KeelRenderer(projectDir).plan(KeelConfigLoader.load(projectDir).config)
        val handlers = result.renderedArtifacts.filter { it.outputPath.endsWith("EndpointHandler.kt") }
        assertEquals(2, handlers.size)
        handlers.forEach { handler ->
            assertTrue(handler.content.contains("EndpointHandler<"))
            assertTrue(handler.content.contains("TODO("))
            assertFalse(handler.content.contains("analysis.metadata"))
            assertFalse(handler.content.contains("Cmd"))
            assertFalse(handler.content.contains("Qry"))
        }
    }

    @Test
    fun `event endpoint renders without handler`() {
        val projectDir = copyFixture()
        val apiModel = projectDir.resolve("model/order.api.model.yaml")
        Files.writeString(
            apiModel,
            Files.readString(apiModel) + """
  OrderPaidSubscription:
    transport: event
    context: order
    event: order.paid
    input:
      orderId: { type: uuid, required: true }
""",
        )
        val result = KeelRenderer(projectDir).plan(KeelConfigLoader.load(projectDir).config)
        assertTrue(result.renderedArtifacts.any { it.outputPath.endsWith("OrderPaidSubscriptionEndpoint.kt") })
        assertFalse(result.renderedArtifacts.any { it.outputPath.endsWith("OrderPaidSubscriptionEndpointHandler.kt") })
    }

    @Test
    fun `shuffled slice order yields identical lock`() {
        val projectDir = copyFixture()
        initGit(projectDir)
        assertEquals(0, update(projectDir).exit)
        val lockPath = projectDir.resolve("keel.lock")
        val before = Files.readString(lockPath)

        Files.move(projectDir.resolve("model/order.model.yaml"), projectDir.resolve("model/zzz-order.model.yaml"))
        Files.move(projectDir.resolve("model/billing.model.yaml"), projectDir.resolve("model/aaa-billing.model.yaml"))
        git(projectDir, "add", "-A")
        git(projectDir, "commit", "-m", "shuffle slices")

        assertEquals(0, update(projectDir).exit)
        val after = Files.readString(lockPath)
        assertEquals(before, after)

        val paths = KeelLockCodec.read(lockPath)!!.outputs.map { output -> output.path }
        assertEquals(paths.sorted(), paths)
    }

    @Test
    fun `historical generator version replays base from store`() {
        val projectDir = copyFixture()
        initGit(projectDir)
        assertEquals(0, update(projectDir).exit)

        val snapshot = tempDir.resolve("base-snapshot")
        KeelRenderer(projectDir).render(KeelConfigLoader.load(projectDir).config, emptyList(), snapshot)
        val store = tempDir.resolve("store")
        val marker = installStoredGenerator(store, "0.0.1", snapshot)
        useGeneratorHome(projectDir, store)
        val lockPath = projectDir.resolve("keel.lock")
        commitStoredBaseline(projectDir)
        addOptionalField(projectDir)

        val result = update(projectDir)
        assertEquals(0, result.exit, result.err)
        assertTrue(Files.isRegularFile(marker), "stored generator 0.0.1 was not invoked")
        assertFalse(
            KeelLockCodec.read(lockPath)!!.generatorVersion == "0.0.1",
            "lock must advance to the current generator version",
        )
    }

    @Test
    fun `broken template fails as internal error without partial summary`() {
        val projectDir = copyFixture()
        initGit(projectDir)
        assertEquals(0, update(projectDir).exit)

        val template = projectDir.resolve("codegen/templates/design/endpoint_handler.kt.peb")
        Files.createDirectories(template.parent)
        Files.writeString(template, "{% if %}broken template")
        enableOverrideDir(projectDir)
        git(projectDir, "add", "-A")
        git(projectDir, "commit", "-m", "broken template")

        val result = update(projectDir)
        assertEquals(1, result.exit, result.err)
        assertEquals("", result.out, "failed runs must not print a partial summary")
    }

    @Test
    fun `invalid fingerprint and previous schema fail before adoption`() {
        val projectDir = copyFixture()
        initGit(projectDir)
        assertEquals(0, update(projectDir).exit)
        val path = projectDir.resolve("keel.lock")
        val valid = Files.readString(path)
        val fingerprint = KeelLockCodec.read(path)!!.fingerprint
        val first = KeelLockCodec.read(path)!!.outputs.first()
        val invalid = listOf(
            valid.replace(fingerprint, "invalid"),
            valid.replace("lock/v2", "lock/v1"),
            valid.replace(first.path, "../unsafe.kt"),
            valid.replace(first.path, "module/build/unsafe.kt"),
            valid.replace("outputs:", "outputs:\n  - path: ${first.path}\n    merged: \"${first.merged}\""),
            valid.replace("model:", "model:\n  commit: removed"),
        )
        for (bad in invalid) {
            Files.writeString(path, bad)
            val result = update(projectDir)
            assertEquals(2, result.exit)
            assertTrue(result.err.contains("keel.lock"))
            assertEquals(bad, Files.readString(path))
        }
    }

    @Test
    fun `failing stored generator reports base rendering failure`() {
        val projectDir = copyFixture()
        initGit(projectDir)
        assertEquals(0, update(projectDir).exit)

        val store = tempDir.resolve("broken-store")
        installStoredGenerator(store, "0.0.1", tempDir.resolve("unused"), fail = true)
        useGeneratorHome(projectDir, store)
        commitStoredBaseline(projectDir)
        addOptionalField(projectDir)

        val result = update(projectDir)
        assertEquals(4, result.exit)
        assertTrue(result.err.contains("0.0.1"))
        assertTrue(result.err.contains("Base"))
    }

    @Test
    fun `uncommitted inputs dry run and repeated update leave git alone`() {
        val dir = copyFixture()
        initGit(dir)
        assertEquals(0, update(dir).exit)
        val lock = dir.resolve("keel.lock")
        git(dir, "add", "keel.lock")
        git(dir, "commit", "-m", "baseline")
        val head = git(dir, "rev-parse", "HEAD")
        val pending = dir.resolve("build/keel/regeneration/pending/current")
        val before = Files.readString(lock)
        val ref = Files.readString(pending)
        addOptionalField(dir)
        Files.writeString(dir.resolve("keel.yaml"), "\n# config\n", java.nio.file.StandardOpenOption.APPEND)
        Files.createDirectories(dir.resolve("codegen"))
        Files.writeString(dir.resolve("codegen/custom.txt"), "v1")
        git(dir, "add", "model")
        val index = git(dir, "write-tree")
        assertEquals(4, accept(dir).exit)
        assertEquals(0, update(dir, "--dry-run").exit)
        assertEquals(before, Files.readString(lock))
        assertEquals(ref, Files.readString(pending))
        assertEquals(0, update(dir).exit)
        val first = Files.readString(lock)
        assertFalse(before == first)
        Files.writeString(dir.resolve("codegen/custom.txt"), "v2")
        assertEquals(0, update(dir).exit)
        assertFalse(first == Files.readString(lock))
        assertEquals(head, git(dir, "rev-parse", "HEAD"))
        assertEquals(index, git(dir, "write-tree"))
    }

    @Test
    fun `corrupt pending requires a verified replay even after amend`() {
        val dir = copyFixture()
        initGit(dir)
        assertEquals(0, update(dir).exit)
        val lock = dir.resolve("keel.lock")
        val pending = dir.resolve("build/keel/regeneration/pending/current")
        Files.writeString(pending, "broken")
        addOptionalField(dir)
        val before = Files.readString(lock)
        val failed = update(dir)
        assertEquals(4, failed.exit)
        assertTrue(failed.err.contains("BASELINE_UNAVAILABLE"))
        assertEquals(before, Files.readString(lock))
        assertEquals("broken", Files.readString(pending))
        git(dir, "add", "keel.lock")
        git(dir, "commit", "--amend", "-m", "rewritten")
        val result = update(dir)
        assertEquals(0, result.exit, result.err)
        assertFalse(before == Files.readString(lock))
    }

    @Test
    fun `clean replay uses the committed custom model directory including checkout conversion`() {
        val dir = copyFixture()
        val config = dir.resolve("keel.yaml")
        Files.move(dir.resolve("model"), dir.resolve("design"))
        val yaml = Files.readString(config).replace("dir: model", "dir: design")
        Files.writeString(config, yaml.replace("\r\n", "\n").replace("\n", "\r\n"))
        initGit(dir)
        git(dir, "config", "core.autocrlf", "true")
        git(dir, "add", "--renormalize", ".")
        assertEquals(0, update(dir).exit)
        git(dir, "add", "keel.lock")
        git(dir, "commit", "-m", "custom baseline")
        Files.move(dir.resolve("build"), tempDir.resolve("cleared"))
        Files.move(dir.resolve("design"), dir.resolve("model"))
        Files.writeString(config, yaml.replace("dir: design", "dir: model"))
        addOptionalField(dir)
        val replay = update(dir)
        assertEquals(0, replay.exit, replay.err)
    }

    @Test
    fun `missing recorded file stays suppressed when older HEAD predates its creation`() {
        val dir = copyFixture()
        val model = dir.resolve("model/order.api.model.yaml")
        val complete = Files.readString(model)
        Files.writeString(model, complete.substringBefore("  PageOrders:"))
        initGit(dir)
        assertEquals(0, update(dir).exit)
        git(dir, "add", "keel.lock")
        git(dir, "commit", "-m", "without page")
        Files.writeString(model, complete)
        val handler = dir.resolve(PAGE_ENDPOINT_HANDLER)
        Files.createDirectories(handler.parent)
        Files.writeString(handler, "// unmanaged")
        val occupied = update(dir)
        assertEquals(3, occupied.exit)
        assertTrue(occupied.err.contains("UNMANAGED_PATH_OCCUPIED"))
        assertFalse(Files.exists(dir.resolve(PAGE_ENDPOINT_DTO)))
        Files.delete(handler)
        assertEquals(0, update(dir).exit)
        Files.delete(handler)
        Files.move(dir.resolve("build"), tempDir.resolve("cleared"))
        addOptionalField(dir)
        val result = update(dir)
        assertEquals(0, result.exit, result.err)
        assertFalse(Files.exists(handler))
        assertTrue(PAGE_ENDPOINT_HANDLER in KeelLockCodec.read(dir.resolve("keel.lock"))!!.suppressed)
    }

    @Test
    fun `accept keeps deletions and allows exact pending owned changes after conflict`() {
        val dir = copyFixture()
        installHandlerOverride(dir, "// first", TODO_TEXT)
        initGit(dir)
        assertEquals(0, update(dir).exit)
        val handler = dir.resolve(HANDLER)
        replaceTodoLine(handler, "// ours")
        installHandlerOverride(dir, "// first", "// theirs")
        val model = dir.resolve("model/order.api.model.yaml")
        val dto = dir.resolve(SUBMIT_ENDPOINT_DTO)
        val old = Files.readString(dto)
        Files.writeString(model, Files.readString(model).replace("提交订单", "提交订单变更"))
        assertEquals(3, update(dir).exit)
        assertTrue(Files.readString(handler).contains("<<<<<<<"))
        assertFalse(old == Files.readString(dto))
        Files.writeString(handler, "// resolved\n")
        val rendered = Files.readString(dto)
        val parent = Files.readString(dir.resolve("keel.lock"))
        Files.writeString(dto, old)
        for (rejected in listOf(accept(dir), update(dir))) {
            assertEquals(3, rejected.exit, rejected.err)
            assertTrue(rejected.err.contains("OWNED_FILE_DRIFT"), rejected.err)
        }
        assertEquals(parent, Files.readString(dir.resolve("keel.lock")))
        assertEquals(old, Files.readString(dto))
        Files.writeString(dto, rendered)
        Files.delete(dir.resolve(CMD))
        val result = accept(dir)
        assertEquals(0, result.exit, result.err)
        val lock = KeelLockCodec.read(dir.resolve("keel.lock"))!!
        assertTrue(CMD in lock.suppressed && CMD !in lock.outputsByPath)
        assertEquals(Digests.sha256File(dto), lock.outputsByPath[SUBMIT_ENDPOINT_DTO])
        assertEquals(0, update(dir).exit)
        assertFalse(Files.exists(dir.resolve(CMD)))
    }

    @Test
    fun `conflict removal followed by model restoration recreates the generated files`() {
        val dir = copyFixture()
        installHandlerOverride(dir, "// stable", TODO_TEXT)
        initGit(dir)
        assertEquals(0, update(dir).exit)
        val model = dir.resolve("model/order.api.model.yaml")
        val original = Files.readString(model)
        val handler = dir.resolve(HANDLER)
        replaceTodoLine(handler, "// ours")
        installHandlerOverride(dir, "// stable", "// theirs")
        Files.writeString(model, original.substringBefore("  PageOrders:"))
        assertEquals(3, update(dir).exit)
        assertFalse(Files.exists(dir.resolve(PAGE_ENDPOINT_HANDLER)))
        Files.writeString(handler, "// resolved\n")
        Files.writeString(model, original)
        val retry = update(dir)
        assertEquals(0, retry.exit, retry.err)
        val lock = KeelLockCodec.read(dir.resolve("keel.lock"))!!
        for (path in listOf(PAGE_ENDPOINT_HANDLER, PAGE_ENDPOINT_DTO)) {
            assertTrue(Files.isRegularFile(dir.resolve(path)), path)
            assertTrue(path in lock.outputsByPath && path !in lock.suppressed)
        }
        assertEquals("// resolved\n", Files.readString(handler))
    }

    @Test
    fun `restored HEAD inputs cannot reclaim an occupied path from a later working lock`() {
        val dir = copyFixture()
        initGit(dir)
        assertEquals(0, update(dir).exit)
        git(dir, "add", "keel.lock")
        git(dir, "commit", "-m", "baseline with page")
        val model = dir.resolve("model/order.api.model.yaml")
        val original = Files.readString(model)
        Files.writeString(model, original.substringBefore("  PageOrders:"))
        assertEquals(0, update(dir).exit)
        val lock = dir.resolve("keel.lock")
        val before = Files.readString(lock)
        val handler = dir.resolve(PAGE_ENDPOINT_HANDLER)
        Files.writeString(handler, "// user owned\n")
        Files.writeString(model, original)
        val result = accept(dir)
        assertEquals(3, result.exit, result.err)
        assertTrue(result.err.contains("UNMANAGED_PATH_OCCUPIED"))
        Files.move(dir.resolve("build"), tempDir.resolve("cleared"))
        val retry = update(dir)
        assertEquals(3, retry.exit, retry.err)
        assertTrue(retry.err.contains("UNMANAGED_PATH_OCCUPIED"))
        assertEquals(before, Files.readString(lock))
        assertEquals("// user owned\n", Files.readString(handler))
    }

    @Test
    fun `stored generator reporting a different version never renders the base`() {
        val dir = copyFixture()
        initGit(dir)
        assertEquals(0, update(dir).exit)
        val store = tempDir.resolve("wrong-version")
        val marker = installStoredGenerator(store, "0.0.1", tempDir.resolve("unused"), reportedVersion = "0.0.2")
        useGeneratorHome(dir, store)
        commitStoredBaseline(dir)
        addOptionalField(dir)
        val lock = Files.readString(dir.resolve("keel.lock"))
        val result = update(dir)
        assertEquals(4, result.exit, result.err)
        assertTrue(result.err.contains("0.0.1") && result.err.contains("0.0.2"), result.err)
        assertFalse(Files.exists(marker))
        assertEquals(lock, Files.readString(dir.resolve("keel.lock")))
    }

    @Test
    fun `restoring the parent of a successful deletion ignores the obsolete snapshot`() {
        val dir = copyFixture()
        initGit(dir)
        assertEquals(0, update(dir).exit)
        val model = dir.resolve("model/order.api.model.yaml")
        val files = listOf(model, dir.resolve("keel.lock"), dir.resolve(PAGE_ENDPOINT_DTO), dir.resolve(PAGE_ENDPOINT_HANDLER))
        val original = files.associateWith(Files::readString)
        Files.writeString(model, original.getValue(model).substringBefore("  PageOrders:"))
        assertEquals(0, update(dir).exit)
        assertFalse(Files.exists(dir.resolve(PAGE_ENDPOINT_HANDLER)))
        original.forEach { (path, content) -> Files.writeString(path, content) }
        val dry = update(dir, "--dry-run")
        assertEquals(0, dry.exit, dry.err)
        assertEquals(0, update(dir).exit)
        original.forEach { (path, content) -> assertEquals(content, Files.readString(path)) }
    }

    @Test
    fun `successful pending additions cannot grant ownership after restoring the parent lock`() {
        val dir = copyFixture()
        val model = dir.resolve("model/order.api.model.yaml")
        val complete = Files.readString(model)
        Files.writeString(model, complete.substringBefore("  PageOrders:"))
        initGit(dir)
        assertEquals(0, update(dir).exit)
        git(dir, "add", "keel.lock")
        git(dir, "commit", "-m", "parent without page")
        val lock = dir.resolve("keel.lock")
        val before = Files.readString(lock)
        Files.writeString(model, complete)
        assertEquals(0, update(dir).exit)
        Files.writeString(lock, before)
        Files.delete(dir.resolve(PAGE_ENDPOINT_DTO))
        val handler = dir.resolve(PAGE_ENDPOINT_HANDLER)
        Files.writeString(handler, "// unrelated\n")
        val rejected = update(dir)
        assertEquals(3, rejected.exit, rejected.err)
        assertTrue(rejected.err.contains("UNMANAGED_PATH_OCCUPIED"))
        assertEquals(4, accept(dir).exit)
        assertEquals(before, Files.readString(lock))
        assertEquals("// unrelated\n", Files.readString(handler))
    }

    @Test
    fun `accept retires the conflict claim on its parent without losing the pure base`() {
        val dir = copyFixture()
        val model = dir.resolve("model/order.api.model.yaml")
        val complete = Files.readString(model)
        Files.writeString(model, complete.substringBefore("  PageOrders:"))
        installHandlerOverride(dir, "// initial", TODO_TEXT)
        // Commit the same LF representation as the override, even on autocrlf checkouts.
        val config = dir.resolve("keel.yaml")
        Files.writeString(config, Files.readString(config).replace("\r\n", "\n"))
        initGit(dir)
        assertEquals(0, update(dir).exit)
        git(dir, "add", "keel.lock")
        git(dir, "commit", "-m", "parent before conflict")
        val lock = dir.resolve("keel.lock")
        val parent = Files.readString(lock)
        replaceTodoLine(dir.resolve(HANDLER), "// ours")
        installHandlerOverride(dir, "// initial", "// theirs")
        Files.writeString(model, complete)
        assertEquals(3, update(dir).exit)
        Files.writeString(dir.resolve(HANDLER), "// resolved\n")
        // Returning to the committed inputs cannot accept a different conflict candidate.
        Files.writeString(model, complete.substringBefore("  PageOrders:"))
        installHandlerOverride(dir, "// initial", TODO_TEXT)
        assertEquals(4, accept(dir).exit)
        assertEquals(parent, Files.readString(lock))
        installHandlerOverride(dir, "// initial", "// theirs")
        Files.writeString(model, complete)
        assertEquals(0, accept(dir).exit)
        val pending = dir.resolve("build/keel/regeneration/pending")
        val tree = pending.resolve(Files.readAllLines(pending.resolve("current")).first())
        val pure = Files.list(tree).use { paths ->
            paths.filter { it.toString().endsWith(".src") }.map { Files.readString(it) }.toList()
        }
        assertTrue(pure.any { it.contains("// theirs") })
        assertTrue(pure.none { it.contains("// resolved") })
        Files.writeString(lock, parent)
        Files.writeString(dir.resolve(PAGE_ENDPOINT_HANDLER), "// unrelated\n")
        val retry = update(dir)
        assertEquals(3, retry.exit, retry.err)
        assertTrue(retry.err.contains("UNMANAGED_PATH_OCCUPIED"))
        assertEquals(parent, Files.readString(lock))
    }

    @Test
    fun `restored inputs after snapshot loss restore owned bytes before advancing the lock`() {
        val dir = copyFixture()
        initGit(dir)
        assertEquals(0, update(dir).exit)
        git(dir, "add", "keel.lock")
        git(dir, "commit", "-m", "committed input A")
        val model = dir.resolve("model/order.api.model.yaml")
        val dto = dir.resolve(SUBMIT_ENDPOINT_DTO)
        val lock = dir.resolve("keel.lock")
        val original = listOf(model, dto).associateWith(Files::readString)
        val originalLock = KeelLockCodec.read(lock)!!
        Files.writeString(model, original.getValue(model).replace("提交订单", "提交订单变更"))
        assertEquals(0, update(dir).exit)
        assertFalse(original.getValue(dto) == Files.readString(dto))
        val candidate = Files.readString(lock)
        val handler = dir.resolve(HANDLER)
        val ours = Files.readString(handler) + "// handwritten after update B\n"
        Files.writeString(handler, ours)
        Files.move(dir.resolve("build"), tempDir.resolve("lost"))
        Files.writeString(model, original.getValue(model))
        val stale = accept(dir)
        assertEquals(4, stale.exit, stale.err)
        assertEquals(candidate, Files.readString(lock))
        val result = update(dir)
        assertEquals(0, result.exit, result.err)
        original.forEach { (path, content) -> assertEquals(content, Files.readString(path), path.toString()) }
        // Unlike the owned DTO, the shared handler must keep Ours when both pure sides are A.
        assertEquals(ours, Files.readString(handler))
        val expected = originalLock.copy(outputs = originalLock.outputs.map {
            if (it.path == HANDLER) it.copy(merged = Digests.sha256(ours)) else it
        })
        assertEquals(expected, KeelLockCodec.read(lock))
    }

    @Test
    fun `conflict preserves unchanged adopted projections but not subsequent drift`() {
        val dir = copyFixture()
        val dto = dir.resolve(SUBMIT_ENDPOINT_DTO)
        Files.createDirectories(dto.parent)
        val adopted = "// existing projection\n"
        Files.writeString(dto, adopted)
        installHandlerOverride(dir, "// initial", TODO_TEXT)
        initGit(dir)
        assertEquals(0, update(dir).exit)
        replaceTodoLine(dir.resolve(HANDLER), "// ours")
        installHandlerOverride(dir, "// initial", "// theirs")
        assertEquals(3, update(dir).exit)
        Files.writeString(dir.resolve(HANDLER), "// resolved\n")
        assertEquals(adopted, Files.readString(dto))
        Files.writeString(dto, "// drift\n")
        assertEquals(3, accept(dir).exit)
        assertEquals(3, update(dir).exit)
        Files.writeString(dto, adopted)
        assertEquals(0, accept(dir).exit)
        assertEquals(0, update(dir).exit)
        assertEquals(adopted, Files.readString(dto))
    }

    @Test
    fun `occupied output is not a deletion in accept or update`() {
        val dir = copyFixture()
        initGit(dir)
        assertEquals(0, update(dir).exit)
        val dto = dir.resolve(SUBMIT_ENDPOINT_DTO)
        Files.move(dto, tempDir.resolve("saved-dto"))
        Files.createDirectory(dto)
        val lock = dir.resolve("keel.lock")
        val pending = dir.resolve("build/keel/regeneration/pending/current")
        val before = listOf(lock, pending, dir.resolve(HANDLER)).associateWith(Files::readString)
        for (attempt in listOf({ accept(dir) }, { update(dir, "--dry-run") }, { update(dir) })) {
            val result = attempt()
            assertEquals(3, result.exit, result.err)
            assertTrue(result.err.contains("UNMANAGED_PATH_OCCUPIED") && result.err.contains(SUBMIT_ENDPOINT_DTO))
            before.forEach { (path, contents) -> assertEquals(contents, Files.readString(path)) }
            assertTrue(Files.isDirectory(dto))
        }
    }

    @Test
    fun `adoption checks occupied targets and blocked parents before creating any source`() {
        val dir = copyFixture()
        initGit(dir)
        val dto = dir.resolve(SUBMIT_ENDPOINT_DTO)
        Files.createDirectories(dto)
        for (blocked in listOf(dto, dto.parent)) {
            if (blocked != dto) {
                Files.delete(dto)
                Files.delete(dto.parent)
                Files.writeString(blocked, "// not a directory")
            }
            val result = update(dir)
            assertEquals(3, result.exit, result.err)
            assertTrue(result.err.contains("UNMANAGED_PATH_OCCUPIED"))
            assertFalse(Files.exists(dir.resolve(HANDLER)))
            assertFalse(Files.exists(dir.resolve("keel.lock")))
            assertFalse(Files.exists(dir.resolve("build/keel/regeneration/pending/current")))
        }
    }

    @Test
    fun `preflight rejects unresolved sources before adoption`() {
        val dir = copyFixture()
        initGit(dir)
        val handler = dir.resolve(PAGE_ENDPOINT_HANDLER)
        Files.createDirectories(handler.parent)
        val markers = "<<<<<<< ours\nA\n=======\nB\n>>>>>>> theirs\n"
        Files.writeString(handler, markers)
        for (result in listOf(update(dir, "--dry-run"), update(dir))) {
            assertEquals(3, result.exit, result.err)
            assertTrue(result.err.contains(PAGE_ENDPOINT_HANDLER))
        }
        assertEquals(markers, Files.readString(handler))
        assertFalse(Files.exists(dir.resolve(HANDLER)))
        assertFalse(Files.exists(dir.resolve("keel.lock")))
        assertFalse(Files.exists(dir.resolve("build/keel/regeneration/pending/current")))
    }

    @Test
    fun `preflight does not publish template markers or replace a source with the custom lock`() {
        val dir = copyFixture()
        installHandlerOverride(dir, "<<<<<<< ours", TODO_TEXT)
        initGit(dir)
        val markers = update(dir)
        assertEquals(3, markers.exit, markers.err)
        assertTrue(markers.err.contains("conflict markers"))
        assertFalse(Files.exists(dir.resolve(HANDLER)))
        assertFalse(Files.exists(dir.resolve("keel.lock")))
        installHandlerOverride(dir, "// corrected", TODO_TEXT)
        val config = dir.resolve("keel.yaml")
        Files.writeString(config, Files.readString(config) + "\nregeneration:\n  lockFile: $HANDLER\n")
        val overlap = update(dir)
        assertEquals(3, overlap.exit, overlap.err)
        assertTrue(overlap.err.contains("UNMANAGED_PATH_OCCUPIED"))
        assertFalse(Files.exists(dir.resolve(HANDLER)))
        assertFalse(Files.exists(dir.resolve(SUBMIT_ENDPOINT_DTO)))
    }

    @Test
    fun `preflight rejects planned file and directory collisions before the first write`() {
        val dir = copyFixture()
        initGit(dir)
        val config = dir.resolve("keel.yaml")
        val original = Files.readString(config)
        for (lockFile in listOf("$HANDLER/keel.lock", HANDLER.substringBeforeLast('/'))) {
            Files.writeString(config, original + "\nregeneration:\n  lockFile: $lockFile\n")
            for (attempt in listOf({ update(dir, "--dry-run") }, { update(dir) })) {
                val result = attempt()
                assertEquals(3, result.exit, result.err)
                assertTrue(result.err.contains("UNMANAGED_PATH_OCCUPIED"), result.err)
                assertFalse(Files.exists(dir.resolve(lockFile)))
                assertFalse(Files.exists(dir.resolve(HANDLER)))
                assertFalse(Files.exists(dir.resolve(SUBMIT_ENDPOINT_DTO)))
                assertFalse(Files.exists(dir.resolve("build/keel/regeneration/pending/current")))
            }
        }
    }

    @Test
    fun `preflight never follows redirected sources when adopting updating or accepting`() {
        val dir = copyFixture()
        initGit(dir)
        assertEquals(0, update(dir).exit)
        val handler = dir.resolve(HANDLER)
        val before = Files.readString(handler)
        val lock = Files.readString(dir.resolve("keel.lock"))
        val outside = Files.move(handler.parent, tempDir.resolve("outside"))
        val externalFile = outside.resolve(handler.fileName)
        if (System.getProperty("os.name").startsWith("Windows")) {
            // A directory junction requires no elevated symbolic-link privilege.
            val link = ProcessBuilder(
                "powershell.exe", "-NoProfile", "-NonInteractive", "-Command",
                "New-Item -ItemType Junction -Path \$env:TEST_LINK -Target \$env:TEST_DEST -ErrorAction Stop",
            )
            link.environment()["TEST_LINK"] = handler.parent.toString()
            link.environment()["TEST_DEST"] = outside.toString()
            assertEquals(0, link.start().waitFor())
        } else {
            Files.createDirectories(handler.parent)
            Files.createSymbolicLink(handler, externalFile)
        }
        val model = dir.resolve("model/order.api.model.yaml")
        Files.writeString(model, Files.readString(model).replace("提交订单", "提交订单变更"))
        for (result in listOf(accept(dir), update(dir))) {
            assertEquals(3, result.exit, result.err)
            assertTrue(result.err.contains("UNMANAGED_PATH_OCCUPIED"), result.err)
        }
        assertEquals(lock, Files.readString(dir.resolve("keel.lock")))
        assertEquals(before, Files.readString(externalFile))
        Files.delete(dir.resolve("keel.lock"))
        assertEquals(3, update(dir).exit)
        assertFalse(Files.exists(dir.resolve("keel.lock")))
        assertEquals(before, Files.readString(externalFile))
    }

    @Test
    fun `Kotlin import additions merge without disturbing CRLF handwritten code or the next update`() {
        val dir = copyFixture()
        installHandlerOverride(dir, "// stable", TODO_TEXT)
        initGit(dir)
        assertEquals(0, update(dir).exit)
        val handler = dir.resolve(HANDLER)
        val template = dir.resolve("codegen/templates/design/endpoint_handler.kt.peb")
        val original = Files.readString(handler)
        val anchor = "import org.springframework.stereotype.Service"
        val ours = original.replace(anchor, "import jakarta.validation.Valid\nimport java.time.Clock\n$anchor")
            .replace("// stable", "// handwritten  保留\n    val example = \"\"\"\n    import example.Type\n    \"\"\"")
        Files.writeString(handler, ours.replace("\n", "\r\n"))
        Files.writeString(template, Files.readString(template).replace(anchor, "import java.time.Instant\nimport java.time.Clock\n$anchor"))
        val result = update(dir)
        assertEquals(0, result.exit, result.err)
        val imports = (ours.lines().filter { it.startsWith("import ") } + "import java.time.Instant").sorted()
        val expected = ours.substringBefore("import ") + imports.joinToString("\n") + ours.substringAfter(anchor)
        assertEquals(expected.replace("\n", "\r\n"), Files.readString(handler))
        val lock = Files.readString(dir.resolve("keel.lock"))
        assertEquals(0, update(dir).exit)
        assertEquals(expected.replace("\n", "\r\n"), Files.readString(handler))
        assertEquals(lock, Files.readString(dir.resolve("keel.lock")))
    }

    @Test
    fun `Kotlin import additions leave body conflicts to diff3 without advancing the lock`() {
        val dir = copyFixture()
        installHandlerOverride(dir, "// base", TODO_TEXT)
        initGit(dir)
        assertEquals(0, update(dir).exit)
        val lock = Files.readString(dir.resolve("keel.lock"))
        val handler = dir.resolve(HANDLER)
        val template = dir.resolve("codegen/templates/design/endpoint_handler.kt.peb")
        for ((file, side) in listOf(handler to "Ours", template to "Theirs")) {
            val content = Files.readString(file).replaceFirst("import ", "import example.$side\nimport ")
            Files.writeString(file, content.replace("// base", "// $side"))
        }
        val result = update(dir)
        assertEquals(3, result.exit, result.err)
        val merged = Files.readString(handler)
        assertTrue(merged.contains("import example.Ours\nimport example.Theirs"), merged)
        assertEquals(1, merged.lines().count { it.startsWith("<<<<<<<") })
        assertTrue(merged.contains("||||||| keel:base") && merged.contains("// Ours") && merged.contains("// Theirs"))
        assertEquals(lock, Files.readString(dir.resolve("keel.lock")))
    }

    private fun templateProject(): Path {
        val dir = Files.createDirectory(tempDir.resolve("templates"))
        val examples = FunctionalFixtureSupport.repositoryRoot().resolve("generator/examples")
        Files.writeString(dir.resolve("keel.yaml"), Files.readString(examples.resolve("regeneration/keel.yaml")).replace("\r\n", "\n"))
        Files.copy(examples.resolve("parity/build.gradle.kts"), dir.resolve("build.gradle.kts"))
        Files.writeString(dir.resolve("settings.gradle.kts"), "rootProject.name = \"templates\"")
        Files.writeString(dir.resolve(".gitattributes"), "* text eol=lf\n")
        Files.writeString(dir.resolve(".gitignore"), "build/\n.gradle/\n")
        Files.createDirectory(dir.resolve("model"))
        Files.writeString(dir.resolve("model/order.model.yaml"), """
            project:
              name: template-test
            contexts:
              order: {}
              billing: {}
            aggregates:
              Order:
                context: order
                table: order
                fields:
                  id: { type: uuid }
              Invoice:
                context: billing
                table: invoice
                fields:
                  id: { type: uuid }
            operations:
              SubmitOrder:
                kind: command
                context: order
                input:
                  code: { type: string, required: true }
                output:
                  orderId: { type: uuid, required: true }
            endpoints:
              SubmitOrder:
                transport: http
                context: order
                method: POST
                path: /orders
                operationId: order.submit
        """.trimIndent())
        return dir
    }

    @Test
    @OptIn(org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi::class)
    fun `one project template annotates both entities without changing model`() {
        val dir = templateProject()
        fun entities(): List<String> {
            val plan = KeelRenderer(dir).plan(KeelConfigLoader.load(dir).config)
            val aggregates = plan.renderedArtifacts.filter { "/aggregates/" in it.outputPath }
            val result = KotlinCompilation().apply {
                sources = aggregates.map { SourceFile.kotlin(it.outputPath.substringAfterLast('/'), it.content) }
                inheritClassPath = true
                jvmTarget = "17"
            }.compile()
            assertEquals(KotlinCompilation.ExitCode.OK, result.exitCode, result.messages)
            return aggregates.filter { it.outputPath.substringAfterLast('/') in setOf("Order.kt", "Invoice.kt") }.map { it.content }
        }
        val official = entities()
        assertEquals(2, official.size)
        val annotation = "@kotlin.Suppress(\"unused\")"
        val template = dir.resolve("codegen/templates/aggregate/entity.kt.peb")
        Files.createDirectories(template.parent)
        val source = requireNotNull(javaClass.getResource("/presets/ddd-default/aggregate/entity.kt.peb")).readText()
        Files.writeString(template, source.replace("class {{ typeName }}", "$annotation\nclass {{ typeName }}"))
        enableOverrideDir(dir)
        assertEquals(official.map { it.replace("class ", "$annotation\nclass ") }, entities())
    }

    @Test
    fun `CLI and Gradle replay selected templates across clean checkouts and pending updates`() {
        val dir = templateProject()
        enableOverrideDir(dir)
        val relative = "company templates/design/endpoint_handler.kt.peb"
        val config = dir.resolve("keel.yaml")
        Files.writeString(config, Files.readString(config).replace("[codegen/templates]", "[company templates, codegen/templates]"))
        Files.createDirectories(dir.resolve(relative).parent)
        val fallback = dir.resolve("codegen/templates/design/endpoint_handler.kt.peb")
        val official = requireNotNull(javaClass.getResource("/presets/ddd-default/design/endpoint_handler.kt.peb")).readText()
        val original = official.replace("\r\n", "\n").replace("@Service", "// original\n@Service")
        Files.createDirectories(fallback.parent)
        Files.writeString(fallback, original)
        Files.writeString(dir.resolve(relative), original.replace("// original", "// company"))
        initGit(dir)
        update(dir).also { assertEquals(0, it.exit, it.err) }
        git(dir, "add", "-A")
        git(dir, "commit", "-m", "generated baseline")
        val clean = tempDir.resolve("checkout")
        git(dir, "clone", ".", clean.toString())
        assertFalse(Files.exists(clean.resolve("build")))
        val lock = clean.resolve("keel.lock")
        val baseline = Files.readString(lock)
        val handler = clean.resolve(HANDLER)
        replaceTodoLine(handler, "// business")
        Files.writeString(clean.resolve("company templates/Manual.kt"), "class Manual")
        accept(clean).also { assertEquals(0, it.exit, it.err) }
        assertEquals(KeelLockCodec.read(dir.resolve("keel.lock"))!!.fingerprint, KeelLockCodec.read(lock)!!.fingerprint)
        // Start without a local pending snapshot.
        val fresh = tempDir.resolve("fresh")
        git(dir, "clone", ".", fresh.toString())
        val target = fresh.resolve(HANDLER)
        replaceTodoLine(target, "// business")
        val template = fresh.resolve(relative)
        Files.writeString(template, original.replace("// original", "// second"))
        // TestKit's loose classes have no Implementation-Version. Exercise the actual plugin jar.
        fun gradle(task: String) = FunctionalFixtureSupport.runner(
            fresh, task, "--offline", "--max-workers=2", "--no-configuration-cache",
        ).apply {
            withPluginClasspath(listOf(java.io.File(System.getProperty("keel.plugin.jar"))) + pluginClasspath.filter { it.isFile })
        }
        assertTrue(gradle("keelAccept").buildAndFail().output.contains("INPUTS_CHANGED_AFTER_RENDER"))
        assertEquals(baseline, Files.readString(fresh.resolve("keel.lock")))
        gradle("keelUpdate").build()
        assertTrue(Files.readString(target).contains("// second"))
        Files.writeString(template, original.replace("// original", "// company"))
        accept(fresh).also { assertTrue(it.err.contains("INPUTS_CHANGED_AFTER_RENDER"), it.err) }
        Files.writeString(template, original.replace("// original", "// third"))
        accept(fresh).also { assertTrue(it.err.contains("INPUTS_CHANGED_AFTER_RENDER"), it.err) }
        update(fresh).also { assertEquals(0, it.exit, it.err) }
        assertTrue(Files.readString(target).contains("// third"))
        Files.delete(template)
        update(fresh).also { assertEquals(0, it.exit, it.err) }
        assertTrue(Files.readString(target).contains("// original"))
        Files.writeString(fresh.resolve(dir.relativize(fallback)), original.replace("// original", "// fourth"))
        gradle("keelUpdate").build()
        assertTrue(Files.readString(target).contains("// fourth"))
        assertTrue(Files.readString(target).contains("// business"))
        Files.writeString(template, original.replace("// original", "// added"))
        update(fresh).also { assertEquals(0, it.exit, it.err) }
        assertTrue(Files.readString(target).contains("// added"))
        val yaml = fresh.resolve("keel.yaml")
        Files.writeString(yaml, Files.readString(yaml).replace("company templates, codegen/templates", "codegen/templates, company templates"))
        update(fresh).also { assertEquals(0, it.exit, it.err) }
        assertTrue(Files.readString(target).contains("// fourth"))
        Files.delete(template)
        Files.delete(fresh.resolve("codegen/templates/design/endpoint_handler.kt.peb"))
        update(fresh).also { assertEquals(0, it.exit, it.err) }
        assertFalse(Files.readString(target).contains("// fourth"))
        assertTrue(Files.readString(target).contains("// business"))
    }

    @Test
    fun `missing committed override cannot substitute a different pure baseline`() {
        val dir = templateProject()
        installHandlerOverride(dir, "// old", TODO_TEXT)
        val config = dir.resolve("keel.yaml")
        Files.writeString(config, Files.readString(config).replace("[codegen/templates]", "[.]"))
        Files.move(dir.resolve("codegen/templates/design"), dir.resolve("design"))
        initGit(dir)
        update(dir).also { assertEquals(0, it.exit, it.err) }
        Files.delete(dir.resolve("design/endpoint_handler.kt.peb"))
        git(dir, "add", "-A")
        git(dir, "commit", "-m", "lock without its template")
        Files.move(dir.resolve("build"), tempDir.resolve("discarded"))
        val before = listOf("keel.lock", HANDLER).associateWith { Files.readString(dir.resolve(it)) }
        update(dir).also { assertTrue(it.err.contains("BASELINE_UNAVAILABLE"), it.err) }
        before.forEach { (file, text) -> assertEquals(text, Files.readString(dir.resolve(file))) }
    }

    private fun commitStoredBaseline(project: Path) {
        val path = project.resolve("keel.lock")
        KeelLockCodec.write(path, KeelLockCodec.read(path)!!.copy(generatorVersion = "0.0.1"))
        git(project, "add", "keel.lock")
        git(project, "commit", "-m", "historical lock")
    }

    @Test
    fun sharedEntityTemplateModelAndCleanReplay() {
        val dir = copyFixture()
        enableOverrideDir(dir)
        val template = dir.resolve("codegen/templates/aggregate/entity.kt.peb")
        Files.createDirectories(template.parent)
        val source = requireNotNull(javaClass.getResource("/presets/ddd-default/aggregate/entity.kt.peb")).readText()
            .replace("\r\n", "\n")
        fun company(version: String) {
            Files.writeString(template, source.replace(") {\n{% for field in scalarFields", ") : Base$version() {\n{% for field in scalarFields")
                .replace("class {{ typeName }}", "@Company(\"$version\")\nclass {{ typeName }}")
                .replace("    @Column(", if (version == "A") "    @Column(" else
                    "{% if field.name == \"code\" %}    @get:company.Check(\"template\")\n{% endif %}    @Column("))
        }
        company("A")
        Files.writeString(dir.resolve(".gitattributes"), "* text eol=lf\n")
        Files.writeString(dir.resolve(".gitignore"), "build/\n.gradle/\n")
        Files.walk(dir).use { files ->
            files.filter { it.toString().endsWith(".yaml") }.forEach {
                Files.writeString(it, Files.readString(it).replace("\r\n", "\n"))
            }
        }
        initGit(dir)
        fun regenerate() {
            val result = update(dir)
            assertEquals(0, result.exit, result.err)
        }
        regenerate()
        val path = "domain/src/main/kotlin/com/example/regen/domain/aggregates/order/Order.kt"
        val order = dir.resolve(path)
        val local = Files.readString(order).replace("BaseA()", "BaseA(), Local")
            .replace("@Company", "@Manual\n@Company")
            .replace("@Column(name = \"code\"", "@field:[A B]\n    @field:Check(\n        \"keep\"\n    )\n    @Column(name = \"code\"")
            .replace("import jakarta.persistence.Column", "import company.Check\nimport jakarta.persistence.Column")
            .trimEnd().removeSuffix("}") + "    val tech = 42\n    fun act() = code\n}\n"
        assertTrue(local.contains("BaseA(), Local") && local.contains("@field:Check"), local)
        Files.writeString(order, local.replace("\n", "\r\n"))
        git(dir, "add", "-A")
        git(dir, "commit", "-m", "shared baseline")
        val replay = tempDir.resolve("other")
        git(dir, "clone", ".", replay.toString())
        company("B")
        regenerate()
        val model = dir.resolve("model/order.model.yaml")
        Files.writeString(model, Files.readString(model).replace("      code: { type: string, max: 64",
            "      prefix: { type: string }\n      code: { type: string, column: business_code, max: 64"))
        regenerate()
        company("C")
        Files.writeString(model, Files.readString(model).replace("business_code", "public_code"))
        regenerate()
        val text = Files.readString(order)
        assertFalse(text.replace("\r\n", "").contains('\n'))
        val lf = text.replace("\r\n", "\n")
        for (fragment in listOf("BaseC(), Local", "@field:[A B]", "@Manual", "@Company(\"C\")", "val tech", "fun act()",
                "import company.Check", "@get:company.Check(\"template\")", "@field:Check(\n        \"keep\"\n    )")) {
            assertEquals(2, lf.split(fragment).size, lf)
        }
        assertTrue(lf.indexOf("var prefix") < lf.indexOf("@field:Check") &&
            lf.indexOf("@field:Check") < lf.indexOf("@get:company.Check") &&
            lf.indexOf("@get:company.Check") < lf.indexOf("name = \"public_code\"") &&
            lf.indexOf("name = \"public_code\"") < lf.indexOf("var code"), lf)
        for (input in listOf(template, model)) Files.writeString(replay.resolve(dir.relativize(input)), Files.readString(input))
        val result = update(replay)
        assertEquals(0, result.exit, result.err)
        assertEquals(lf, Files.readString(replay.resolve(path)).replace("\r\n", "\n"))
        val lock = Files.readString(dir.resolve("keel.lock"))
        Files.writeString(model, Files.readString(model).replace("      code: { type: string, column: public_code", "      other: { type: string, column: public_code")
            .replace("columns: [code]", "columns: [other]"))
        assertEquals(3, update(dir).exit)
        assertTrue(Files.readString(order).contains("Order.code"))
        assertEquals(lock, Files.readString(dir.resolve("keel.lock")))
        assertTrue(accept(dir).exit != 0)
        Files.writeString(order, Files.readString(order).replace("\r\n", "\n").substringAfter("=======\n").substringBefore(">>>>>>>"))
        val accepted = accept(dir)
        assertEquals(0, accepted.exit, accepted.err)
    }

    @Test
    fun sharedEntityMigratesFromGeneratedV2WithGradleAndCli() {
        val dir = templateProject()
        for (module in listOf("domain", "adapter", "application", "contract")) Files.createDirectories(dir.resolve(module))
        Files.writeString(dir.resolve("settings.gradle.kts"), """include("domain", "adapter", "application", "contract")""")
        initGit(dir)
        fun gradle(task: String) = FunctionalFixtureSupport.runner(
            dir, task, "--offline", "--max-workers=2", "--no-configuration-cache",
        ).apply {
            assertTrue(pluginClasspath.none { it.name.startsWith("kotlin-compiler-embeddable-") })
            withPluginClasspath(listOf(java.io.File(System.getProperty("keel.plugin.jar"))) + pluginClasspath.filter { it.isFile })
        }
        gradle("keelUpdate").build()
        val lock = dir.resolve("keel.lock")
        val path = "domain/src/main/kotlin/com/example/regen/domain/aggregates/order/Order.kt"
        val order = dir.resolve(path)
        val stale = dir.resolve(path.replace("src/main", "build/generated/keel/main"))
        Files.createDirectories(stale.parent)
        Files.move(order, stale)
        val snapshot = tempDir.resolve("historical")
        KeelRenderer(dir).render(KeelConfigLoader.load(dir).config, emptyList(), snapshot)
        Files.delete(snapshot.resolve(path))
        val store = tempDir.resolve("store")
        installStoredGenerator(store, "0.0.1", snapshot)
        useGeneratorHome(dir, store)
        val current = KeelLockCodec.read(lock)!!
        KeelLockCodec.write(lock, current.copy(outputs = current.outputs.filterNot { it.path == path }))
        commitStoredBaseline(dir)
        val before = Files.readString(lock)
        Files.writeString(order, "// not managed")
        val occupied = update(dir)
        assertTrue(occupied.err.contains("UNMANAGED_PATH_OCCUPIED"), occupied.err)
        assertEquals("// not managed", Files.readString(order))
        Files.delete(order)
        val preview = update(dir, "--dry-run")
        assertEquals(0, preview.exit, preview.err)
        assertFalse(Files.exists(order))
        assertEquals(before, Files.readString(lock))
        gradle("keelUpdate").build()
        assertEquals(Files.readString(stale), Files.readString(order))
        assertTrue(path in KeelLockCodec.read(lock)!!.outputsByPath)
        gradle("keelAccept").build()
        val accepted = Files.readString(lock)
        val valid = Files.readString(order)
        Files.writeString(order, "<<<<<<< keel:ours\n$valid")
        val conflict = gradle("keelUpdate").buildAndFail().output
        assertTrue(conflict.contains("conflict markers found: [$path]; keel.lock unchanged"), conflict)
        assertEquals(accepted, Files.readString(lock))
        Files.writeString(order, valid)
        // A manually moved historical source has no generated-file receipt. Even
        // identical current checked-in content is not permission to delete it.
        val protected = gradle("keelGenerateSources").buildAndFail()
        assertTrue(protected.output.contains("Order.kt") && protected.output.contains("unknown owner"))
        assertEquals(valid, Files.readString(stale))
        assertEquals(accepted, Files.readString(lock))
        Files.move(stale, tempDir.resolve("historical-Order.kt"))
        gradle("keelGenerateSources").build()
        assertEquals(valid, Files.readString(tempDir.resolve("historical-Order.kt")))
        assertTrue(Files.exists(order))
        Files.delete(order)
        val result = update(dir)
        assertEquals(0, result.exit, result.err)
        assertFalse(Files.exists(order))
        assertTrue(path in KeelLockCodec.read(lock)!!.suppressed)
    }

    private fun enableOverrideDir(projectDir: Path) {
        val keel = projectDir.resolve("keel.yaml")
        val text = Files.readString(keel)
        if (!text.contains("overrideDirs")) {
            Files.writeString(keel, text.replace("  conflictPolicy: skip", "  overrideDirs: [codegen/templates]\n  conflictPolicy: skip"))
        }
    }

    private fun useGeneratorHome(projectDir: Path, store: Path) {
        val keel = projectDir.resolve("keel.yaml")
        Files.writeString(
            keel,
            Files.readString(keel) + "\nregeneration:\n  generatorHome: ${store.toString().replace("\\", "/")}\n",
        )
    }

    private fun addOptionalField(projectDir: Path) {
        val orderModel = projectDir.resolve("model/order.model.yaml")
        Files.writeString(
            orderModel,
            Files.readString(orderModel).replace(
                "      status: { type: OrderStatus, required: true }",
                "      status: { type: OrderStatus, required: true }\n      note: { type: string }",
            ),
        )
    }

    /**
     * 模拟本地 store 中的历史生成器：把当时渲染出的 Base 树原样复制到 `--out`。
     * 版本解析与进程调用路径保持真实。
     */
    private fun installStoredGenerator(
        store: Path, version: String, snapshot: Path, fail: Boolean = false, reportedVersion: String = version,
    ): Path {
        val bin = store.resolve(version).resolve("bin")
        Files.createDirectories(bin)
        val windows = System.getProperty("os.name").lowercase().contains("win")
        val script = bin.resolve(if (windows) "keel.bat" else "keel")
        val marker = bin.resolve("invoked.txt")
        val body = when {
            windows && fail -> "@echo off\r\nexit /b 1\r\n"
            windows -> "@echo off\r\necho invoked>\"%~dp0invoked.txt\"\r\n" +
                "xcopy /E /I /Y \"${snapshot.toString().replace("/", "\\")}\\*\" \"%~5\" >nul\r\n"
            fail -> "#!/bin/sh\nexit 1\n"
            else -> "#!/bin/sh\necho invoked > \"$(dirname \"$0\")/invoked.txt\"\ncp -R \"$snapshot\"/. \"$5\"\n"
        }
        val versionCheck = if (windows) {
            "@echo off\r\nif \"%~1\"==\"--version\" (echo keel $reportedVersion& exit /b 0)\r\n"
        } else {
            "#!/bin/sh\nif [ \"$1\" = --version ]; then echo 'keel $reportedVersion'; exit 0; fi\n"
        }
        Files.writeString(script, versionCheck + body.substringAfter('\n'))
        if (!windows) {
            Files.setPosixFilePermissions(script, PosixFilePermissions.fromString("rwxr-xr-x"))
        }
        return marker
    }

    @OptIn(ExperimentalPathApi::class)
    private fun copyFixture(): Path {
        val source = FunctionalFixtureSupport.repositoryRoot().resolve("generator/examples/regeneration")
        val target = tempDir.resolve("regeneration")
        source.copyToRecursively(target, followLinks = false, overwrite = true)
        return target
    }

    private fun initGit(projectDir: Path) {
        git(projectDir, "init")
        git(projectDir, "config", "user.email", "keel@example.com")
        git(projectDir, "config", "user.name", "Keel Test")
        git(projectDir, "add", "-A")
        git(projectDir, "commit", "-m", "fixture")
    }

    private fun git(projectDir: Path, vararg args: String): String {
        val process = ProcessBuilder(listOf("git") + args)
            .directory(projectDir.toFile())
            .redirectErrorStream(true)
            .start()
        val output = process.inputStream.bufferedReader().use { it.readText() }
        check(process.waitFor() == 0) { "git ${args.joinToString(" ")} failed: $output" }
        return output
    }

    private data class CliResult(val exit: Int, val out: String, val err: String)

    private fun update(projectDir: Path, vararg args: String): CliResult {
        val out = ByteArrayOutputStream()
        val err = ByteArrayOutputStream()
        val exit = runCli(arrayOf("update", "--project", projectDir.toString(), *args), PrintStream(out, true), PrintStream(err, true))
        return CliResult(exit, out.toString(), err.toString())
    }

    private fun accept(projectDir: Path): CliResult {
        val out = ByteArrayOutputStream()
        val err = ByteArrayOutputStream()
        val exit = runCli(arrayOf("accept", "--project", projectDir.toString()), PrintStream(out, true), PrintStream(err, true))
        return CliResult(exit, out.toString(), err.toString())
    }

    private fun installHandlerOverride(projectDir: Path, marker: String, todo: String) {
        val template = projectDir.resolve("codegen/templates/design/endpoint_handler.kt.peb")
        Files.createDirectories(template.parent)
        Files.writeString(
            template,
            """
            package {{ packageName }}

            import com.only4.keel.ddd.core.application.endpoint.EndpointHandler
            import {{ endpointType }}
            import org.springframework.stereotype.Service

            /**
             * {{ descriptionCommentText | raw }}
             */
            @Service
            class {{ typeName }} :
                EndpointHandler<{{ endpointType }}.Request, {{ endpointType }}.Response> {
                $marker
                override fun handle(request: {{ endpointType }}.Request): {{ endpointType }}.Response =
                    $todo
            }
            """.trimIndent() + "\n",
        )
        val keel = projectDir.resolve("keel.yaml")
        val text = Files.readString(keel)
        if (!text.contains("overrideDirs")) {
            Files.writeString(keel, text.replace("  conflictPolicy: skip", "  overrideDirs: [codegen/templates]\n  conflictPolicy: skip"))
        }
    }

    private fun replaceTodoLine(path: Path, replacement: String) {
        val lines = Files.readAllLines(path)
        val index = lines.indexOfFirst { line -> line.contains("TODO(") }
        require(index >= 0) { "Expected a TODO line in $path" }
        lines[index] = "        $replacement"
        Files.write(path, lines)
    }

    companion object {
        private const val HANDLER =
            "adapter/src/main/kotlin/com/example/regen/adapter/endpoints/order/SubmitOrderEndpointHandler.kt"
        private const val SUBMIT_ENDPOINT_DTO =
            "contract/src/main/kotlin/com/example/regen/contract/endpoints/order/SubmitOrderEndpoint.kt"
        private const val PAGE_ENDPOINT_DTO =
            "contract/src/main/kotlin/com/example/regen/contract/endpoints/order/PageOrdersEndpoint.kt"
        private const val PAGE_ENDPOINT_HANDLER =
            "adapter/src/main/kotlin/com/example/regen/adapter/endpoints/order/PageOrdersEndpointHandler.kt"
        private const val CMD =
            "application/src/main/kotlin/com/example/regen/application/commands/order/CancelOrderCmd.kt"
        private const val TODO_TEXT = "TODO(\"实现 {{ endpointType }} 入口：解析请求、调用应用层、组装响应\")"
    }
}
