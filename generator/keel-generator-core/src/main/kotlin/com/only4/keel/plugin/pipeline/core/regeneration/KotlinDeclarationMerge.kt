package com.only4.keel.plugin.pipeline.core.regeneration

import org.jetbrains.kotlin.cli.jvm.compiler.EnvironmentConfigFiles
import org.jetbrains.kotlin.cli.jvm.compiler.KotlinCoreEnvironment
import org.jetbrains.kotlin.com.intellij.openapi.util.Disposer
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.psi.*

internal class Competition(val location: String) : Exception()
private data class Edit(val start: Int, val end: Int, val text: String)

private fun String.applyEdits(edits: List<Edit>): String =
    edits.sortedByDescending { it.start }.fold(this) { source, edit ->
        source.replaceRange(edit.start, edit.end, edit.text)
    }

// Only direct members and constructor properties have stable identities. Never inspect
// function bodies or treat an inherited/local declaration as a replacement.
internal class Declarations(file: KtFile) {
    val declarations = mutableMapOf<String, KtNamedDeclaration>()
    val imports = file.importDirectives.map { it.text }
    val bindings = file.importDirectives.groupBy(
        { it.importedName?.asString() },
        { it.text },
    )

    init {
        visit(file.declarations, file.packageFqName.asString())
    }

    private fun visit(items: List<KtDeclaration>, parent: String) {
        for (item in items) {
            if (item !is KtClassOrObject && item !is KtProperty && item !is KtParameter) continue
            if (item is KtProperty && item.receiverTypeReference != null) continue
            val named = item as KtNamedDeclaration
            val key = parent + "." + (named.name ?: continue)
            if (declarations.put(key, named) != null) throw Competition(key)
            if (item is KtClassOrObject) {
                visit(item.primaryConstructorParameters.filter { it.hasValOrVar() }, key)
                visit(item.declarations, key)
            }
        }
    }
}

// In @field:[A B], each KtAnnotationEntry is only a name and arguments.
// Move the enclosing KtAnnotation once, or refuse a partially competing group.
internal fun KtAnnotationEntry.unitNode(): KtElement = parent as? KtAnnotation ?: this

private data class AnnotationKey(val name: String, val site: String?)

private fun KtAnnotationEntry.key(): AnnotationKey {
    val site = useSiteTarget ?: (parent as? KtAnnotation)?.useSiteTarget
    return AnnotationKey(shortName?.asString() ?: throw Competition(text), site?.text)
}

private fun KtNamedDeclaration.annotationsByName() =
    annotationEntries.groupBy({ it.key() }, { it.unitNode() })

// A textually unchanged call can denote a different type. Check both the old
// and replacement references before hiding local edits from the text merge.
private fun Declarations.rebinds(base: Declarations, other: Declarations, references: List<KtElement>): Boolean {
    if (imports == base.imports || references.isEmpty()) return false
    fun changed(name: String?) = bindings[name] != base.bindings[name] && bindings[name] != other.bindings[name]
    if (changed(null)) return true // star or unresolved import
    var rebound = false
    val visitor = object : KtTreeVisitorVoid() {
        override fun visitSimpleNameExpression(expression: KtSimpleNameExpression) {
            if ((expression.parent as? KtUserType)?.qualifier == null && changed(expression.getReferencedName()))
                rebound = true
        }
    }
    references.forEach { it.accept(visitor) }
    return rebound
}

private fun KtClassOrObject.superRange(value: String): Edit {
    val anchor = primaryConstructor ?: typeParameterList ?: nameIdentifier ?: throw Competition(text)
    val start = anchor.textRange.endOffset
    val end = superTypeListEntries.lastOrNull()?.textRange?.endOffset ?: start
    return Edit(start, end, value)
}

private fun KtClassOrObject.superText(): String {
    val range = superRange("")
    return containingFile.text.substring(range.start, range.end)
}

private fun mergeHeader(
    key: String,
    original: KtClassOrObject,
    mine: KtClassOrObject,
    incoming: KtClassOrObject,
): String {
    if (incoming.superText() == original.superText() || incoming.superText() == mine.superText()) return mine.superText()
    fun parent(type: KtClassOrObject): String? {
        val calls = type.superTypeListEntries.filterIsInstance<KtSuperTypeCallEntry>()
        if (calls.size > 1) throw Competition("$key supertype")
        return calls.singleOrNull()?.text
    }
    val old = parent(original)
    val local = parent(mine)
    val next = parent(incoming)
    if (local != old && next != old && local != next) throw Competition("$key supertype")
    // In the common case, replace just the parent call and retain comments, spacing
    // and handwritten interfaces verbatim.
    fun interfaces(type: KtClassOrObject) =
        type.superTypeListEntries.filterNot { it is KtSuperTypeCallEntry }.map { it.text }
    if (old != null && local == old && next != null && interfaces(incoming) == interfaces(original)) {
        val offset = mine.superTypeListEntries.single { it is KtSuperTypeCallEntry }.textRange.startOffset -
            mine.superRange("").start
        return mine.superText().replaceRange(offset, offset + old.length, next)
    }
    val inherited = interfaces(original)
    if (!interfaces(mine).containsAll(inherited) ||
        listOf(mine, incoming).any { "//" in it.superText() || "/*" in it.superText() }
    ) throw Competition("$key supertype")
    val selected = if (local == old) next else local
    val entries = listOfNotNull(selected) + (interfaces(incoming) + (interfaces(mine) - inherited.toSet())).distinct()
    return if (entries.isEmpty()) "" else entries.joinToString(", ", " : ")
}

internal inline fun <T> withKotlinPsi(block: (KtPsiFactory) -> T): T {
    val disposable = Disposer.newDisposable()
    try {
        val environment = KotlinCoreEnvironment.createForProduction(
            disposable, CompilerConfiguration(), EnvironmentConfigFiles.JVM_CONFIG_FILES,
        )
        return block(KtPsiFactory(environment.project, false))
    } finally {
        Disposer.dispose(disposable)
    }
}

internal fun MergeSources.mergeKotlin(path: String, merge: (MergeSources) -> MergeResult): MergeResult {
    if (!path.endsWith(".kt") || base.isBlank()) return merge(this)
    return withKotlinPsi { psi -> mergeDeclarations(path, merge, psi) }
}

private fun MergeSources.mergeDeclarations(
    path: String,
    merge: (MergeSources) -> MergeResult,
    psi: KtPsiFactory,
): MergeResult {
    try {
        fun parse(source: String) = Declarations(psi.createFile("Source.kt", source))
        val old = parse(base)
        val local = parse(ours)
        val next = parse(theirs)
        val aligned = alignImports(path)
        val unsafeImports = aligned === this && old.imports != local.imports &&
            old.imports != next.imports && local.imports != next.imports

        // Temporarily lift local additions out of the textual merge. Restore them on
        // the exact same declaration afterwards, even if git aligned adjacent lines.
        val edits = mutableListOf<Edit>()
        val additions = mutableMapOf<String, String>()
        val headers = mutableMapOf<String, String>()
        fun List<KtElement>?.texts() = orEmpty().map { it.text }
        fun checkBindings(location: String, before: List<KtElement>, current: List<KtElement>, after: List<KtElement>) {
            if (local.imports == next.imports) return
            if (current.texts() != before.texts() && next.rebinds(old, local, before + current) ||
                after.texts() != before.texts() && local.rebinds(old, next, before + after) ||
                local.rebinds(old, next, before) && next.rebinds(old, local, before)
            ) throw Competition(location)
        }
        for ((key, original) in old.declarations) {
            val mine = local.declarations[key] ?: continue
            val incoming = next.declarations[key]
            if (incoming == null && mine.text != original.text) throw Competition(key)
            if (incoming == null) continue
            val before = original.annotationsByName()
            val after = incoming.annotationsByName()
            val current = mine.annotationsByName()
            val keys = before.keys + current.keys + after.keys
            for (annotation in keys) {
                val location = "$key @${annotation.name}"
                checkBindings(location, before[annotation].orEmpty(), current[annotation].orEmpty(), after[annotation].orEmpty())
                if (current[annotation].texts() == before[annotation].texts()) continue
                for (other in keys) {
                    if (annotation.name != other.name || after[other].texts() == before[other].texts()) continue
                    // An implicit target may overlap an explicit one.
                    if (annotation == other && current[annotation].texts() != after[other].texts() ||
                        annotation != other && (annotation.site == null || other.site == null)
                    ) throw Competition(location)
                }
            }
            for ((unit, entries) in mine.annotationEntries.groupBy { it.unitNode() }) {
                val names = entries.map { it.key() }
                if (names.all { it in before }) continue
                if (names.any { it in before } || !unit.text.startsWith("@") ||
                    (mine is KtClassOrObject) != (incoming is KtClassOrObject)
                ) throw Competition(key)
                val start = unit.textRange.startOffset
                val end = unit.textRange.endOffset
                val space = ours.substring(end).takeWhile { it.isWhitespace() }
                edits += Edit(start, end + space.length, "")
                if (names.none { it in after }) {
                    additions[key] = additions[key].orEmpty() + unit.text + space.ifEmpty { " " }
                }
            }
            if (original !is KtClassOrObject || mine !is KtClassOrObject || incoming !is KtClassOrObject) continue
            fun parents(type: KtClassOrObject) =
                type.superTypeListEntries.filterIsInstance<KtSuperTypeCallEntry>()
            checkBindings("$key supertype", parents(original), parents(mine), parents(incoming))
            if (mine.superText() == original.superText()) continue
            edits += mine.superRange(original.superText())
            headers[key] = mergeHeader(key, original, mine, incoming)
        }
        if (unsafeImports && edits.isNotEmpty()) throw Competition("imports")
        if (edits.isEmpty()) return merge(aligned)
        val result = merge(copy(ours = ours.applyEdits(edits)).alignImports(path))
        if (result.conflictBlocks != 0) throw Competition((additions.keys + headers.keys).joinToString())
        val merged = parse(result.content)
        val restore = mutableListOf<Edit>()
        for ((key, text) in additions) {
            val target = merged.declarations[key] ?: throw Competition(key)
            val anchor = target.modifierList ?: when (target) {
                is KtClassOrObject -> target.getDeclarationKeyword()
                is KtParameter -> target.valOrVarKeyword
                is KtProperty -> target.valOrVarKeyword
                else -> null
            } ?: throw Competition(key)
            val offset = anchor.textRange.startOffset
            restore += Edit(offset, offset, text)
        }
        for ((key, text) in headers) {
            val target = merged.declarations[key] as? KtClassOrObject ?: throw Competition(key)
            restore += target.superRange(text)
        }
        return MergeResult(result.content.applyEdits(restore), 0)
    } catch (conflict: Competition) {
        return MergeResult(buildString {
            appendLine("<<<<<<< keel:ours $path ${conflict.location}")
            appendLine(ours)
            appendLine("||||||| keel:base")
            appendLine(base)
            appendLine("=======")
            appendLine(theirs)
            appendLine(">>>>>>> keel:theirs")
        }, 1)
    }
}
