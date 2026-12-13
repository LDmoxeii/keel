package com.only4.keel.plugin.pipeline.core.regeneration

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class KotlinDeclarationMergeTest {
    @TempDir lateinit var dir: Path

    private fun merge(base: String, ours: String, theirs: String) =
        MergeSources(ours, base, theirs).mergeKotlin("Example.kt") { inputs ->
            ThreeWayMerger().merge(
                Files.writeString(dir.resolve("left"), inputs.ours),
                Files.writeString(dir.resolve("base"), inputs.base),
                Files.writeString(dir.resolve("right"), inputs.theirs),
            )
        }

    @Test
    fun distinctExplicitSitesMergeButSameSiteCompetes() {
        val base = "package demo\nclass X(val code: Int)\n"
        val getter = base.replace("val", "@get:Mark(2) val")
        for (field in listOf("@field:Mark(1)", "@field:[Mark(1) B]")) {
            val local = base.replace("val", "$field val")
            assertEquals(getter.replace("@get", "$field @get"), merge(base, local, getter).content)
            assertEquals(local.replace(field, "@get:Mark(2) $field"), merge(base, getter, local).content)
            assertTrue(merge(base, local, getter.replace("@get", "@field")).conflictBlocks > 0)
        }
    }

    @Test
    fun importOnlyRebindingCompetesWithChangingTheSameDeclarationOnEitherSide() {
        val base = "package demo\nimport a.Base\nimport a.Mark\n\n@Mark(1)\nclass X : Base()\n"
        for ((name, replacement) in listOf(
            "Base" to base.replace("Base()", "local.Parent()"),
            "Mark" to base.replace("@Mark(1)", "@Mark(2)"),
        )) {
            val rebound = base.replace("import a.$name", "import b.$name")
            assertTrue(merge(base, replacement, rebound).conflictBlocks > 0)
            assertTrue(merge(base, rebound, replacement).conflictBlocks > 0)
        }
    }

    @Test
    fun groupedConstructorAnnotationsStayOnNestedOwners() {
        val base = "package demo\nclass Outer {\n    class Input(val code: Int)\n    class Output(val code: Int)\n}\n"
        val ours = base.replace("Input(val", "Input(@field:[A B(\"x\")] val")
        val theirs = base.replace("(val", "(val id: Long, val")
        val result = merge(base, ours, theirs)
        assertEquals(theirs.replace("Input(val id: Long, val", "Input(val id: Long, @field:[A B(\"x\")] val"), result.content)
        assertEquals(result.content, merge(base, result.content, theirs).content)
    }

    @Test
    fun ambiguousOrCompetingEnhancementsFailWithOriginalSources() {
        val base = "package demo\n\nimport demo.A\n\n@A(1)\nclass X : Company() {\n    val code = 1\n}\n"
        val local = base.replace("val code", "@field:[Check B] val code")
        for ((ours, theirs) in listOf(
            local to base.replace("val code = 1", ""),
            local to base.replace("val code", "val key"),
            local to base.replace("val code", "val code = 2\n    val code"),
            local to base.replace("val code", "@Check(2) val code"),
            base.replace("Company()", "Local()") to base.replace("Company()", "Other()"),
            base.replace("@A(1)", "@A(2)") to base.replace("@A(1)", "@A(3)"),
            local.replace("import demo.A", "import demo.A\nimport mine.Check") to
                base.replace("import demo.A", "import demo.A\nimport other.Check"),
        )) {
            val result = merge(base, ours, theirs)
            assertTrue(result.conflictBlocks > 0, result.content)
            assertTrue(result.content.contains(ours))
            assertTrue(result.content.contains(theirs))
        }
    }

    @Test
    fun parentAndIndependentInterfacesPreserveLocalTrivia() {
        val base = "package demo\nclass X : Company()\n"
        val ours = base.replace("Company()", "Company(), /* custom */ Local")
        val theirs = base.replace("Company()", "Other()")
        assertEquals(ours.replace("Company()", "Other()"), merge(base, ours, theirs).content)
        assertEquals("package demo\nclass X : Other(), Audit\n",
            merge(base, theirs, base.replace("Company()", "Company(), Audit")).content)
    }

    @Test
    fun unrelatedUnsafeImportsKeepTextMerge() {
        val base = "package demo\nimport demo.*\nclass X {\n    val code = 1\n}\n"
        val ours = base.replace("code = 1", "code = 2")
        val theirs = base.replace("class X", "@A class X")
        val textual = ThreeWayMerger().merge(
            Files.writeString(dir.resolve("ours"), ours),
            Files.writeString(dir.resolve("base"), base),
            Files.writeString(dir.resolve("theirs"), theirs),
        )
        assertEquals(textual, merge(base, ours, theirs))
    }
}
