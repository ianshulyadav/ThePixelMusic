package com.unshoo.pixelmusic.presentation.screens

import android.util.LruCache
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.unshoo.pixelmusic.presentation.utils.CardColorExtractor
import com.unshoo.pixelmusic.presentation.viewmodel.ColorSchemePair
import com.unshoo.pixelmusic.ui.theme.LocalPixelMusicDarkTheme
import com.unshoo.pixelmusic.ui.theme.generateColorSchemeFromSeed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// The podium and the first three rows share the same artwork seeds.
private val listenedSchemes = LruCache<Int, ColorSchemePair>(64)

@Composable
internal fun rememberListenedColors(image: String?): ColorScheme {
    val fallback = MaterialTheme.colorScheme
    if (image.isNullOrBlank()) return fallback
    val context = LocalContext.current
    val pair by key(image) {
        produceState(CardColorExtractor.peekColorArgb(image)?.let(listenedSchemes::get)) {
            if (value != null) return@produceState
            val seed = CardColorExtractor.extractColorArgb(context, image) ?: return@produceState
            value = withContext(Dispatchers.Default) {
                listenedSchemes.get(seed) ?: generateColorSchemeFromSeed(Color(seed)).also {
                    listenedSchemes.put(seed, it)
                }
            }
        }
    }
    return (if (LocalPixelMusicDarkTheme.current) pair?.dark else pair?.light) ?: fallback
}
