package com.only4.keel.regeneration

import java.nio.file.Files
import java.nio.file.Path

data class MergeResult(
    val content: String,
    val conflictBlocks: Int,
)

/**
 * `git merge-file --diff3` 的薄封装。冲突是数据：非零退出返回冲突块数，不抛异常。
 */
class ThreeWayMerger {
    fun merge(ours: Path, base: Path, theirs: Path): MergeResult {
        val process = ProcessBuilder(
            "git",
            "merge-file",
            "--diff3",
            "-L",
            "keel:ours",
            "-L",
            "keel:base",
            "-L",
            "keel:theirs",
            ours.toString(),
            base.toString(),
            theirs.toString(),
        ).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val exit = process.waitFor()
        if (exit < 0 || exit > 127) {
            throw IllegalStateException("git merge-file failed with exit $exit: $output")
        }
        return MergeResult(Files.readString(ours, Charsets.UTF_8), exit)
    }
}

object ConflictMarkerScanner {
    private val labelledMarkers = listOf("<<<<<<<", "|||||||", ">>>>>>>")

    fun hasMarkers(content: String): Boolean = content.lineSequence().any { line ->
        val trimmed = line.trim()
        trimmed == "=======" || labelledMarkers.any { marker ->
            trimmed.startsWith(marker) && (trimmed.length == marker.length || trimmed[marker.length].isWhitespace())
        }
    }

    fun hasMarkers(path: Path): Boolean =
        Files.isRegularFile(path) && hasMarkers(Files.readString(path, Charsets.UTF_8))
}
