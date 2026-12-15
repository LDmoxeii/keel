package com.only4.keel.plugin.pipeline.renderer.pebble

import com.fasterxml.jackson.databind.ObjectMapper
import com.only4.keel.plugin.pipeline.json.PipelineJson
import io.pebbletemplates.pebble.extension.AbstractExtension
import io.pebbletemplates.pebble.extension.AbstractNodeVisitor
import io.pebbletemplates.pebble.extension.Filter
import io.pebbletemplates.pebble.extension.Function
import io.pebbletemplates.pebble.extension.NodeVisitor
import io.pebbletemplates.pebble.extension.NodeVisitorFactory
import io.pebbletemplates.pebble.node.BodyNode
import io.pebbletemplates.pebble.node.PrintNode
import io.pebbletemplates.pebble.node.TextNode
import io.pebbletemplates.pebble.node.expression.Expression
import io.pebbletemplates.pebble.template.EvaluationContext
import io.pebbletemplates.pebble.template.EvaluationContextImpl
import io.pebbletemplates.pebble.template.PebbleTemplate
import io.pebbletemplates.pebble.template.PebbleTemplateImpl

internal class PipelinePebbleExtension(
    private val sessionProvider: () -> PebbleRenderSession?,
    private val enableUseHelper: Boolean,
) : AbstractExtension() {
    override fun getNodeVisitors(): List<NodeVisitorFactory> = listOf(
        NodeVisitorFactory { template -> DeclarationNames(template as PebbleTemplateImpl, sessionProvider) },
    )

    override fun getFilters(): Map<String, Filter> = mapOf(
        "json" to JsonFilter()
    )

    override fun getFunctions(): Map<String, Function> = mapOf(
        "type" to TypeFunction(),
        "imports" to ImportsFunction(sessionProvider),
        "required" to RequiredFunction(),
    ) + if (enableUseHelper) {
        mapOf("use" to UseFunction(sessionProvider))
    } else {
        emptyMap()
    }
}

// Require only a whole declaration name, not an optional prefix, a condition,
// a skipped branch, or text that merely resembles Kotlin in the rendered output.
private class DeclarationNames(
    template: PebbleTemplateImpl,
    private val session: () -> PebbleRenderSession?,
) : AbstractNodeVisitor(template) {
    override fun visit(node: BodyNode) {
        super.visit(node)
        val nodes = node.children
        nodes.forEachIndexed { index, print ->
            if (print !is PrintNode) return@forEachIndexed
            val prefix = nodes.getOrNull(index - 1) as? TextNode ?: return@forEachIndexed
            if (!declaration.containsMatchIn(String(prefix.data))) return@forEachIndexed
            val next = nodes.getOrNull(index + 1)
            if (next != null && (next !is TextNode || next.data.firstOrNull()?.isJavaIdentifierPart() == true)) {
                return@forEachIndexed
            }
            val name = print.expression
            print.expression = object : Expression<Any?> {
                override fun accept(visitor: NodeVisitor) = name.accept(visitor)
                override fun getLineNumber() = name.lineNumber
                override fun evaluate(self: PebbleTemplateImpl, context: EvaluationContextImpl): Any? {
                    val value = name.evaluate(self, context)
                    val current = session()
                    if (current?.kotlin == true && current.phase == RenderPhase.RENDERING && value?.toString().isNullOrBlank()) {
                        throw TemplateArgumentException("required Kotlin type name missing", lineNumber)
                    }
                    return value
                }
            }
        }
    }

    private companion object {
        val declaration = Regex("""(?m)^[ \t]*(?:\w+[ \t]+)*(?:class|interface|object)[ \t]+\z""")
    }
}

internal class ExplicitImportCollector {
    private val explicitImports = LinkedHashSet<String>()
    private val explicitImportsBySimpleName = LinkedHashMap<String, String>()

    fun register(rawImport: String) {
        val normalizedImport = rawImport.trim()
        validateExplicitImport(normalizedImport)

        val simpleName = normalizedImport.substringAfterLast('.')
        val existingImport = explicitImportsBySimpleName.putIfAbsent(simpleName, normalizedImport)
        if (existingImport != null && existingImport != normalizedImport) {
            throw TemplateArgumentException(
                "use() import conflict: different types share the same simple name"
            )
        }

        explicitImports.add(normalizedImport)
    }

    fun mergedWith(baseImports: List<String>): List<String> {
        val normalizedBaseImports = normalizeImports(baseImports)
        val mergedImports = LinkedHashSet<String>(normalizedBaseImports)
        val simpleNameToImport = LinkedHashMap<String, String>()

        for (baseImport in normalizedBaseImports) {
            simpleNameToImport.putIfAbsent(baseImport.substringAfterLast('.'), baseImport)
        }

        for (explicitImport in explicitImports) {
            val simpleName = explicitImport.substringAfterLast('.')
            val existingImport = simpleNameToImport[simpleName]
            if (existingImport != null && existingImport != explicitImport) {
                throw TemplateArgumentException(
                    "use() import conflict: different types share the same simple name"
                )
            }

            simpleNameToImport.putIfAbsent(simpleName, explicitImport)
            mergedImports.add(explicitImport)
        }

        return mergedImports.toList().sorted()
    }

    fun explicitImports(): List<String> = explicitImports.toList()
}

private class TypeFunction : Function {
    override fun getArgumentNames(): List<String> = listOf("value")

    override fun execute(
        args: Map<String, Any?>,
        self: PebbleTemplate,
        context: EvaluationContext,
        lineNumber: Int,
    ): Any {
        val value = args["value"] ?: throw TemplateArgumentException(
            "type() requires a String or a field-like object/map exposing renderedType."
        )
        return extractRenderedType(value) ?: throw TemplateArgumentException(
            "type() requires a String or a field-like object/map exposing renderedType."
        )
    }

    private fun extractRenderedType(value: Any): String? = when (value) {
        is String -> renderTypeString(value)
        is Map<*, *> -> value["renderedType"] as? String
            ?: (value["type"] as? String)?.let(::renderTypeString)
        else -> readStringProperty(value, "renderedType")
            ?: readStringProperty(value, "type")?.let(::renderTypeString)
    }

    private fun renderTypeString(value: String): String {
        val normalized = value.removeSuffix("?").trim()
        val rawType = normalized.substringBefore("<")
        val genericSuffix = normalized.removePrefix(rawType)
        val shortType = rawType.substringAfterLast(".")
        return when {
            rawType == "UUID" -> "UUID"
            rawType == "java.util.UUID" -> rawType
            "." !in rawType -> normalized
            rawType.startsWith("kotlin.") || rawType.startsWith("java.lang.") -> shortType + genericSuffix
            else -> shortType + genericSuffix
        }
    }
}

private class ImportsFunction : Function {
    private val sessionProvider: () -> PebbleRenderSession?

    constructor(sessionProvider: () -> PebbleRenderSession?) {
        this.sessionProvider = sessionProvider
    }

    override fun getArgumentNames(): List<String> = listOf("value")

    override fun execute(
        args: Map<String, Any?>,
        self: PebbleTemplate,
        context: EvaluationContext,
        lineNumber: Int,
    ): Any {
        if (!args.containsKey("value")) {
            throw TemplateArgumentException("imports() requires an argument.")
        }

        val value = args["value"] ?: return emptyList<String>()
        val baseImports = extractImports(value)
        return sessionProvider()?.explicitImportCollector?.mergedWith(baseImports)
            ?: normalizeImports(baseImports)
    }

    private fun extractImports(value: Any): List<String> = when (value) {
        is List<*> -> value.map { entry ->
            entry as? String ?: throw TemplateArgumentException(
                "imports() requires String entries in the provided list."
            )
        }

        is Map<*, *> -> {
            val imports = value["imports"] ?: return emptyList()
            extractImports(imports)
        }

        else -> throw TemplateArgumentException(
            "imports() requires a List<String> or a map exposing imports."
        )
    }
}

private class RequiredFunction : Function {
    override fun getArgumentNames(): List<String> = listOf("value", "name")

    override fun execute(
        args: Map<String, Any?>,
        self: PebbleTemplate,
        context: EvaluationContext,
        lineNumber: Int,
    ): Any {
        // Both arguments may contain project data; only report the helper and line.
        val value = args["value"] ?: throw TemplateArgumentException("required() missing value", lineNumber)
        if (value is String && value.isBlank()) {
            throw TemplateArgumentException("required() blank value", lineNumber)
        }
        return value
    }
}

private class UseFunction(
    private val sessionProvider: () -> PebbleRenderSession?,
) : Function {
    override fun getArgumentNames(): List<String> = listOf("value")

    override fun execute(
        args: Map<String, Any?>,
        self: PebbleTemplate,
        context: EvaluationContext,
        lineNumber: Int,
    ): Any {
        if (!args.containsKey("value")) {
            throw TemplateArgumentException("use() requires exactly one argument.")
        }

        val value = args["value"]
            ?: throw TemplateArgumentException("use() requires a string fully qualified type name.")
        val importName = value as? String
            ?: throw TemplateArgumentException("use() requires a string fully qualified type name.")

        val normalizedImport = importName.trim()
        validateExplicitImport(normalizedImport)
        val session = sessionProvider()
        if (session?.phase != RenderPhase.COLLECTING) {
            return ""
        }

        session.explicitImportCollector.register(normalizedImport)
        return ""
    }
}

private class JsonFilter(
    private val mapper: ObjectMapper = PipelineJson.newMapper(),
) : Filter {
    override fun getArgumentNames(): List<String> = emptyList()

    override fun apply(
        input: Any?,
        args: MutableMap<String, Any>?,
        self: PebbleTemplate?,
        context: EvaluationContext?,
        lineNumber: Int,
    ): Any = mapper.writeValueAsString(input)
}

private fun readStringProperty(value: Any, propertyName: String): String? {
    val getterName = "get" + propertyName.replaceFirstChar { it.uppercaseChar() }
    val getter = value.javaClass.methods.firstOrNull { method ->
        method.name == getterName && method.parameterCount == 0
    }
    val getterValue = getter?.invoke(value)
    if (getterValue is String) {
        return getterValue
    }

    val field = runCatching { value.javaClass.getDeclaredField(propertyName) }.getOrNull() ?: return null
    field.isAccessible = true
    return field.get(value) as? String
}

private fun readProperty(value: Any, propertyName: String): Any? {
    val getterName = "get" + propertyName.replaceFirstChar { it.uppercaseChar() }
    val getter = value.javaClass.methods.firstOrNull { method ->
        method.name == getterName && method.parameterCount == 0
    }
    getter?.let { return it.invoke(value) }

    val field = runCatching { value.javaClass.getDeclaredField(propertyName) }.getOrNull() ?: return null
    field.isAccessible = true
    return field.get(value)
}

private fun validateExplicitImport(importName: String) {
    if (!EXPLICIT_IMPORT_PATTERN.matches(importName)) {
        throw TemplateArgumentException("use() requires a fully qualified type name")
    }
}

private fun normalizeImports(imports: List<String>): List<String> {
    val uniqueImports = LinkedHashSet<String>()
    for (import in imports) {
        val normalizedImport = import.trim()
        if (normalizedImport.isNotBlank()) {
            uniqueImports.add(normalizedImport)
        }
    }
    return uniqueImports.toList()
}

private val EXPLICIT_IMPORT_PATTERN = Regex(
    """^([A-Za-z_$][A-Za-z0-9_$]*\.)+[A-Za-z_$][A-Za-z0-9_$]*$"""
)
