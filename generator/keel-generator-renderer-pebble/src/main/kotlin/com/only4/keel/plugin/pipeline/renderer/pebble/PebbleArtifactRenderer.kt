package com.only4.keel.plugin.pipeline.renderer.pebble

import com.only4.keel.plugin.pipeline.api.ArtifactPlanItem
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.api.RenderedArtifact
import com.only4.keel.plugin.pipeline.api.TemplateRenderException
import com.only4.keel.plugin.pipeline.renderer.api.ArtifactRenderer
import com.only4.keel.plugin.pipeline.renderer.api.TemplateResolver
import io.pebbletemplates.pebble.PebbleEngine
import io.pebbletemplates.pebble.error.PebbleException
import io.pebbletemplates.pebble.loader.StringLoader
import java.io.StringWriter

class PebbleArtifactRenderer @JvmOverloads constructor(
    private val templateResolver: TemplateResolver,
    private val addonOwners: Map<String, String> = emptyMap(),
) : ArtifactRenderer {
    private val sessionState = ThreadLocal<PebbleRenderSession?>()
    private val renderEngine = newEngine()

    override fun render(planItems: List<ArtifactPlanItem>, config: ProjectConfig): List<RenderedArtifact> =
        planItems.map(::renderArtifact)

    private fun renderArtifact(item: ArtifactPlanItem): RenderedArtifact {
        val session = PebbleRenderSession(kotlin = item.outputPath.endsWith(".kt"))
        sessionState.set(session)

        try {
            val text = step(item, "resolve", "check template availability") {
                templateResolver.resolve(item.templateId)
            }
            val template = step(item, "parse", "check template syntax and helper names") {
                renderEngine.getLiteralTemplate(text)
            }
            val renderContext = step(item, "collect", "check import helpers and context expressions") {
                template.evaluate(StringWriter(), item.context)
                mergeContextWithCollectedImports(item.context, session.explicitImportCollector)
            }
            session.phase = RenderPhase.RENDERING
            val content = step(item, "evaluate", "check expressions against the merged imports") {
                val writer = StringWriter()
                template.evaluate(writer, renderContext)
                sanitizeRenderedContent(item.outputPath, writer.toString())
            }
            return RenderedArtifact(
                outputPath = item.outputPath,
                content = content,
                conflictPolicy = item.conflictPolicy,
                outputKind = item.outputKind,
                resolvedOutputRoot = item.resolvedOutputRoot,
                ownership = item.ownership,
            )
        } finally {
            sessionState.remove()
        }
    }

    private inline fun <T> step(item: ArtifactPlanItem, phase: String, hint: String, action: () -> T): T =
        try {
            action()
        } catch (failure: Exception) {
            // Pebble uses the literal source as the template name, including in nested causes.
            // Expose only our own constant diagnostics, never the raw message or cause chain.
            val causes = generateSequence<Throwable>(failure) { it.cause }
            val argument = causes.filterIsInstance<TemplateArgumentException>().firstOrNull()
            val line = argument?.line ?: causes.filterIsInstance<PebbleException>().firstOrNull()?.lineNumber
            val location = line?.let { " line=$it" }.orEmpty()
            val id = item.templateId.replace('\\', '/')
            val addon = id.removePrefix("addons/").substringBefore('/')
            val owner = if (id.startsWith("addons/")) addonOwners[addon]?.let { " addon=$it/$addon" } else null
            throw TemplateRenderException(
                "render phase=$phase generator=${item.generatorId}${owner.orEmpty()} template=${displayPath(id)}$location " +
                    "module=${item.moduleRole} output=${displayPath(item.outputPath)}: ${argument?.message ?: hint}",
            )
        }

    private fun displayPath(path: String): String {
        val normalized = path.replace('\\', '/')
        return if (normalized.startsWith('/') || ':' in normalized || ".." in normalized.split('/')) {
            normalized.substringAfterLast('/')
        } else normalized
    }

    private fun newEngine(): PebbleEngine = PebbleEngine.Builder()
        .loader(StringLoader())
        .extension(PipelinePebbleExtension({ sessionState.get() }, true))
        .newLineTrimming(false)
        .build()

    private fun mergeContextWithCollectedImports(
        context: Map<String, Any?>,
        collector: ExplicitImportCollector,
    ): Map<String, Any?> {
        if (collector.explicitImports().isEmpty()) {
            return context
        }

        val importsValue = context["imports"]
        val mergedImports = collector.mergedWith(readImportsValue(importsValue))
        val mergedImportsCarrier: Any = when (importsValue) {
            null, is List<*> -> mergedImports
            is Map<*, *> -> LinkedHashMap(importsValue).apply {
                this["imports"] = mergedImports
            }
            else -> throw TemplateArgumentException(
                "imports() requires a List<String> or a map exposing imports."
            )
        }

        return context + mapOf("imports" to mergedImportsCarrier)
    }

    private fun readImportsValue(value: Any?): List<String> = when (value) {
        null -> emptyList()
        is List<*> -> value.map { entry ->
            entry as? String ?: throw TemplateArgumentException(
                "imports() requires String entries in the provided list."
            )
        }
        is Map<*, *> -> {
            val imports = value["imports"] ?: return emptyList()
            readImportsValue(imports)
        }
        else -> throw TemplateArgumentException(
            "imports() requires a List<String> or a map exposing imports."
        )
    }

    private fun sanitizeRenderedContent(outputPath: String, content: String): String {
        val normalized = normalizeLineEndings(content)
        return if (outputPath.endsWith(".kt")) {
            normalizeKotlinArtifact(normalized)
        } else {
            normalized
        }
    }

    private fun normalizeLineEndings(content: String): String = content
        .replace("\r\n", "\n")
        .replace('\r', '\n')

    private fun normalizeKotlinArtifact(content: String): String = content
        .lineSequence()
        .joinToString("\n") { it.trimEnd() }
        .replace(Regex("\n{3,}"), "\n\n")
        .trimEnd('\n') + "\n"
}

internal class TemplateArgumentException(message: String, val line: Int? = null) : IllegalArgumentException(message)

internal class PebbleRenderSession(
    val kotlin: Boolean = false,
    val explicitImportCollector: ExplicitImportCollector = ExplicitImportCollector(),
    var phase: RenderPhase = RenderPhase.COLLECTING,
)

internal enum class RenderPhase {
    COLLECTING,
    RENDERING,
}
