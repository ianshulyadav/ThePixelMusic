package com.unshoo.pixelmusic.presentation.viewmodel

import android.net.Uri
import android.content.ComponentCallbacks2
import android.os.Trace
import android.util.Log
import androidx.compose.ui.graphics.Color
import com.unshoo.pixelmusic.data.preferences.AlbumArtColorAccuracy
import com.unshoo.pixelmusic.data.preferences.AlbumArtPaletteStyle
import com.unshoo.pixelmusic.data.preferences.ThemePreferencesRepository
import com.unshoo.pixelmusic.ui.theme.DarkColorScheme
import com.unshoo.pixelmusic.ui.theme.clearExtractedColorCache
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ThemeStateHolder @Inject constructor(
    private val colorSchemeProcessor: ColorSchemeProcessor,
    private val themePreferencesRepository: ThemePreferencesRepository
) {

    private var scope: CoroutineScope? = null
    @Volatile
    private var currentPaletteStyle: AlbumArtPaletteStyle = AlbumArtPaletteStyle.default
    @Volatile
    private var currentPaletteAccuracy: Int = AlbumArtColorAccuracy.DEFAULT

    private val _currentAlbumArtColorSchemePair = MutableStateFlow<ColorSchemePair?>(null)
    val currentAlbumArtColorSchemePair: StateFlow<ColorSchemePair?> = _currentAlbumArtColorSchemePair.asStateFlow()
    private val _currentAlbumArtUri = MutableStateFlow<String?>(null)
    val currentAlbumArtUri: StateFlow<String?> = _currentAlbumArtUri.asStateFlow()

    private val _lavaLampColors = MutableStateFlow<ImmutableList<Color>>(persistentListOf())
    val lavaLampColors: StateFlow<ImmutableList<Color>> = _lavaLampColors.asStateFlow()

    private val playerThemePreference = themePreferencesRepository.playerThemePreferenceFlow

    private val _activePlayerColorSchemePair = MutableStateFlow<ColorSchemePair?>(null)
    val activePlayerColorSchemePair: StateFlow<ColorSchemePair?> = _activePlayerColorSchemePair.asStateFlow()

    fun initialize(scope: CoroutineScope) {
        this.scope = scope

        // Drive activePlayerColorSchemePair from the proper lifecycle-scoped coroutine
        // instead of the orphaned placeholder CoroutineScope used during field initialisation.
        scope.launch {
            combine(playerThemePreference, _currentAlbumArtColorSchemePair) { playerPref, albumScheme ->
                when (playerPref) {
                    com.unshoo.pixelmusic.data.preferences.ThemePreference.ALBUM_ART -> albumScheme
                    else -> null
                }
            }.collect { _activePlayerColorSchemePair.value = it }
        }

        scope.launch {
            combine(
                themePreferencesRepository.albumArtPaletteStyleFlow,
                themePreferencesRepository.albumArtColorAccuracyFlow
            ) { style, accuracy -> style to accuracy }
                .collect { (style, accuracy) ->
                    val paletteChanged =
                        currentPaletteStyle != style || currentPaletteAccuracy != accuracy
                    currentPaletteStyle = style
                    currentPaletteAccuracy = accuracy

                    if (!paletteChanged) return@collect

                    val uri = _currentAlbumArtUri.value ?: return@collect
                    val refreshedScheme = colorSchemeProcessor.getOrGenerateColorScheme(
                        albumArtUri = uri,
                        paletteStyle = style,
                        colorAccuracyLevel = accuracy
                    )
                    _currentAlbumArtColorSchemePair.value = refreshedScheme
                    synchronized(individualSchemesLock) {
                        individualAlbumColorSchemes[uri]
                    }?.value = refreshedScheme
                }
        }

        scope.launch {
            activePlayerColorSchemePair.collect { schemePair ->
                 updateLavaLampColors(schemePair)
            }
        }
    }

    /**
     * Art URI of the newest non-preload request. Several callers start extractions concurrently
     * on a song change; a slow one for the PREVIOUS song used to finish last and overwrite the
     * new song's colours (the player then kept the old/green scheme). Only the newest wins now.
     */
    @Volatile
    private var latestRequestedArtUri: String? = null

    suspend fun extractAndGenerateColorScheme(albumArtUriAsUri: Uri?, currentSongUriString: String?, isPreload: Boolean = false) {
        Trace.beginSection("ThemeStateHolder.extractAndGenerateColorScheme")
        try {
            if (albumArtUriAsUri == null) {
                if (!isPreload && currentSongUriString == null) {
                    latestRequestedArtUri = null
                    _currentAlbumArtColorSchemePair.value = null
                    _currentAlbumArtUri.value = null
                }
                return
            }

            val uriString = albumArtUriAsUri.toString()
            if (!isPreload && currentSongUriString == uriString) {
                latestRequestedArtUri = uriString
            }
            if (!isPreload && _currentAlbumArtUri.value == uriString && _currentAlbumArtColorSchemePair.value != null) {
                return
            }
            // Use the optimized ColorSchemeProcessor with LRU cache
            var schemePair = colorSchemeProcessor.getOrGenerateColorScheme(
                albumArtUri = uriString,
                paletteStyle = currentPaletteStyle,
                colorAccuracyLevel = currentPaletteAccuracy
            )
            if (schemePair == null && !isPreload) {
                // The art often isn't downloadable yet at the instant the track changes. One
                // retry (bypassing caches) instead of leaving the player on the fallback palette.
                kotlinx.coroutines.delay(600L)
                if (latestRequestedArtUri == uriString) {
                    schemePair = colorSchemeProcessor.getOrGenerateColorScheme(
                        albumArtUri = uriString,
                        paletteStyle = currentPaletteStyle,
                        colorAccuracyLevel = currentPaletteAccuracy,
                        forceRefresh = true
                    )
                }
            }

            if (!isPreload && currentSongUriString == uriString && latestRequestedArtUri == uriString) {
                _currentAlbumArtColorSchemePair.value = schemePair
                _currentAlbumArtUri.value = uriString
                if (schemePair != null) {
                    synchronized(individualSchemesLock) {
                        individualAlbumColorSchemes
                            .getOrPut(uriString) { MutableStateFlow(schemePair) }
                            .value = schemePair
                    }
                }
            }
        } catch (e: Exception) {
            if (!isPreload && albumArtUriAsUri != null && currentSongUriString == albumArtUriAsUri.toString()) {
                _currentAlbumArtColorSchemePair.value = null
                _currentAlbumArtUri.value = null
            }
        } finally {
            Trace.endSection()
        }
    }

    private fun updateLavaLampColors(schemePair: ColorSchemePair?) {
        val schemeForLava = schemePair?.dark ?: DarkColorScheme
        _lavaLampColors.update {
            listOf(schemeForLava.primary, schemeForLava.secondary, schemeForLava.tertiary).distinct().toImmutableList()
        }
    }

    // LRU Cache for individual album schemes — guarded by individualSchemesLock because
    // access-ordered LinkedHashMap mutates internal links on every get().
    private val individualSchemesLock = Any()
    private val individualAlbumColorSchemes = object : LinkedHashMap<String, MutableStateFlow<ColorSchemePair?>>(
        32, 0.75f, true
    ) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, MutableStateFlow<ColorSchemePair?>>?): Boolean {
            return size > 96
        }
    }

    private val emptyAlbumColorScheme = MutableStateFlow<ColorSchemePair?>(null).asStateFlow()
    private val pendingAlbumColorSchemeLock = Any()
    private val pendingAlbumColorSchemeTargets = mutableMapOf<String, MutableSet<MutableStateFlow<ColorSchemePair?>>>()

    private fun requestAlbumColorSchemeGeneration(
        uriString: String,
        targetFlow: MutableStateFlow<ColorSchemePair?>
    ) {
        if (uriString.isBlank()) return

        val shouldStartRequest = synchronized(pendingAlbumColorSchemeLock) {
            val existingTargets = pendingAlbumColorSchemeTargets[uriString]
            if (existingTargets != null) {
                existingTargets.add(targetFlow)
                false
            } else {
                pendingAlbumColorSchemeTargets[uriString] = mutableSetOf(targetFlow)
                true
            }
        }

        if (!shouldStartRequest) return

        val requestScope = scope
        if (requestScope == null) {
            synchronized(pendingAlbumColorSchemeLock) {
                pendingAlbumColorSchemeTargets.remove(uriString)
            }
            return
        }

        requestScope.launch(Dispatchers.IO) {
            var scheme: ColorSchemePair? = null
            try {
                scheme = colorSchemeProcessor.getOrGenerateColorScheme(
                    albumArtUri = uriString,
                    paletteStyle = currentPaletteStyle,
                    colorAccuracyLevel = currentPaletteAccuracy
                )
                if (scheme == null) {
                    // Retry once bypassing caches in case artwork was not yet ready.
                    kotlinx.coroutines.delay(500L)
                    scheme = colorSchemeProcessor.getOrGenerateColorScheme(
                        albumArtUri = uriString,
                        paletteStyle = currentPaletteStyle,
                        colorAccuracyLevel = currentPaletteAccuracy,
                        forceRefresh = true
                    )
                }
            } catch (_: Exception) {
                // Ignore or log
            } finally {
                val targets = synchronized(pendingAlbumColorSchemeLock) {
                    pendingAlbumColorSchemeTargets.remove(uriString)?.toList().orEmpty()
                }
                if (scheme != null) {
                    targets.forEach { it.value = scheme }
                }
            }
        }
    }

    fun getAlbumColorSchemeFlow(
        uriString: String,
        eager: Boolean = true
    ): StateFlow<ColorSchemePair?> {
        if (uriString.isBlank()) return emptyAlbumColorScheme

        val currentMatch = _currentAlbumArtColorSchemePair.value
            ?.takeIf { _currentAlbumArtUri.value == uriString }
        val (flow, needsGeneration) = synchronized(individualSchemesLock) {
            val existing = individualAlbumColorSchemes[uriString]
            if (existing != null) {
                if (existing.value == null && currentMatch != null) {
                    existing.value = currentMatch
                }
                existing to (eager && existing.value == null)
            } else {
                val created = MutableStateFlow(currentMatch)
                individualAlbumColorSchemes[uriString] = created
                created to (eager && currentMatch == null)
            }
        }

        if (needsGeneration) {
            requestAlbumColorSchemeGeneration(uriString, flow)
        }

        return flow.asStateFlow()
    }

    fun ensureAlbumColorScheme(uriString: String) {
        if (uriString.isBlank()) return

        val targetFlow = synchronized(individualSchemesLock) {
            individualAlbumColorSchemes[uriString]
                ?: MutableStateFlow<ColorSchemePair?>(null).also { individualAlbumColorSchemes[uriString] = it }
        }

        if (targetFlow.value != null) return
        requestAlbumColorSchemeGeneration(uriString, targetFlow)
    }
    
    suspend fun getOrGenerateColorScheme(uriString: String): ColorSchemePair? {
         return colorSchemeProcessor.getOrGenerateColorScheme(
             albumArtUri = uriString,
             paletteStyle = currentPaletteStyle,
             colorAccuracyLevel = currentPaletteAccuracy
         )
    }

    suspend fun forceRegenerateColorScheme(
        uriString: String?,
        regenerateAllStyles: Boolean = false
    ) {
         if (uriString == null) {
             _currentAlbumArtColorSchemePair.value = null
             _currentAlbumArtUri.value = null
             return
         }

         Log.d("ThemeStateHolder", "forceRegenerateColorScheme called for: $uriString")
         Log.d("ThemeStateHolder", "Current tracked global URI: ${_currentAlbumArtUri.value}")
         
         colorSchemeProcessor.invalidateScheme(uriString)

         val newScheme = if (regenerateAllStyles) {
             var selectedStyleScheme: ColorSchemePair? = null
             AlbumArtPaletteStyle.entries.forEach { style ->
                 val generated = colorSchemeProcessor.getOrGenerateColorScheme(
                     albumArtUri = uriString,
                     paletteStyle = style,
                     colorAccuracyLevel = currentPaletteAccuracy,
                     forceRefresh = true
                 )
                 if (style == currentPaletteStyle) {
                     selectedStyleScheme = generated
                 }
             }
             selectedStyleScheme
         } else {
             colorSchemeProcessor.getOrGenerateColorScheme(
                 albumArtUri = uriString,
                 paletteStyle = currentPaletteStyle,
                 colorAccuracyLevel = currentPaletteAccuracy,
                 forceRefresh = true
             )
         }

         // Iterate if there is an active flow for this URI and update it
         val activeFlow = synchronized(individualSchemesLock) {
             individualAlbumColorSchemes[uriString]
         }
         if (activeFlow != null) {
             activeFlow.value = newScheme
         }
         
         // Also update the main current album art scheme if it matches the one we are tracking
         // We use equality check. If they are the same string object or equal content.
         if (_currentAlbumArtUri.value == uriString) {
             Log.d("ThemeStateHolder", "Updating global color scheme flow directly.")
             _currentAlbumArtColorSchemePair.value = newScheme
         } else {
             Log.d("ThemeStateHolder", "Global URI did not match. Skipping global update.")
         }
    }

    @Suppress("DEPRECATION")
    fun trimMemory(level: Int) {
        colorSchemeProcessor.clearMemoryCache()
        clearExtractedColorCache()

        if (
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
            level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
        ) {
            synchronized(individualSchemesLock) {
                individualAlbumColorSchemes.clear()
            }
        }

        if (
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
            level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE
        ) {
            synchronized(pendingAlbumColorSchemeLock) {
                pendingAlbumColorSchemeTargets.clear()
            }
        }
    }

    fun onCleared() {
        scope = null
    }
}

