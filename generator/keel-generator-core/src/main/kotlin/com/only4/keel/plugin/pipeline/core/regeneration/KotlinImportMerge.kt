package com.only4.keel.plugin.pipeline.core.regeneration

/** LF-normalized staging inputs. Never change the pure regeneration snapshot. */
internal data class MergeSources(val ours: String, val base: String, val theirs: String) {
    fun alignImports(path: String): MergeSources {
        if (!path.endsWith(".kt")) return this
        val original = importBlock(base) ?: return this
        val local = importBlock(ours) ?: return this
        val incoming = importBlock(theirs) ?: return this
        if (!local.onlyAddsTo(original) || !incoming.onlyAddsTo(original)) return this

        val union = (local.names + incoming.names).sorted()
        if (union.distinctBy { it.substringAfterLast('.') }.size != union.size) return this
        val imports = union.map { "import $it" }
        // Neutralize only the import hunk. Git must still see all three versions of the body.
        return MergeSources(local.replace(imports), original.replace(imports), incoming.replace(imports))
    }
}

private data class ImportBlock(
    val lines: List<String>,
    val packageLine: String,
    val start: Int,
    val end: Int,
    val names: Set<String>,
) {
    fun onlyAddsTo(base: ImportBlock): Boolean =
        packageLine == base.packageLine && names.size > base.names.size && names.containsAll(base.names)

    fun replace(imports: List<String>): String =
        (lines.take(start) + imports + lines.drop(end)).joinToString("\n")
}

private const val NAME = """[\p{L}_][\p{L}\p{Nd}_]*"""
private val packageLine = Regex("""package $NAME(?:\.$NAME)*""")
private val explicitImport = Regex("""import ($NAME(?:\.$NAME)+)""")
private val headerToken = Regex("""/\*|\*/|//|import\b|as\b|\S""")

// Only recognize a contiguous, unambiguous header. In particular, do not search for
// import lines inside comments or string literals, or merge a prefix of a split block.
private fun importBlock(text: String): ImportBlock? {
    val lines = text.split('\n')
    val first = lines.indexOfFirst { it.isNotBlank() }
    if (first < 0) return null
    val pkg = lines[first].takeIf(packageLine::matches).orEmpty()
    var start = if (pkg.isEmpty()) first else first + 1
    while (start < lines.size && lines[start].isBlank()) start++
    var end = start
    val names = mutableSetOf<String>()
    while (end < lines.size) {
        val match = explicitImport.matchEntire(lines[end]) ?: break
        names += match.groupValues[1]
        end++
    }
    if (pkg.isEmpty() && names.isEmpty()) return null
    if (!endsImportBlock(lines, end)) return null
    return ImportBlock(lines, pkg, start, end, names)
}

// Look through header comments only as far as the next token. An import-like line
// inside a declaration (for example a multiline string) is ordinary body text.
private fun endsImportBlock(lines: List<String>, end: Int): Boolean {
    var depth = 0
    for (index in end until lines.size) {
        for (token in headerToken.findAll(lines[index])) {
            when (token.value) {
                "/*" -> depth++
                "*/" -> if (--depth < 0) return false
                "//" -> if (depth == 0) break
                "import", "as", ".", ";" -> if (depth == 0) return false
                else -> if (depth == 0) return true
            }
        }
    }
    return depth == 0
}
