package com.only4.keel.plugin.pipeline.gradle

import com.only4.keel.regeneration.KeelAcceptEngine
import com.only4.keel.regeneration.KeelUpdateEngine
import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileCollection
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import org.gradle.workers.WorkAction
import org.gradle.workers.WorkParameters
import org.gradle.workers.WorkerExecutor
import java.io.File
import java.io.PrintStream
import javax.inject.Inject

@DisableCachingByDefault(because = "Updates the working tree or keel.lock in place")
abstract class KeelRegenerationTask : DefaultTask() {
    @get:Inject
    abstract val workers: WorkerExecutor

    @get:Classpath
    val pipelineExtensionClasspath: FileCollection
        get() = pipelineExtensionClasspath(project)

    protected fun runEngine(accept: Boolean) {
        // 发布包与 TestKit 的散装类分别从插件 JAR 和资源目录读取同一组私有依赖。
        val plugin = File(KeelUpdateTask::class.java.protectionDomain.codeSource.location.toURI())
        val path = "META-INF/keel-worker"
        val jars = if (plugin.isFile) {
            project.zipTree(plugin).matching { it.include("$path/*.jar") }
        } else {
            project.fileTree(requireNotNull(KeelUpdateTask::class.java.getResource("/$path")).toURI())
        }
        val pluginJars = pipelineExtensionClasspath
        val directory = project.layout.projectDirectory
        val version = KeelUpdateTask::class.java.`package`.implementationVersion ?: "development"
        workers.classLoaderIsolation { it.classpath.from(jars) }.submit(RegenerationWork::class.java) {
            it.directory.set(directory)
            it.pluginJars.from(pluginJars)
            it.version.set(version)
            it.accept.set(accept)
        }
    }
}

@DisableCachingByDefault(because = "Merges author-owned files and advances keel.lock")
abstract class KeelUpdateTask : KeelRegenerationTask() {
    @TaskAction
    fun update() = runEngine(accept = false)
}

@DisableCachingByDefault(because = "Advances keel.lock from the current working tree")
abstract class KeelAcceptTask : KeelRegenerationTask() {
    @TaskAction
    fun accept() = runEngine(accept = true)
}

internal interface RegenerationParameters : WorkParameters {
    val directory: DirectoryProperty
    val pluginJars: ConfigurableFileCollection
    val version: Property<String>
    val accept: Property<Boolean>
}

internal abstract class RegenerationWork : WorkAction<RegenerationParameters> {
    override fun execute() {
        val root = parameters.directory.get().asFile.toPath().toAbsolutePath().normalize()
        val plugins = parameters.pluginJars.files.map { it.toPath() }
        val version = parameters.version.get()
        val out = PrintStream(System.out, true, Charsets.UTF_8)
        val err = PrintStream(System.err, true, Charsets.UTF_8)
        val accept = parameters.accept.get()
        val exit = if (accept) {
            KeelAcceptEngine(root, plugins, version, verbose = false, out = out, err = err).run()
        } else {
            KeelUpdateEngine(root, plugins, version, dryRun = false, verbose = false, out = out, err = err).run()
        }
        check(exit == 0) { "keel ${if (accept) "accept" else "update"} failed with exit code $exit" }
    }
}
