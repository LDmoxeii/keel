package com.only4.keel.plugin.pipeline.core.regeneration

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class ContractDeclarationTest {
    @Test
    fun sameNamedNestedRequestAndResponseFieldsStayDistinct(@TempDir dir: Path) {
        val base = """
            package demo
            import demo.Marker

            object Call {
                data class Request(val item: Item) : Marker<Response> {
                    data class Item(val code: String)
                }
                data class Response(val item: Item) {
                    data class Item(val code: String)
                }
            }
        """.trimIndent()
        val ours = base.replace("import demo.Marker", "import demo.Marker\nimport project.Check")
            .replaceFirst("data class Item", "@Check data class Item")
            .replaceFirst("val code", "@field:Check(1) val code")
            .replace("Response(val", "Response(@param:Check(2) val")
        val theirs = base.replace("import demo.Marker", "import demo.Marker\nimport demo.Value")
            .replace("val code: String", "val name: String, val code: Value")
        assertNull(contractDifference(base, ours, endpoint = false))
        fun merge(incoming: String) = MergeSources(ours, base, incoming).mergeKotlin("Call.kt") { inputs ->
            ThreeWayMerger().merge(
                Files.writeString(dir.resolve("local"), inputs.ours),
                Files.writeString(dir.resolve("base"), inputs.base),
                Files.writeString(dir.resolve("next"), inputs.theirs),
            )
        }
        val result = merge(theirs)
        assertEquals(0, result.conflictBlocks, result.content)
        assertNull(contractDifference(theirs, result.content, endpoint = false))
        assertTrue("import demo.Value\nimport project.Check" in result.content)
        assertTrue("@Check data class Item(val name: String, @field:Check(1) val code: Value)" in result.content)
        assertTrue("Response(@param:Check(2) val item: Item)" in result.content)
        assertFalse("@field:" in result.content.substringAfter("data class Response"))
        val removed = merge(theirs.replaceFirst(", val code: Value", ""))
        assertTrue(removed.conflictBlocks > 0 && "Call.Request.Item.code" in removed.content)
    }
}
