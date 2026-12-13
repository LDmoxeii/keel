package com.only4.keel.plugin.pipeline.core.regeneration

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class KotlinImportMergeTest {
    private val base = "package demo\n\nimport demo.Base\n\nclass Sample\n"
    private val ours = base.replace("import demo.Base", "import local.Left\nimport demo.Base")
    private val theirs = base.replace("import demo.Base", "import other.Right\nimport demo.Base")

    @Test
    fun `align only additions even when the original header had no imports`() {
        val empty = "package demo\n\nclass Sample\n"
        val left = ours.replace("class Sample", "class Sample // keep this import comment")
        val right = theirs.replace("class Sample", "class Sample(val id: Int)")
        val normalized = MergeSources(left, empty, right).alignImports("Sample.kt")
        val union = "import demo.Base\nimport local.Left\nimport other.Right"
        assertEquals("package demo\n\n$union\n\nclass Sample // keep this import comment\n", normalized.ours)
        assertEquals("package demo\n\n$union\n\nclass Sample(val id: Int)\n", normalized.theirs)
        assertEquals("package demo\n\n$union\nclass Sample\n", normalized.base)
    }

    @Test
    fun `identical additions deduplicate and chained calls in the body are not imports`() {
        val body = "class Sample {\n    val value = source\n        .toString()\n}"
        val left = ours.replace("class Sample", body)
        val right = theirs.replace("import demo.Base", "import demo.Base\nimport local.Left")
        val merged = MergeSources(left, base, right).alignImports("Sample.kt")
        assertEquals("package demo\n\nimport demo.Base\nimport local.Left\nimport other.Right\n\n$body\n", merged.ours)
    }

    @Test
    fun `unrecognized or destructive imports pass all original sides through unchanged`() {
        val unsafe = listOf(
            ours.replace("local.Left", "local.Right"),
            ours.replace("local.Left", "local.Left as Alias"),
            ours.replace("local.Left", "local.*"),
            ours.replace("local.Left", "local.`when`"),
            ours.replace("import demo.Base\n", ""),
            ours.replace("demo.Base", "different.Base"),
            ours.replace("local.Left", "local.Left // explanation"),
            ours.replace("local.Left", "local.Left\n// group"),
            ours.replace("local.Left", "local.Left\n/* group\n   /* inner */\n   more */"),
            ours.replace("demo.Base", "demo.Base\n/* binding */ import local.Right"),
            ours.replace("demo.Base", "demo.Base\n as Alias"),
            ours.replace("demo.Base", "demo.Base\n /* note */ as Alias"),
            ours.replace("demo.Base", "demo.Base\n .Member"),
            ours.replace("package demo", "package renamed"),
            "/*\n$ours*/",
            base,
        )
        for (candidate in unsafe) {
            val inputs = MergeSources(candidate, base, theirs)
            assertSame(inputs, inputs.alignImports("Sample.kt"), candidate)
        }
        val inputs = MergeSources(ours, base, theirs)
        assertSame(inputs, inputs.alignImports("Sample.java"))
        assertSame(inputs, inputs.alignImports("build.gradle.kts"))
    }
}
