package com.only4.keel.regeneration

import com.only4.keel.plugin.pipeline.api.ArtifactOutputKind
import com.only4.keel.plugin.pipeline.config.KeelConfigLoader
import com.only4.keel.plugin.pipeline.core.PipelineExtensionLoader
import com.only4.keel.plugin.pipeline.core.declaredAddonInputs
import java.nio.file.Files
import java.nio.file.Path

internal class BaselineRenderer(
    private val projectDir: Path,
    private val currentVersion: String,
    private val extensionJars: List<Path>,
) {
    private val head by lazy { Git.headCommit(projectDir) }

    private fun exists(path: String): Boolean {
        val result = Git.run(projectDir, "--literal-pathspecs", "ls-tree", "--name-only", head, "--", path)
        if (result.exitCode != 0) unavailable(result.output)
        return result.output.isNotBlank()
    }

    fun committed(): KeelLock? {
        if (!exists("keel.yaml")) {
            if (exists("keel.lock")) unavailable("HEAD lock without keel.yaml")
            return null
        }
        return withTree { workspace ->
            val file = KeelConfigLoader.load(workspace).config.regeneration.lockFile
            if (!exists(file)) return@withTree null
            extract(workspace, listOf(file))
            KeelLockCodec.read(workspace.resolve(file)) ?: unavailable("HEAD:$file")
        }
    }

    fun replay(lock: KeelLock, generatorHome: Path): Map<String, String> = withTree { workspace ->
        fun restore(checkout: Boolean): GenerationInputs {
            if (checkout) extract(workspace, listOf("keel.yaml"), checkout = true)
            val loaded = KeelConfigLoader.load(workspace)
            val modelDir = loaded.yamlTree.path("model").path("dir").asText("model").trim().replace('\\', '/')
            val relative = Path.of(modelDir).normalize()
            if (relative.isAbsolute || relative.startsWith("..")) unavailable("invalid HEAD model.dir: $modelDir")
            val inputs = listOf(relative.toString().replace('\\', '/').ifEmpty { "." }, "codegen")
            extract(workspace, inputs.distinct().filter(::exists), checkout)
            val dirs = loaded.config.templates.overrideDirs
            val addonFiles = if (extensionJars.isEmpty()) emptyList() else {
                val parent = PipelineExtensionLoader::class.java.classLoader
                PipelineExtensionLoader.classLoader(extensionJars.map(Path::toFile), parent).use { loader ->
                    val addons = PipelineExtensionLoader.load(loader).artifactAddons
                    declaredAddonInputs(loaded.config, addons).map { it.path }
                }
            }
            val candidates = (overrideCandidates(workspace, dirs, lock.templateIds).flatten() + addonFiles).distinct()
            for (batch in candidates.chunked(64)) {
                val files = Git.run(
                    projectDir, "--literal-pathspecs", "ls-tree", "-z", "--name-only", head, "--", *batch.toTypedArray(),
                )
                if (files.exitCode != 0) unavailable(files.output)
                extract(workspace, files.output.split('\u0000').filter { it in batch }, checkout)
            }
            return GenerationInputs(loaded, extensionJars)
        }
        // A checkout with autocrlf=true may have rendered CRLF bytes before Git normalized them.
        // Only use the checkout representation when it independently proves the complete identity.
        var inputs = restore(checkout = false)
        fun fingerprint() = inputs.identity(lock.generatorVersion, lock.templateIds).fingerprint
        var actual = fingerprint()
        if (actual != lock.fingerprint) {
            inputs = restore(checkout = true)
            actual = fingerprint()
        }
        if (actual != lock.fingerprint) {
            unavailable("HEAD expected ${lock.fingerprint}, got $actual; restore extensions/plugins ${lock.extensionsDigest}")
        }
        if (lock.generatorVersion == currentVersion) {
            inputs.plan.renderedArtifacts
                .filter { it.outputKind == ArtifactOutputKind.CHECKED_IN_SOURCE }
                .associate { it.outputPath to it.content }
        } else {
            val outDir = Files.createTempDirectory(workspace, "render-")
            invokeStoredGenerator(lock.generatorVersion, generatorHome, workspace, outDir)
            readTree(outDir).filterKeys(::safeSourcePath)
        }
    }

    private fun <T> withTree(action: (Path) -> T): T {
        val workspace = Files.createTempDirectory("keel-head-")
        try {
            extract(workspace, listOf("keel.yaml"))
            return action(workspace)
        } catch (failure: KeelPreconditionException) {
            throw failure
        } catch (failure: KeelLockException) {
            throw failure
        } catch (failure: Exception) {
            unavailable("HEAD: ${failure.message}")
        } finally {
            workspace.toFile().deleteRecursively()
        }
    }

    private fun unavailable(reason: String): Nothing =
        throw KeelPreconditionException("BASELINE_UNAVAILABLE: $reason; restore matching HEAD inputs, lock and tools")

    private fun extract(workspace: Path, paths: List<String>, checkout: Boolean = false) {
        if (paths.isEmpty()) return
        val archive = Files.createTempFile("keel-head-", ".tar")
        try {
            val result = Git.run(
                projectDir, "--literal-pathspecs", *(if (checkout) emptyArray() else arrayOf("-c", "core.autocrlf=false")), "archive", "--format=tar", "--output",
                archive.toString(), head, "--", *paths.toTypedArray(),
            )
            if (result.exitCode != 0) unavailable(result.output)
            val tar = ProcessBuilder("tar", "-xf", archive.toString(), "-C", workspace.toString())
                .redirectErrorStream(true).start()
            val output = tar.inputStream.bufferedReader().use { it.readText() }
            if (tar.waitFor() != 0) unavailable(output)
        } finally {
            Files.deleteIfExists(archive)
        }
    }

    private fun invokeStoredGenerator(version: String, generatorHome: Path, workspace: Path, outDir: Path) {
        val windows = System.getProperty("os.name").lowercase().contains("win")
        val executable = generatorHome.resolve(version).resolve("bin").resolve(if (windows) "keel.bat" else "keel")
        if (!Files.isRegularFile(executable)) {
            throw KeelPreconditionException(
                "keel.lock: generator.version: 期望 已安装生成器 $version；实际 未找到 $executable。" +
                    "把该版本的 installDist 解压到 ${generatorHome.resolve(version)}",
            )
        }
        val launcher = if (windows) listOf("cmd", "/c", executable.toString()) else listOf(executable.toString())
        val probe = ProcessBuilder(launcher + "--version").redirectError(ProcessBuilder.Redirect.INHERIT).start()
        val reported = probe.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText().trim() }
        if (probe.waitFor() != 0 || reported != "keel $version") {
            unavailable("generator.version: expected keel $version, got '$reported' from $executable")
        }
        val command = launcher + listOf("render", "--project", workspace.toString(), "--out", outDir.toString())
        val process = ProcessBuilder(command + extensionJars.flatMap { listOf("--plugin", it.toAbsolutePath().toString()) }).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        if (process.waitFor() != 0) {
            throw KeelPreconditionException(
                "keel.lock: generator.version: 期望 生成器 $version 可渲染 Base；实际 $output",
            )
        }
    }

    private fun readTree(root: Path): Map<String, String> {
        if (!Files.isDirectory(root)) {
            return emptyMap()
        }
        val stream = Files.walk(root)
        val files = try {
            stream.filter { path -> Files.isRegularFile(path) }.toList()
        } finally {
            stream.close()
        }
        return files.associate { path ->
            root.relativize(path).toString().replace('\\', '/') to
                Files.readString(path, Charsets.UTF_8)
        }.toSortedMap()
    }
}
