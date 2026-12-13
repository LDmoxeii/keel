package com.only4.keel.cli

import com.only4.keel.analyzer.verification.VerificationDrift
import com.only4.keel.analyzer.verification.compareVerificationDeclarations

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.only4.keel.plugin.codeanalysis.compiler.StructuralVerificationCompilerPlugin
import com.only4.keel.plugin.pipeline.api.ArtifactOwnership
import com.only4.keel.plugin.pipeline.api.RenderedArtifact
import com.only4.keel.regeneration.KeelPreconditionException
import com.only4.keel.regeneration.contractDifference
import org.jetbrains.kotlin.cli.common.ExitCode
import org.jetbrains.kotlin.cli.jvm.K2JVMCompiler
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import kotlin.io.path.invariantSeparatorsPathString

private val snapshotJson = ObjectMapper()

internal fun compareVerificationIr(
    project: Path,
    expected: Map<String, RenderedArtifact>,
    verbose: Boolean,
    err: PrintStream,
    entities: Set<String> = emptySet(),
    endpoints: Set<String> = emptySet(),
): List<VerificationDrift> {
    if (expected.isEmpty()) return emptyList()
    val scratch = Files.createTempDirectory("keel-verify-")
    try {
        val checkout = VerificationCheckout(scratch.resolve("checkout")).copyBuild(project)
        val plugin = Path.of(StructuralVerificationCompilerPlugin::class.java.protectionDomain.codeSource.location.toURI())
        check(Files.isRegularFile(plugin)) { "Keel verification compiler plugin must be loaded from its JAR: $plugin" }
        val init = scratch.resolve("keel-verify.init.gradle")
        checkNotNull(StructuralVerificationCompilerPlugin::class.java.getResourceAsStream("/keel-verify.init.gradle")) {
            "Missing Keel verification Gradle init script"
        }.use { Files.copy(it, init) }
        snapshotJson.writeValue(scratch.resolve("managed.json").toFile(), expected.keys.sorted())
        runVerificationGradle(checkout, scratch, init, plugin, verbose, err)

        val seen = mutableSetOf<String>()
        val drift = mutableListOf<VerificationDrift>()
        Files.newDirectoryStream(scratch, "module-*.json").use { modules ->
            for (moduleFile in modules.sorted()) {
                val module = snapshotJson.readTree(moduleFile.toFile())
                val sourcePaths = module.path("sources").map(JsonNode::asText)
                seen += sourcePaths
                val actual = readVerificationIr(Path.of(module.path("snapshot").asText()), checkout)
                val baseline = scratch.resolve(moduleFile.fileName.toString().removeSuffix(".json"))
                val baselineSources = Files.createDirectories(baseline.resolve("sources"))
                val sources = sourcePaths.map { relative ->
                    val rendered = baselineSources.resolve(relative)
                    Files.createDirectories(rendered.parent)
                    Files.writeString(rendered, expected.getValue(relative).content)
                    rendered
                }
                val baselineOutput = baseline.resolve("expected.json")
                val args = listOf(
                    "-no-stdlib", "-no-reflect",
                    "-jvm-target", module.path("target").asText(),
                    "-classpath", module.path("classpath").map(JsonNode::asText).joinToString(File.pathSeparator),
                    "-Xfriend-paths=${module.required("mainClasses").asText()}",
                    "-d", baseline.resolve("classes").toString(),
                    "-Xplugin=$plugin",
                ) + StructuralVerificationCompilerPlugin.arguments(baselineOutput) + sources.map(Path::toString)
                val diagnostics = ByteArrayOutputStream()
                val result = PrintStream(diagnostics, true, Charsets.UTF_8).use { K2JVMCompiler().exec(it, *args.toTypedArray()) }
                val message = diagnostics.toString(Charsets.UTF_8)
                if (verbose && message.isNotBlank()) err.print(message)
                check(result == ExitCode.OK) { "Kotlin compilation of model declarations failed:\n$message" }
                val wanted = readVerificationIr(baselineOutput, baselineSources)
                sourcePaths.forEach { path ->
                    val artifact = expected.getValue(path)
                    if (artifact.ownership == ArtifactOwnership.ANNOTATED) {
                        contractDifference(artifact.content, Files.readString(checkout.resolve(path)), path in endpoints, verify = true)
                            ?.let { drift += VerificationDrift(path, it.line, "signature-mismatch", it.expected, it.actual) }
                    }
                    drift += compareVerificationDeclarations(
                        path, expected.getValue(path).ownership,
                        wanted[path].orEmpty(), actual[path].orEmpty(), path in entities,
                    )
                }
            }
        }
        val uncompiled = expected.keys - seen
        check(uncompiled.isEmpty()) {
            "Model-managed Kotlin files are not inputs of a Gradle main Kotlin compilation: ${uncompiled.sorted().joinToString()}"
        }
        return drift
    } finally {
        scratch.toFile().deleteRecursively()
    }
}

private fun runVerificationGradle(
    checkout: Path,
    scratch: Path,
    init: Path,
    plugin: Path,
    verbose: Boolean,
    err: PrintStream,
) {
    val windows = File.separatorChar == '\\'
    val wrapper = checkout.resolve(if (windows) "gradlew.bat" else "gradlew")
    if (!Files.isRegularFile(wrapper)) {
        throw KeelPreconditionException("keel verify requires a Gradle wrapper in the target project")
    }
    val launcher = if (windows) listOf("cmd.exe", "/d", "/c", "gradlew.bat") else listOf("sh", "gradlew")
    val args = launcher + listOf(
        "--console=plain",
        "--no-configuration-cache",
        "--init-script", init.toString(),
        "-Dkeel.verify.scratch=$scratch",
        "-Dkeel.verify.compilerPlugin=$plugin",
        "-Dkeel.verify.pluginId=${StructuralVerificationCompilerPlugin.ID}",
        "-Dkeel.verify.outputOption=${StructuralVerificationCompilerPlugin.OUTPUT_OPTION}",
        "-Pkotlin.incremental=false",
        "keelExtractVerificationIr",
    )
    val log = scratch.resolve("gradle.log")
    val status = ProcessBuilder(args).directory(checkout.toFile()).redirectErrorStream(true).redirectOutput(log.toFile())
        .start().waitFor()
    if (verbose || status != 0) {
        Files.newBufferedReader(log).useLines { lines -> lines.forEach(err::println) }
    }
    check(status == 0) { "Kotlin compilation of project declarations failed (Gradle exit $status)" }
}

private class VerificationCheckout(private val root: Path) {
    private val copied = mutableSetOf<Path>()
    private val ignoredDirectories = setOf(".git", ".gradle", ".kotlin", ".idea", ".worktrees", "build")
    // Settings are read for relocation, never for verification's Kotlin declaration comparison.
    private val literalBuild = Regex("""\bincludeBuild\s*\(?\s*(['"])([^'"\r\n]+)\1""")

    fun copyBuild(project: Path): Path {
        val source = project.toAbsolutePath().normalize()
        val volume = source.root.toString().replace(Regex("""[^A-Za-z0-9]"""), "_")
        val target = root.resolve(volume.ifEmpty { "_" }).resolve(source.root.relativize(source))
        if (!copied.add(source)) return target
        Files.walkFileTree(source, object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
                if (dir != source && dir.fileName.toString() in ignoredDirectories &&
                    source.relativize(dir).none { it.toString() == "src" }
                ) return FileVisitResult.SKIP_SUBTREE
                Files.createDirectories(target.resolve(source.relativize(dir)))
                return FileVisitResult.CONTINUE
            }

            override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                if (file.fileName.toString() != ".git" && Files.isRegularFile(file) && !Files.isSymbolicLink(file)) {
                    Files.copy(file, target.resolve(source.relativize(file)))
                }
                return FileVisitResult.CONTINUE
            }
        })
        for (name in listOf("settings.gradle.kts", "settings.gradle")) {
            val settings = target.resolve(name)
            if (!Files.isRegularFile(settings)) continue
            val original = Files.readString(settings)
            val relocated = literalBuild.replace(original) { match ->
                val path = match.groupValues[2]
                val included = source.resolve(path)
                if (!Files.isDirectory(included)) return@replace match.value
                val destination = copyBuild(included)
                val quote = match.groupValues[1]
                match.value.substringBefore(quote) + quote +
                    target.relativize(destination).invariantSeparatorsPathString + quote
            }
            if (relocated != original) Files.writeString(settings, relocated)
        }
        return target
    }
}

private fun readVerificationIr(file: Path, root: Path): Map<String, List<JsonNode>> {
    val canonicalRoot = root.toRealPath()
    return snapshotJson.readTree(file.toFile()).required("declarations").groupBy { declaration ->
        canonicalRoot.relativize(Path.of(declaration.required("sourceFile").asText()).toRealPath())
            .invariantSeparatorsPathString
    }
}
