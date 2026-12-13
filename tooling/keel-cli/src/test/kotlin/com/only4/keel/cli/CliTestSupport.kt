package com.only4.keel.cli

import com.only4.keel.plugin.pipeline.core.testing.TreeHash
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.copyToRecursively
import kotlin.io.path.readText
import kotlin.io.path.writeText

object CliTestSupport {
    val parityFixture: Path = Path.of(
        requireNotNull(System.getProperty("keel.parity.fixture")) {
            "keel.parity.fixture system property is required"
        }
    ).toAbsolutePath().normalize()

    @OptIn(ExperimentalPathApi::class)
    fun copyParityFixture(targetDir: Path): Path {
        parityFixture.copyToRecursively(targetDir, followLinks = false, overwrite = true)
        return targetDir
    }

    fun enableTemplateOverride(projectDir: Path) {
        val configFile = projectDir.resolve("keel.yaml")
        val content = configFile.readText()
        configFile.writeText(
            content.replace(
                "  conflictPolicy: skip",
                "  overrideDirs: [codegen/templates]\n  conflictPolicy: skip",
            )
        )
    }

    fun run(vararg args: String): CliRun {
        val out = ByteArrayOutputStream()
        val err = ByteArrayOutputStream()
        val exit = PrintStream(out, true, Charsets.UTF_8).use { outStream ->
            PrintStream(err, true, Charsets.UTF_8).use { errStream ->
                runCli(arrayOf(*args), outStream, errStream)
            }
        }
        return CliRun(
            exit = exit,
            stdout = out.toString(Charsets.UTF_8),
            stderr = err.toString(Charsets.UTF_8),
        )
    }

    fun fileCount(root: Path): Int =
        Files.walk(root).use { paths -> paths.filter(Files::isRegularFile).count().toInt() }

    /** parity 模型没有聚合，单独核对 CLI 的空 DDL，其余产物与 Gradle 共用基线。 */
    fun parityHash(root: Path): String {
        val schema = root.resolve("build/keel/views/schema.sql")
        org.junit.jupiter.api.Assertions.assertEquals("\n", schema.readText())
        return treeHash(root, schema)
    }

    fun treeHash(root: Path, exclude: Path? = null): String {
        val files = Files.walk(root).use { paths ->
            paths.filter { it != exclude && Files.isRegularFile(it) }.map { it.toString() }.toList()
        }
        return TreeHash.sha256(root, files)
    }

    fun createPluginJar(path: Path, vararg providerClassNames: String) {
        val serviceEntry =
            "META-INF/services/com.only4.keel.plugin.pipeline.api.PipelineExtensionProvider"
        java.util.jar.JarOutputStream(Files.newOutputStream(path)).use { jar ->
            jar.putNextEntry(java.util.jar.JarEntry(serviceEntry))
            jar.write(providerClassNames.joinToString("\n", postfix = "\n").toByteArray(Charsets.UTF_8))
            jar.closeEntry()
        }
    }
}

data class CliRun(
    val exit: Int,
    val stdout: String,
    val stderr: String,
)
