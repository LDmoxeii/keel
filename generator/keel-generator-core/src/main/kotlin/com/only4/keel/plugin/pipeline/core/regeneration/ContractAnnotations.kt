package com.only4.keel.plugin.pipeline.core.regeneration

import com.only4.keel.plugin.pipeline.api.ArtifactOwnership
import com.only4.keel.plugin.pipeline.api.PipelineResult
import org.jetbrains.kotlin.com.intellij.psi.PsiComment
import org.jetbrains.kotlin.com.intellij.psi.PsiElement
import org.jetbrains.kotlin.com.intellij.psi.PsiErrorElement
import org.jetbrains.kotlin.com.intellij.psi.PsiWhiteSpace
import org.jetbrains.kotlin.psi.*

data class ContractDifference(val line: Int, val expected: String, val actual: String)

fun PipelineResult.publicMessagePaths(): Set<String> = planItems
    .filter { it.ownership == ArtifactOwnership.ANNOTATED && it.moduleRole == "contract" }
    .mapTo(mutableSetOf()) { it.outputPath }

internal fun hasDeclarationAnnotations(source: String): Boolean = withKotlinPsi { psi ->
    try {
        Declarations(psi.createFile("Message.kt", source.replace("\r\n", "\n")))
            .declarations.values.any { it.annotationEntries.isNotEmpty() }
    } catch (conflict: Competition) {
        throw KeelConflictException("Ambiguous message declaration: ${conflict.location}")
    }
}

// IR resolves type identities, but does not retain the expression of a default,
// const initializer or data modifier. Compare those tokens independently of trivia.
fun contractDifference(
    generated: String,
    working: String,
    endpoint: Boolean,
    verify: Boolean = false,
): ContractDifference? = withKotlinPsi { psi ->
    val base = psi.createFile("Base.kt", generated.replace("\r\n", "\n"))
    val local = psi.createFile("Local.kt", working.replace("\r\n", "\n"))
    fun mismatch(node: PsiElement?, wanted: String, found: String) = ContractDifference(
        local.text.take(node?.textRange?.startOffset ?: local.textLength).count { it == '\n' } + 1,
        wanted, found,
    )
    val original: Declarations
    val current: Declarations
    try {
        original = Declarations(base)
        current = Declarations(local)
    } catch (failure: Competition) {
        return mismatch(null, "unique message declaration", failure.location)
    }
    val additions = mutableSetOf<PsiElement>()
    for ((key, declaration) in current.declarations) {
        val previous = original.declarations[key] ?: continue
        val required = previous.annotationEntries.map { it.unitNode() }.distinct().map { it.text }.toMutableList()
        for (unit in declaration.annotationEntries.map { it.unitNode() }.distinct()) {
            if (!required.remove(unit.text)) additions += unit
        }
    }
    for (directive in local.importDirectives) {
        if (directive.text in original.imports) continue
        val name = directive.importedName?.asString()
        if (name == null || directive.alias != null || directive.isAllUnder ||
            current.bindings[name]?.distinct()?.size != 1
        ) return mismatch(directive, "unambiguous explicit import", directive.text)
    }
    val missing = original.imports - current.imports.toSet()
    if (missing.isNotEmpty()) return mismatch(local.importList, missing.first(), "missing import")

    fun tokens(file: KtFile) = buildList<PsiElement> {
        fun visit(node: PsiElement) {
            if (node is KtImportList || node in additions || node is PsiWhiteSpace || verify && node is PsiComment) return
            if (node.firstChild == null || node is PsiErrorElement) {
                if (node.textLength != 0 || node is PsiErrorElement) add(node)
                return
            }
            var child = node.firstChild
            while (child != null) {
                visit(child)
                child = child.nextSibling
            }
        }
        visit(file)
    }
    val before = tokens(base)
    val after = tokens(local)
    for (index in 0 until maxOf(before.size, after.size)) {
        val old = before.getOrNull(index)
        val new = after.getOrNull(index)
        if (new is PsiErrorElement || old?.text != new?.text)
            return mismatch(new, old?.text ?: "end of contract", new?.text ?: "end of contract")
    }
    // An added import must not silently redirect a previously unqualified model type.
    val newNames = current.bindings.keys - original.bindings.keys
    for (token in after) {
        if (token.text.removeSurrounding("`") in newNames && token.parent is KtNameReferenceExpression)
            return mismatch(token, "unchanged reference", token.text)
    }
    if (endpoint) {
        val forbidden = local.importDirectives.firstOrNull { dependency(it.importedFqName?.asString().orEmpty()) }
        if (forbidden != null) return mismatch(forbidden, "transport-independent contract", forbidden.text)
        var reference: PsiElement? = null
        local.accept(object : KtTreeVisitorVoid() {
            override fun visitUserType(type: KtUserType) {
                if (dependency(type.text)) reference = type
                super.visitUserType(type)
            }
            override fun visitDotQualifiedExpression(expression: KtDotQualifiedExpression) {
                if (dependency(expression.text)) reference = expression
                super.visitDotQualifiedExpression(expression)
            }
        })
        reference?.let { return mismatch(it, "transport-independent contract", it.text) }
    }
    null
}

private val implementationPackages = listOf(
    "org.springframework.", "jakarta.persistence.", "javax.persistence.", "org.hibernate.",
    "com.only4.keel.ddd.", "jakarta.servlet.", "javax.servlet.", "io.grpc.",
)

private fun dependency(text: String): Boolean {
    val qualified = text.filterNot { it.isWhitespace() || it == '`' }
    return implementationPackages.any(qualified::startsWith)
}
