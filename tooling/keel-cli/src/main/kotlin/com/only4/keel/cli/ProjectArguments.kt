package com.only4.keel.cli

import java.nio.file.Files
import java.nio.file.Path

/** 已有工程的操作共用路径与插件解析。new 的目标可以尚不存在，不走这里。 */
internal data class ProjectArguments(
    val projectDir: Path,
    val pluginJars: List<Path>,
    val verbose: Boolean,
    val dryRun: Boolean,
    val outPath: Path?,
    val layer: String?,
    val element: String?,
    val stdout: Boolean,
)

internal fun projectArguments(command: String, arguments: List<String>): ProjectArguments {
    var project: String? = null
    val plugins = mutableListOf<String>()
    var verbose = false
    var dryRun = false
    var out: String? = null
    var layer: String? = null
    var element: String? = null
    var stdout = false
    val args = arguments.iterator()
    while (args.hasNext()) {
        val option = args.next()
        fun value(): String {
            if (args.hasNext()) {
                val raw = args.next()
                if (!raw.startsWith("--")) return raw
            }
            throw KeelUsageException("$option 缺少参数值")
        }

        when {
            option == "--project" -> project = value()
            option == "--plugin" -> plugins += value()
            option == "--verbose" -> verbose = true
            command == "update" && option == "--dry-run" -> dryRun = true
            (command == "render" || command == "observe") && option == "--out" -> out = value()
            command == "evidence" && option == "--layer" -> layer = value()
            command == "evidence" && option == "--element" -> element = value()
            command == "evidence" && option == "--stdout" -> stdout = true
            else -> throw KeelUsageException("unknown argument: $option")
        }
    }

    fun absolute(path: String) = Path.of(path).toAbsolutePath().normalize()
    val projectDir = absolute(project ?: throw KeelUsageException("$command 缺少 --project <dir>"))
    if (!Files.isDirectory(projectDir)) throw KeelUsageException("--project 目录不存在: $projectDir")
    val pluginJars = plugins.map { path ->
        val jar = absolute(path)
        if (!Files.isRegularFile(jar)) throw KeelUsageException("--plugin jar 不存在: $jar")
        jar
    }
    return ProjectArguments(projectDir, pluginJars, verbose, dryRun, out?.let(::absolute), layer, element, stdout)
}
