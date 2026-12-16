package com.only4.keel.plugin.pipeline.gradle

import com.only4.keel.plugin.pipeline.api.ContractLayout
import com.only4.keel.plugin.pipeline.api.ModuleBoundaryException
import org.gradle.api.Project
import org.gradle.api.artifacts.ProjectDependency
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedDependencyResult
import org.gradle.api.artifacts.result.UnresolvedDependencyResult
import org.gradle.api.attributes.Category
import org.gradle.api.attributes.Usage

/** Resolve the two outgoing JVM variants as a consumer, never another project's configuration. */
internal fun verifyContractDependencies(project: Project, layout: ContractLayout) {
    fun reject(reason: String): Nothing {
        throw ModuleBoundaryException("$reason. ${layout.diagnostic()}")
    }
    if (layout.root.isEmpty() || layout.sharedRoles.isNotEmpty()) reject("A separate contract module is required")
    val directory = project.file(layout.root).canonicalFile
    val contract = project.rootProject.allprojects.singleOrNull { it.projectDir.canonicalFile == directory }
        ?: reject("No unique Gradle project for modules.contract")
    if (contract == project.rootProject) reject("The project root is not a separate contract module")

    // Compile-only project edges are not visible to a consumer of apiElements/runtimeElements.
    val compile = contract.configurations.findByName("compileClasspath")
        ?: reject("Missing ${contract.path} compileClasspath")
    compile.allDependencies.withType(ProjectDependency::class.java).forEach {
        reject("${contract.path} compileClasspath depends on ${it.path}; remove the provider dependency")
    }
    for (usage in listOf(Usage.JAVA_API, Usage.JAVA_RUNTIME)) {
        val dependency = project.dependencies.project(mapOf("path" to contract.path))
        val consumer = project.configurations.detachedConfiguration(dependency)
        consumer.attributes.attribute(Usage.USAGE_ATTRIBUTE, project.objects.named(Usage::class.java, usage))
        consumer.attributes.attribute(Category.CATEGORY_ATTRIBUTE, project.objects.named(Category::class.java, Category.LIBRARY))
        val graph = consumer.incoming.resolutionResult
        val root = graph.rootComponent.get()
        val selected = root.dependencies.filterIsInstance<ResolvedDependencyResult>().singleOrNull()?.selected?.id
        // A provider edge is conclusive even if its own transitive dependencies fail to resolve.
        if (selected is ProjectComponentIdentifier) {
            val reverse = graph.allComponents.map { it.id }.filterIsInstance<ProjectComponentIdentifier>()
                .filter { it != selected && it.build == selected.build }.map { it.projectPath }.sorted()
            if (reverse.isNotEmpty()) {
                reject("${contract.path} $usage depends on ${reverse.joinToString()}; remove the provider dependency")
            }
        }
        val unresolved = graph.allDependencies.filterIsInstance<UnresolvedDependencyResult>()
        if (unresolved.isNotEmpty()) {
            reject("Unresolved $usage dependencies: ${unresolved.map { it.attempted.displayName }.sorted()}")
        }
        if (selected !is ProjectComponentIdentifier || selected.projectPath != contract.path) {
            reject("Missing ${contract.path} on $usage")
        }
        val keel = graph.allComponents.mapNotNull { it.moduleVersion }.filter { it.group == "io.github.ldmoxeii" }
        keel.firstOrNull { it.name.startsWith("keel-runtime-") }?.let { reject("${contract.path} $usage depends on $it") }
        if (keel.none { it.name == "keel-contract-api" }) {
            reject("Missing keel-contract-api on $usage; expose the lightweight API with api()")
        }
        project.logger.lifecycle("Checked ${contract.path} $usage dependency graph including keel-contract-api")
    }
}
