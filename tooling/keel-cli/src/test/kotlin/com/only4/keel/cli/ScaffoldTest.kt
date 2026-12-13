package com.only4.keel.cli

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class ScaffoldTest {
    @Test
    fun helpNeedsNoProject() {
        val help = CliTestSupport.run("new", "--help")
        val short = CliTestSupport.run("new", "-h")
        for (result in listOf(help, short)) {
            assertEquals(0, result.exit)
            assertEquals("", result.stderr)
            assertEquals(help.stdout, result.stdout)
        }
        for (text in listOf("--artifact", "--group", "--package", "--name", "com.<artifact>",
            "contract / domain / application / adapter / start", "build.gradle.kts", "keel new --project shop-api")) {
            assertTrue(text in help.stdout, text)
        }
    }

    @Test
    fun malformedOptionsNeverCreateTarget(@TempDir parent: Path) {
        val target = parent.resolve("shop").toString()
        for (suffix in listOf(
            listOf("--unknown"), listOf("--project", target), listOf("--name"),
            listOf("--name", "-h"), listOf("--help"), listOf("--artifact", "Bad"),
            listOf("--group", "a..b"), listOf("--package", "com.class"),
        )) {
            assertThrows(KeelUsageException::class.java) {
                scaffold(listOf("--project", target) + suffix, System.out)
            }
            Files.list(parent).use { assertEquals(0L, it.count()) }
        }
    }

    @Test
    fun nonEmptyTargetIsUntouched(@TempDir parent: Path) {
        val target = Files.createDirectory(parent.resolve("shop"))
        val existing = Files.writeString(target.resolve("keel.yaml"), "keep")
        val error = assertThrows(KeelUsageException::class.java) {
            scaffold(listOf("--project", target.toString()), System.out)
        }
        assertTrue(error.message.orEmpty().contains(target.toString()))
        Files.list(target).use { assertEquals(listOf(existing), it.toList()) }
        assertEquals("keep", Files.readString(existing))
    }
}
