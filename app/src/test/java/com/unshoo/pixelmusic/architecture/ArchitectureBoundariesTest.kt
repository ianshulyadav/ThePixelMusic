package com.unshoo.pixelmusic.architecture

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM guard tests enforcing key architecture, lifecycle, security, and hygiene invariants
 * established by the full repository audit so regressions fail fast in unit tests.
 */
class ArchitectureBoundariesTest {

    private fun repoRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".")
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").exists() && File(dir, "app/src/main/java").exists()) {
                return dir
            }
            dir = dir.parentFile
        }
        error("Could not locate repository root from user.dir=${System.getProperty("user.dir")}")
    }

    private fun mainKotlinFiles(subpath: String = ""): List<File> {
        val base = File(repoRoot(), "app/src/main/java/com/unshoo/pixelmusic/$subpath")
        if (!base.exists()) return emptyList()
        return base.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
    }

    @Test
    fun noUnguardedDestructiveMigrationInDatabases() {
        val violations = mutableListOf<String>()
        mainKotlinFiles("data/database").forEach { file ->
            val text = file.readText()
            if (text.contains("fallbackToDestructiveMigration") && !text.contains("BuildConfig.DEBUG")) {
                violations += file.relativeTo(repoRoot()).path
            }
        }
        assertTrue(
            "Database classes using fallbackToDestructiveMigration must gate on BuildConfig.DEBUG: $violations",
            violations.isEmpty()
        )
    }

    @Test
    fun noComposableFunctionsInDataModelLayer() {
        val violations = mainKotlinFiles("data/model")
            .filter { it.readText().contains("@Composable") }
            .map { it.relativeTo(repoRoot()).path }
        assertTrue(
            "data/model must not contain @Composable functions: $violations",
            violations.isEmpty()
        )
    }

    @Test
    fun presentationUsesCollectAsStateWithLifecycle() {
        val violations = mutableListOf<String>()
        val pattern = Regex("""\.collectAsState\(""")
        mainKotlinFiles("presentation").forEach { file ->
            file.readLines().forEachIndexed { idx, line ->
                if (pattern.containsMatchIn(line) && !line.trimStart().startsWith("//")) {
                    violations += "${file.relativeTo(repoRoot()).path}:${idx + 1}"
                }
            }
        }
        assertTrue(
            "Use collectAsStateWithLifecycle instead of collectAsState: $violations",
            violations.isEmpty()
        )
    }

    @Test
    fun noRawOkHttpClientAllocationsOutsideAllowedFactories() {
        val allowedFiles = setOf(
            "app/src/main/java/com/unshoo/pixelmusic/di/AppModule.kt",
            // Legacy secondary constructor used only by ExploreViewModelTest.
            "app/src/main/java/com/unshoo/pixelmusic/presentation/viewmodel/ExploreViewModel.kt"
        )
        val root = repoRoot()
        val pattern = Regex("""\bOkHttpClient\(\)""")
        val violations = mutableListOf<String>()
        mainKotlinFiles().forEach { file ->
            val rel = file.relativeTo(root).path.replace(File.separatorChar, '/')
            if (rel in allowedFiles) return@forEach
            file.readLines().forEachIndexed { idx, line ->
                if (pattern.containsMatchIn(line) && !line.trimStart().startsWith("//")) {
                    violations += "$rel:${idx + 1}"
                }
            }
        }
        assertTrue(
            "Inject or share OkHttpClient instead of allocating OkHttpClient(): $violations",
            violations.isEmpty()
        )
    }

    @Test
    fun musicDaoDoesNotSelectAllColumnsFromSongs() {
        val dao = File(repoRoot(), "app/src/main/java/com/unshoo/pixelmusic/data/database/MusicDao.kt")
        val pattern = Regex("""SELECT\s+(songs\.)?\*\s+FROM\s+songs""")
        val violations = dao.readLines().mapIndexedNotNull { idx, line ->
            if (pattern.containsMatchIn(line)) "MusicDao.kt:${idx + 1}" else null
        }
        assertTrue(
            "Use SONG_LIST_PROJECTION / SONG_LIST_QUALIFIED_PROJECTION instead of SELECT * FROM songs: $violations",
            violations.isEmpty()
        )
    }

    @Test
    fun musicServiceDoesNotOverrideGlobalMainThreadExceptionHandler() {
        val service = File(repoRoot(), "app/src/main/java/com/unshoo/pixelmusic/data/service/MusicService.kt")
        val text = service.readText()
        assertTrue(
            "MusicService must use MediaSessionService.Listener instead of overriding Thread.setDefaultUncaughtExceptionHandler",
            !text.contains("setDefaultUncaughtExceptionHandler")
        )
    }

    @Test
    fun exploreCacheFileNameIsSharedAcrossViewModels() {
        val root = repoRoot()
        val explore = File(root, "app/src/main/java/com/unshoo/pixelmusic/presentation/viewmodel/ExploreViewModel.kt").readText()
        val playlist = File(root, "app/src/main/java/com/unshoo/pixelmusic/presentation/viewmodel/PlaylistViewModel.kt").readText()
        assertTrue("ExploreViewModel must define EXPLORE_CACHE_FILE", explore.contains("EXPLORE_CACHE_FILE"))
        assertTrue(
            "PlaylistViewModel must reference ExploreViewModel.EXPLORE_CACHE_FILE instead of a hardcoded stale filename",
            playlist.contains("EXPLORE_CACHE_FILE") && !playlist.contains("explore_cache_v2.json")
        )
    }

    @Test
    fun removedDeadAndDuplicateFilesStayDeleted() {
        val root = repoRoot()
        val deletedPaths = listOf(
            "app/src/main/java/com/unshoo/pixelmusic/data/model/SortOptionTest.kt",
            "app/src/main/java/com/unshoo/pixelmusic/data/stream/CloudStreamProxy.kt",
            "app/src/main/java/com/unshoo/pixelmusic/presentation/library/LibraryTabId.kt",
            "app/src/main/java/com/unshoo/pixelmusic/presentation/screens/RecapScreen.kt",
            "app/src/main/java/com/unshoo/pixelmusic/presentation/screens/QuickFillScreen.kt",
            "app/src/main/java/com/unshoo/pixelmusic/presentation/screens/DelimiterConfigScreen.kt",
            "app/src/main/java/com/unshoo/pixelmusic/presentation/screens/WordDelimiterConfigScreen.kt",
            "app/src/main/java/com/unshoo/pixelmusic/presentation/screens/FilterKeywordsConfigScreen.kt",
            "app/src/main/java/com/unshoo/pixelmusic/presentation/screens/explore/ExplorePreviews.kt",
            "app/src/main/java/com/unshoo/pixelmusic/data/remote/qqmusic/QQMusicEncryptInterceptor.kt"
        )
        val resurrected = deletedPaths.filter { File(root, it).exists() }
        assertTrue("Deleted dead/duplicate files reappeared: $resurrected", resurrected.isEmpty())
    }
}
