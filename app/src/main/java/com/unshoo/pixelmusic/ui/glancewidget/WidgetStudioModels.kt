package com.unshoo.pixelmusic.ui.glancewidget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
enum class StudioWidgetSize(
    val label: String,
    val cols: Int,
    val rows: Int,
    val aspectRatio: Float,
) {
    SIZE_4X1("4×1", 4, 1, 3.4f),
    SIZE_2X2("2×2", 2, 2, 1.0f),
    SIZE_4X2("4×2", 4, 2, 2.0f),
    SIZE_4X3("4×3", 4, 3, 1.33f),
    SIZE_4X4("4×4", 4, 4, 1.04f),
}

@Serializable
enum class StudioWidgetStyle(val label: String) {
    EXPRESSIVE("Expressive"),
    LYRICS_FOCUS("Lyrics focus"),
    GIANT_PLAY("Giant play"),
    VINYL("Vinyl"),
    WAVEFORM("Waveform"),
    BENTO("Bento"),
    FULL_ART("Full art"),
    POLAROID("Polaroid"),
}

@Serializable
enum class StudioWidgetShape(
    val label: String,
    val containerRadiusDp: Int,
    val artRadiusDp: Int,
    val buttonRadiusDp: Int,
) {
    ROUNDED("Rounded", 28, 18, 22),
    PILL("Pill", 36, 28, 32),
    SOFT("Soft", 20, 14, 14),
    COMPACT("Compact", 14, 10, 10),
}

@Serializable
enum class StudioWidgetColorMode(val label: String) {
    ALBUM("Album art"),
    DYNAMIC("Dynamic"),
    OBSIDIAN("Obsidian"),
    PAPER("Paper"),
    WARM("Warm"),
}

@Serializable
data class StudioWidgetConfig(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Widget 1",
    val size: StudioWidgetSize = StudioWidgetSize.SIZE_4X3,
    val style: StudioWidgetStyle = StudioWidgetStyle.BENTO,
    val shape: StudioWidgetShape = StudioWidgetShape.ROUNDED,
    val colorMode: StudioWidgetColorMode = StudioWidgetColorMode.OBSIDIAN,
    val showSubtitle: Boolean = true,
)

object WidgetStudioStore {
    private const val PREFS_NAME = "pixelmusic_widget_studio"
    private const val KEY_CONFIGS = "studio_configs_json"
    private const val KEY_BINDINGS = "studio_bindings_json"
    private const val KEY_PENDING_PIN_ID = "studio_pending_pin_id"
    private const val KEY_INITIALIZED = "studio_initialized"

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }

    private val lock = Any()
    private val _configs = MutableStateFlow<List<StudioWidgetConfig>>(emptyList())
    val configs: StateFlow<List<StudioWidgetConfig>> = _configs.asStateFlow()

    @Volatile
    private var loaded = false

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(lock) {
            if (loaded) return
            val sp = prefs(context)
            val initialized = sp.getBoolean(KEY_INITIALIZED, false)
            val raw = sp.getString(KEY_CONFIGS, null)
            val parsed = if (!raw.isNullOrBlank()) {
                runCatching { json.decodeFromString<List<StudioWidgetConfig>>(raw) }.getOrNull()
            } else {
                null
            }
            val list = when {
                parsed != null -> parsed
                !initialized -> {
                    val seed = listOf(
                        StudioWidgetConfig(
                            name = "Widget 1",
                            size = StudioWidgetSize.SIZE_4X4,
                            style = StudioWidgetStyle.BENTO,
                            shape = StudioWidgetShape.ROUNDED,
                            colorMode = StudioWidgetColorMode.OBSIDIAN,
                        )
                    )
                    sp.edit()
                        .putBoolean(KEY_INITIALIZED, true)
                        .putString(KEY_CONFIGS, json.encodeToString(seed))
                        .apply()
                    seed
                }
                else -> emptyList()
            }
            _configs.value = list
            loaded = true
        }
    }

    fun getConfigById(context: Context, id: String?): StudioWidgetConfig? {
        if (id.isNullOrBlank()) return null
        ensureLoaded(context)
        return _configs.value.firstOrNull { it.id == id }
    }

    fun saveConfig(context: Context, config: StudioWidgetConfig) {
        ensureLoaded(context)
        synchronized(lock) {
            val current = _configs.value.toMutableList()
            val idx = current.indexOfFirst { it.id == config.id }
            if (idx >= 0) current[idx] = config else current.add(config)
            _configs.value = current
            prefs(context).edit()
                .putBoolean(KEY_INITIALIZED, true)
                .putString(KEY_CONFIGS, json.encodeToString(current))
                .apply()
        }
    }

    fun deleteConfig(context: Context, id: String) {
        ensureLoaded(context)
        synchronized(lock) {
            val updated = _configs.value.filterNot { it.id == id }
            _configs.value = updated
            val bindings = readBindings(context).filterValues { it != id }
            prefs(context).edit()
                .putString(KEY_CONFIGS, json.encodeToString(updated))
                .putString(KEY_BINDINGS, json.encodeToString(bindings))
                .apply()
        }
    }

    fun nextDefaultName(context: Context): String {
        ensureLoaded(context)
        val existing = _configs.value.map { it.name }.toSet()
        var n = _configs.value.size + 1
        while ("Widget $n" in existing) n++
        return "Widget $n"
    }

    fun setPendingPinConfigId(context: Context, configId: String) {
        prefs(context).edit().putString(KEY_PENDING_PIN_ID, configId).apply()
    }

    fun resolveOrBindConfigForAppWidget(context: Context, appWidgetId: Int): StudioWidgetConfig {
        ensureLoaded(context)
        synchronized(lock) {
            val sp = prefs(context)
            val bindings = readBindings(context).toMutableMap()
            val existingConfigId = bindings[appWidgetId]
            if (existingConfigId != null) {
                val match = _configs.value.firstOrNull { it.id == existingConfigId }
                if (match != null) return match
            }
            val pendingId = sp.getString(KEY_PENDING_PIN_ID, null)
            val pendingConfig = pendingId?.let { id -> _configs.value.firstOrNull { it.id == id } }
            val chosen = pendingConfig ?: _configs.value.lastOrNull() ?: StudioWidgetConfig()
            bindings[appWidgetId] = chosen.id
            sp.edit()
                .putString(KEY_BINDINGS, json.encodeToString(bindings))
                .apply {
                    if (pendingConfig != null) remove(KEY_PENDING_PIN_ID)
                }
                .apply()
            return chosen
        }
    }

    fun unbindAppWidget(context: Context, appWidgetId: Int) {
        synchronized(lock) {
            val bindings = readBindings(context).toMutableMap()
            if (bindings.remove(appWidgetId) != null) {
                prefs(context).edit().putString(KEY_BINDINGS, json.encodeToString(bindings)).apply()
            }
        }
    }

    private fun readBindings(context: Context): Map<Int, String> {
        val raw = prefs(context).getString(KEY_BINDINGS, null) ?: return emptyMap()
        return runCatching { json.decodeFromString<Map<Int, String>>(raw) }.getOrDefault(emptyMap())
    }
}

fun pinStudioWidgetToHomeScreen(context: Context, config: StudioWidgetConfig): Boolean {
    val manager = AppWidgetManager.getInstance(context)
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !manager.isRequestPinAppWidgetSupported) {
        Toast.makeText(
            context,
            "Long-press your Home screen and add PixelMusic Studio widget.",
            Toast.LENGTH_LONG
        ).show()
        return false
    }
    WidgetStudioStore.saveConfig(context, config)
    WidgetStudioStore.setPendingPinConfigId(context, config.id)
    val provider = ComponentName(context, StudioGlanceWidgetReceiver::class.java)
    val requested = manager.requestPinAppWidget(provider, null, null)
    if (!requested) {
        Toast.makeText(
            context,
            "Launcher did not accept widget pin. Add PixelMusic Studio from the widget picker.",
            Toast.LENGTH_LONG
        ).show()
    }
    return requested
}

fun notifyStudioWidgetsUpdated(context: Context) {
    val intent = Intent(context, WidgetUpdateReceiver::class.java).apply {
        action = "com.unshoo.pixelmusic.ACTION_WIDGET_UPDATE_PLAYBACK_STATE"
    }
    context.sendBroadcast(intent)
    com.unshoo.pixelmusic.data.service.MusicService.requestImmediateWidgetSync()
}
