package com.unshoo.pixelmusic.data.remote.youtube

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.nio.file.Files

class ExoCacheMigrationTest {

    @Test
    fun movesLegacyCacheIntoNoBackupDirectoryAndRemovesLegacy() {
        val root = Files.createTempDirectory("exocache-migrate-test").toFile()
        try {
            val legacy = root.resolve("cache/exoplayer")
            legacy.mkdirs()
            legacy.resolve("1234.uid").writeText("uid")
            val chunk = legacy.resolve("0/chunk.exo")
            chunk.parentFile?.mkdirs()
            chunk.writeText("audio-bytes")

            val target = root.resolve("no_backup/exoplayer")
            assertTrue(ExoCache.migrateLegacyCacheDir(legacy, target))
            assertFalse(legacy.exists())
            assertEquals("uid", target.resolve("1234.uid").readText())
            assertEquals("audio-bytes", target.resolve("0/chunk.exo").readText())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun keepsPopulatedTargetAndRemovesStaleLegacy() {
        val root = Files.createTempDirectory("exocache-migrate-existing").toFile()
        try {
            val legacy = root.resolve("cache/exoplayer").apply { mkdirs() }
            legacy.resolve("old.exo").writeText("old")
            val target = root.resolve("no_backup/exoplayer").apply { mkdirs() }
            target.resolve("new.exo").writeText("new")

            assertFalse(ExoCache.migrateLegacyCacheDir(legacy, target))
            assertFalse(legacy.exists())
            assertEquals("new", target.resolve("new.exo").readText())
            assertFalse(target.resolve("old.exo").exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun replacesEmptyTargetAndNoOpsWhenLegacyMissing() {
        val root = Files.createTempDirectory("exocache-migrate-empty").toFile()
        try {
            val legacy = root.resolve("cache/exoplayer")
            val target = root.resolve("no_backup/exoplayer")
            assertFalse(ExoCache.migrateLegacyCacheDir(legacy, target))

            legacy.mkdirs()
            legacy.resolve("data.exo").writeText("ok")
            target.mkdirs()
            assertTrue(ExoCache.migrateLegacyCacheDir(legacy, target))
            assertFalse(legacy.exists())
            assertEquals("ok", target.resolve("data.exo").readText())
        } finally {
            root.deleteRecursively()
        }
    }
}
