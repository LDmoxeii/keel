package com.only4.keel.cli

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.only4.keel.plugin.codeanalysis.compiler.StructuralVerificationCompilerPlugin
import com.only4.keel.plugin.pipeline.api.ArtifactOwnership
import com.only4.keel.plugin.pipeline.api.RenderedArtifact
import com.only4.keel.plugin.pipeline.core.regeneration.KeelPreconditionException
import com.only4.keel.plugin.pipeline.core.regeneration.contractDifference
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

data class VerificationDrift(
    val path: String,
    val line: Int,
    val kind: String,
    val expected: String,
    val actual: String,
)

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

internal fun compareVerificationDeclarations(
    path: String,
    ownership: ArtifactOwnership,
    expected: List<JsonNode>,
    actual: List<JsonNode>,
    entity: Boolean = false,
): List<VerificationDrift> = buildList {
    fun anchor(declaration: JsonNode) = declaration.path("kind").asText() to declaration.path("fqName").asText()
    fun line(declaration: JsonNode) = declaration.path("sourceLine").asInt()
    val mapping = if (entity) EntityMappingContract(expected) else null
    fun signature(declaration: JsonNode): Map<String, Any> = declaration.fields().asSequence()
        .filterNot { (key, _) ->
            // Kotlin build plugins may adjust modality/backend storage independently of the declared Kotlin type.
            key in setOf("sourceFile", "sourceLine", "modality", "backingFieldType", "mapping", "getterMapping") ||
                (entity && key == "supertypes")
        }
        .associate { (key, value) ->
            // Existing same-module extensions can still write business scalars. Identity and
            // association setters must retain the access required by generated collaborators.
            if (entity && key == "setterVisibility" && value.asText() in setOf("private", "internal") &&
                declaration.path("mapping").has("Column") && !declaration.path("mapping").has("Id")
            ) key to "restricted" else key to value
        } + mapping?.signature(declaration).orEmpty()
    fun typeFace(declaration: JsonNode) = listOf(declaration.get("type"), declaration.get("supertypes"))
    val actualGroups = actual.groupBy(::anchor).mapValues { (_, group) -> group.toMutableList() }.toMutableMap()
    val expectedGroups = expected.filterNot { declaration ->
        // A SHARED skeleton's default constructor is not a model parameter list.
        // Authors can inject collaborators while preserving model-backed properties/methods.
        ownership == ArtifactOwnership.SHARED && declaration.path("kind").asText() == "constructor" &&
            declaration.path("primary").asBoolean() && declaration.path("visibility").asText() == "public" &&
            declaration.path("parameters").isEmpty
    }.groupBy(::anchor)
    for ((key, declarations) in expectedGroups) {
        val unmatched = actualGroups[key].orEmpty().toMutableList()
        val remaining = declarations.filterNot { wanted ->
            val index = unmatched.indexOfFirst { signature(it) == signature(wanted) }
            if (index >= 0) unmatched.removeAt(index)
            index >= 0
        }
        for (wanted in remaining) {
            val found = unmatched.removeFirstOrNull()
            if (found == null) {
                add(VerificationDrift(path, line(wanted), "missing-element", key.second, "missing"))
            } else {
                val typeMismatch = key.first in setOf("property", "field") && typeFace(wanted) != typeFace(found)
                val left = if (typeMismatch) wanted.path("type").asText() else snapshotJson.writeValueAsString(signature(wanted))
                val right = if (typeMismatch) found.path("type").asText() else snapshotJson.writeValueAsString(signature(found))
                add(VerificationDrift(path, line(found), if (typeMismatch) "type-mismatch" else "signature-mismatch", left, right))
            }
        }
        actualGroups[key] = unmatched
    }
    if (entity) {
        val entityNames = expected.filter { it.path("kind").asText() == "class" }
            .map { it.path("fqName").asText() }
        for (extra in actualGroups.values.flatten()) {
            if (extra.path("owner").asText() !in entityNames) continue
            for (site in listOf("mapping", "getterMapping")) {
                val annotations = extra.path(site)
                if (annotations.has("Id") || annotations.has("EmbeddedId")) {
                    add(VerificationDrift(path, line(extra), "extra-element", "no additional primary key", anchor(extra).second))
                }
            }
        }
    }
    if (ownership != ArtifactOwnership.SHARED) {
        for ((key, declarations) in actualGroups) {
            for (found in declarations) {
                add(VerificationDrift(path, line(found), "extra-element", "not declared by the model", key.second))
            }
        }
    }
}
