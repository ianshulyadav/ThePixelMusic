package com.unshoo.pixelmusic.ui.glancewidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.View
import android.widget.RemoteViews
import com.unshoo.pixelmusic.MainActivity
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.model.PlayerInfo
import com.unshoo.pixelmusic.data.service.MusicService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

internal enum class MusicWidget(
    val provider: Class<out MusicProvider>,
    val label: Int,
    val layout: Int,
    val columns: Int,
    val rows: Int,
    val actions: Set<Int>,
    val hasArt: Boolean = false,
    val hasArtist: Boolean = false,
    val hasBranding: Boolean = false,
    val hasDeviceBadge: Boolean = false,
    val hasEmptyLogo: Boolean = false,
) {
    Bloom(
        BloomProvider::class.java, R.string.pm_bloom, R.layout.pm_bloom, 2, 2,
        setOf(R.id.pm_play, R.id.pm_heart, R.id.pm_next),
        hasArt = true, hasEmptyLogo = true,
    ),
    Petal(
        PetalProvider::class.java, R.string.pm_petal, R.layout.pm_petal, 1, 1,
        setOf(R.id.pm_play),
    ),
    Mini(
        MiniProvider::class.java, R.string.pm_mini, R.layout.pm_mini, 2, 1,
        transport,
    ),
    Ribbon(
        RibbonProvider::class.java, R.string.pm_ribbon, R.layout.pm_ribbon, 4, 1,
        setOf(R.id.pm_play, R.id.pm_heart, R.id.pm_next),
        hasArt = true, hasArtist = true, hasEmptyLogo = true,
    ),
    Deck(
        DeckProvider::class.java, R.string.pm_deck, R.layout.pm_deck, 4, 2,
        transport + R.id.pm_repeat,
        hasArt = true, hasArtist = true, hasBranding = true, hasDeviceBadge = true,
    ),
    Controls(
        ControlsProvider::class.java, R.string.pm_controls, R.layout.pm_controls, 4, 1,
        transport,
    ),
    Poster(
        PosterProvider::class.java, R.string.pm_poster, R.layout.pm_poster, 3, 3,
        transport,
        hasArt = true, hasArtist = true, hasBranding = true, hasDeviceBadge = true,
    ),
    Frame(
        FrameProvider::class.java, R.string.pm_frame, R.layout.pm_frame, 3, 2,
        transport,
        hasArt = true, hasArtist = true, hasEmptyLogo = true,
    ),
    Tile(
        TileProvider::class.java, R.string.pm_tile, R.layout.pm_tile, 2, 2,
        transport,
        hasArt = true, hasEmptyLogo = true,
    ),
    Carousel(
        CarouselProvider::class.java, R.string.pm_carousel, R.layout.pm_carousel, 4, 2,
        setOf(R.id.pm_play, R.id.pm_prev, R.id.pm_next),
        hasArt = true, hasArtist = true, hasEmptyLogo = true,
    ),
    Vinyl(
        VinylProvider::class.java, R.string.pm_vinyl, R.layout.pm_vinyl, 2, 2,
        setOf(R.id.pm_play),
        hasArt = true, hasArtist = true,
    ),
    Disc(
        DiscProvider::class.java, R.string.pm_disc, R.layout.pm_disc, 4, 1,
        setOf(R.id.pm_play, R.id.pm_prev, R.id.pm_next),
        hasArt = true, hasArtist = true, hasDeviceBadge = true, hasEmptyLogo = true,
    );

    fun component(context: Context) = ComponentName(context, provider)
}

private val transport = setOf(R.id.pm_play, R.id.pm_prev, R.id.pm_next, R.id.pm_heart)
private val controls = mapOf(
    R.id.pm_play to PlayerActions.PLAY_PAUSE,
    R.id.pm_prev to PlayerActions.PREVIOUS,
    R.id.pm_next to PlayerActions.NEXT,
    R.id.pm_heart to PlayerActions.FAVORITE,
    R.id.pm_repeat to PlayerActions.REPEAT,
)

class BloomProvider : MusicProvider()
class PetalProvider : MusicProvider()
class MiniProvider : MusicProvider()
class RibbonProvider : MusicProvider()
class DeckProvider : MusicProvider()
class ControlsProvider : MusicProvider()
class PosterProvider : MusicProvider()
class FrameProvider : MusicProvider()
class TileProvider : MusicProvider()
class CarouselProvider : MusicProvider()
class VinylProvider : MusicProvider()
class DiscProvider : MusicProvider()

abstract class MusicProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val design = MusicWidget.entries.first { it.provider == javaClass }
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                MusicWidgets.restore(context.applicationContext, design, ids)
                withContext(Dispatchers.Main) { MusicService.requestImmediateWidgetSync() }
            } catch (e: Exception) {
                Timber.w(e, "Unable to restore %s", design)
            } finally {
                pending.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, manager, appWidgetId, newOptions)
        val design = MusicWidget.entries.first { it.provider == javaClass }
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                MusicWidgets.invalidateWidget(appWidgetId)
                MusicWidgets.restore(context.applicationContext, design, intArrayOf(appWidgetId))
            } catch (e: Exception) {
                Timber.w(e, "Unable to resize %s", design)
            } finally {
                pending.finish()
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        appWidgetIds.forEach(MusicWidgets::invalidateWidget)
    }
}

class WidgetControlReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val command = intent.action ?: return
        if (command !in controls.values) return
        val service = Intent(context, MusicService::class.java).setAction(command)
        try {
            try {
                context.startService(service)
            } catch (_: IllegalStateException) {
                service.putExtra(MusicService.EXTRA_FORCE_FOREGROUND_ON_START, true)
                context.startForegroundService(service)
            }
        } catch (e: RuntimeException) {
            Timber.w(e, "Widget control unavailable")
        }
    }
}

internal object MusicWidgets {
    // Serialize pin/restore/resize and playback delivery so a stale restore cannot overwrite a track change.
    private val delivery = Mutex()
    private val covers = android.util.LruCache<String, Bitmap>(12)
    private val lastVisualKeys = HashMap<Int, String>()
    private val lastArtBitmaps = HashMap<Int, Bitmap>()
    private val lastBackdropBitmaps = HashMap<Int, Bitmap>()
    private val lastArtKeys = HashMap<Int, String>()
    private val crossfadeJobs = HashMap<Int, Job>()
    private val haloScope = CoroutineScope(Dispatchers.Main.immediate)
    private var haloFadeJob: Job? = null
    @Volatile
    private var lastBloomHaloVisible: Boolean? = null

    @Volatile
    private var lastDeckPalette: WidgetResolvedPalette? = null

    private fun startArtCrossfade(
        context: Context,
        design: MusicWidget,
        appWidgetId: Int,
        includeBackdrop: Boolean,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        crossfadeJobs.remove(appWidgetId)?.cancel()
        val manager = AppWidgetManager.getInstance(context)
        crossfadeJobs[appWidgetId] = haloScope.launch {
            val steps = 8
            for (i in 1..steps) {
                delay(40L)
                val t = i.toFloat() / steps
                val eased = t * t * (3f - 2f * t)
                runCatching {
                    val frame = RemoteViews(context.packageName, design.layout)
                    frame.setFloat(R.id.pm_art, "setAlpha", eased)
                    if (includeBackdrop) {
                        frame.setFloat(R.id.pm_art_bg, "setAlpha", eased)
                    }
                    if (i == steps) {
                        frame.setViewVisibility(R.id.pm_art_prev, View.GONE)
                        if (includeBackdrop) {
                            frame.setViewVisibility(R.id.pm_art_bg_prev, View.GONE)
                        }
                    }
                    manager.partiallyUpdateAppWidget(appWidgetId, frame)
                }
            }
            crossfadeJobs.remove(appWidgetId)
        }
    }

    private fun animateBloomHalo(context: Context, show: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        if (lastBloomHaloVisible == show) return
        lastBloomHaloVisible = show
        haloFadeJob?.cancel()
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(MusicWidget.Bloom.component(context))
        if (ids.isEmpty()) return
        haloFadeJob = haloScope.launch {
            val steps = 8
            val start = if (show) 0f else 1f
            val end = if (show) 1f else 0f
            if (show) {
                runCatching {
                    val init = RemoteViews(context.packageName, R.layout.pm_bloom)
                    init.setViewVisibility(R.id.pm_art_halo_a, View.VISIBLE)
                    init.setViewVisibility(R.id.pm_art_halo_b, View.VISIBLE)
                    init.setFloat(R.id.pm_art_halo_a, "setAlpha", 0f)
                    init.setFloat(R.id.pm_art_halo_b, "setAlpha", 0f)
                    manager.partiallyUpdateAppWidget(ids, init)
                }
            }
            for (i in 1..steps) {
                delay(48L)
                val t = i.toFloat() / steps
                val eased = t * t * (3f - 2f * t)
                val alpha = start + (end - start) * eased
                runCatching {
                    val frame = RemoteViews(context.packageName, R.layout.pm_bloom)
                    frame.setFloat(R.id.pm_art_halo_a, "setAlpha", alpha)
                    frame.setFloat(R.id.pm_art_halo_b, "setAlpha", alpha)
                    if (!show && i == steps) {
                        frame.setViewVisibility(R.id.pm_art_halo_a, View.GONE)
                        frame.setViewVisibility(R.id.pm_art_halo_b, View.GONE)
                    }
                    manager.partiallyUpdateAppWidget(ids, frame)
                }
            }
        }
    }

    fun invalidateWidget(appWidgetId: Int) {
        synchronized(lastVisualKeys) {
            lastVisualKeys.remove(appWidgetId)
            lastArtBitmaps.remove(appWidgetId)
            lastBackdropBitmaps.remove(appWidgetId)
            lastArtKeys.remove(appWidgetId)
        }
        haloScope.launch { crossfadeJobs.remove(appWidgetId)?.cancel() }
    }

    // Only the seeker track + gliding knob position change. Keep artwork, titles and intents out.
    fun updateProgress(context: Context, ids: IntArray, position: Long, duration: Long): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        val palette = lastDeckPalette ?: return false
        return try {
            val current = manager.getAppWidgetIds(MusicWidget.Deck.component(context))
            val active = ids.filter { it in current }
            if (active.isEmpty()) return false
            val progress = widgetProgress(position, duration) / 1000f
            for (id in active) {
                val (cellW, _) = resolveCellDp(manager.getAppWidgetOptions(id), MusicWidget.Deck)
                val delta = RemoteViews(context.packageName, R.layout.pm_deck)
                delta.applyDeckSeeker(cellW, progress, palette)
                manager.partiallyUpdateAppWidget(id, delta)
            }
            true
        } catch (e: RuntimeException) {
            Timber.w(e, "Unable to refresh widget progress")
            false
        }
    }

    fun updateVinylTime(context: Context, ids: IntArray, position: Long, duration: Long): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        return try {
            val current = manager.getAppWidgetIds(MusicWidget.Vinyl.component(context))
            val active = ids.filter { it in current }.toIntArray()
            if (active.isEmpty()) return false
            val delta = RemoteViews(context.packageName, R.layout.pm_vinyl)
            delta.setTextViewText(R.id.pm_time, "${formatWidgetTime(position)} / ${formatWidgetTime(duration)}")
            manager.partiallyUpdateAppWidget(active, delta)
            true
        } catch (e: RuntimeException) {
            Timber.w(e, "Unable to refresh Vinyl timestamp")
            false
        }
    }

    fun trimMemory() {
        covers.evictAll()
        synchronized(lastVisualKeys) {
            lastArtBitmaps.clear()
            lastBackdropBitmaps.clear()
            lastArtKeys.clear()
        }
    }

    fun targets(context: Context): Map<MusicWidget, IntArray> {
        val manager = AppWidgetManager.getInstance(context)
        return MusicWidget.entries.associateWith { manager.getAppWidgetIds(it.component(context)) }
            .filterValues { it.isNotEmpty() }
    }

    suspend fun restore(context: Context, design: MusicWidget, ids: IntArray) = delivery.withLock {
        val info = context.widgetState.data.first()
        publish(context, mapOf(design to ids), info, forceFull = true)
    }

    suspend fun update(context: Context, targets: Map<MusicWidget, IntArray>, info: PlayerInfo) =
        delivery.withLock {
            val sent = publish(context, targets, info, forceFull = false)
            context.widgetState.updateData { info }
            sent
        }

    private fun publish(
        context: Context,
        targets: Map<MusicWidget, IntArray>,
        info: PlayerInfo,
        forceFull: Boolean,
    ): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        val dynamicColors = resolveSystemDynamicThemeColors(context)
        var sent = true
        for ((design, ids) in targets) {
            val config = WidgetDesignStore.get(context, design.name)
            for (id in ids) {
                try {
                    val options = runCatching { manager.getAppWidgetOptions(id) }.getOrNull()
                    val (cellW, cellH) = resolveCellDp(options, design)
                    val visualKey = buildVisualKey(design, config, info, cellW, cellH)
                    val previousKey = synchronized(lastVisualKeys) { lastVisualKeys[id] }
                    if (!forceFull && previousKey == visualKey) {
                        // Only play/pause, favorite, repeat, or progress changed on the exact same card.
                        // Use a surgical partial update so One UI never flashes or cancels the tap ripple.
                        manager.partiallyUpdateAppWidget(id, stateDeltaViews(context, design, config, info, cellW))
                    } else {
                        if (design == MusicWidget.Bloom) haloFadeJob?.cancel()
                        val artKey = if (design.hasArt && info.songTitle.isNotBlank()) {
                            "${info.albumArtUri}|${info.albumArtBitmapData?.size ?: 0}:${info.albumArtBitmapData.contentHashCode()}"
                        } else null
                        val (prevArt, prevBg, artChanged) = synchronized(lastVisualKeys) {
                            val oldKey = lastArtKeys[id]
                            val changed = !forceFull && design.hasArt && artKey != null && oldKey != null && oldKey != artKey
                            Triple(
                                if (changed) lastArtBitmaps[id] else null,
                                if (changed && design == MusicWidget.Ribbon) lastBackdropBitmaps[id] else null,
                                changed,
                            )
                        }
                        val rendered = views(
                            context = context,
                            design = design,
                            config = config,
                            info = info,
                            dynamicColors = dynamicColors,
                            options = options,
                            appWidgetId = id,
                            crossfadePrevArt = prevArt,
                            crossfadePrevBackdrop = prevBg,
                        )
                        manager.updateAppWidget(id, rendered)
                        synchronized(lastVisualKeys) {
                            lastVisualKeys[id] = visualKey
                            if (artKey != null) lastArtKeys[id] = artKey else lastArtKeys.remove(id)
                        }
                        if (artChanged && prevArt != null && !prevArt.isRecycled) {
                            startArtCrossfade(
                                context = context,
                                design = design,
                                appWidgetId = id,
                                includeBackdrop = design == MusicWidget.Ribbon && prevBg != null && !prevBg.isRecycled,
                            )
                        }
                    }
                } catch (e: RuntimeException) {
                    Timber.w(e, "Failed to update %s id=%d", design, id)
                    synchronized(lastVisualKeys) { lastVisualKeys.remove(id) }
                    sent = false
                }
            }
        }
        return sent
    }

    private fun buildVisualKey(
        design: MusicWidget,
        config: WidgetDesignConfig,
        info: PlayerInfo,
        cellW: Float,
        cellH: Float,
    ): String = buildString {
        append(design.name).append('|')
        append(config).append('|')
        append(info.songTitle).append('|')
        append(info.artistName).append('|')
        append(info.albumArtUri).append('|')
        append(info.albumArtBitmapData?.size ?: 0).append(':')
        append(info.albumArtBitmapData.contentHashCode()).append('|')
        append(info.themeColors?.hashCode() ?: 0).append('|')
        append(info.appThemeColors?.hashCode() ?: 0).append('|')
        append(info.isDarkTheme).append('|')
        append(info.outputDeviceType).append(':').append(info.outputDeviceName).append('|')
        append(info.prevArtUri).append('|').append(info.nextArtUri).append('|')
        append(cellW.roundToInt()).append('x').append(cellH.roundToInt())
    }

    private fun stateDeltaViews(
        context: Context,
        design: MusicWidget,
        config: WidgetDesignConfig,
        info: PlayerInfo,
        cellW: Float,
    ): RemoteViews = RemoteViews(context.packageName, design.layout).apply {
        if (design != MusicWidget.Carousel) {
            setImageViewResource(R.id.pm_play, if (info.isPlaying) R.drawable.pm_pause else R.drawable.pm_play)
        }
        setContentDescription(
            R.id.pm_play,
            context.getString(if (info.isPlaying) R.string.cd_pause else R.string.cd_play),
        )
        // Mirror the normal player's play/pause shape: full rounded pill when playing, soft rounded rect when paused.
        if (design == MusicWidget.Mini || design == MusicWidget.Tile || design == MusicWidget.Controls ||
            design == MusicWidget.Ribbon || design == MusicWidget.Poster || design == MusicWidget.Frame ||
            design == MusicWidget.Disc
        ) {
            setImageViewResource(R.id.pm_play_bg, playBgDrawable(design, config.shape, info.isPlaying))
        }
        if (design == MusicWidget.Carousel) {
            setImageViewResource(R.id.pm_play_badge_icon, if (info.isPlaying) R.drawable.pm_pause else R.drawable.pm_play)
        }
        if (design == MusicWidget.Vinyl || design == MusicWidget.Disc) {
            setViewVisibility(
                R.id.pm_vinyl_spin,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info.isPlaying) View.VISIBLE else View.GONE,
            )
        }
        if (design == MusicWidget.Vinyl) {
            setTextViewText(
                R.id.pm_time,
                "${formatWidgetTime(info.currentPositionMs)} / ${formatWidgetTime(info.totalDurationMs)}",
            )
        }
        if (design == MusicWidget.Bloom || design == MusicWidget.Petal || design == MusicWidget.Deck || design == MusicWidget.Vinyl) {
            setSpinVisibility(R.id.pm_play_bg, R.id.pm_play_spin, info.isPlaying)
        }
        if (design == MusicWidget.Bloom) {
            animateBloomHalo(context, show = info.isPlaying && info.songTitle.isNotBlank())
        }
        if (design == MusicWidget.Petal) {
            setSpinVisibility(R.id.pm_play_outer, R.id.pm_play_outer_spin, info.isPlaying)
        }
        if (R.id.pm_heart in design.actions) {
            setImageViewResource(R.id.pm_heart, if (info.isFavorite) R.drawable.pm_heart else R.drawable.pm_empty)
            setContentDescription(
                R.id.pm_heart,
                context.getString(
                    if (info.isFavorite) R.string.cd_remove_from_favorites else R.string.cd_add_to_favorites,
                ),
            )
        }
        if (design == MusicWidget.Deck) {
            setImageViewResource(
                R.id.pm_repeat,
                if (info.repeatMode == 1) R.drawable.pm_repeat_one else R.drawable.pm_repeat,
            )
            setInt(R.id.pm_repeat, "setImageAlpha", if (info.repeatMode == 0) 130 else 255)
            setSpinVisibility(R.id.pm_knob_static, R.id.pm_knob_spin, info.isPlaying)
            lastDeckPalette?.let { deckPalette ->
                val progress = widgetProgress(info.currentPositionMs, info.totalDurationMs) / 1000f
                applyDeckSeeker(cellW, progress, deckPalette)
            }
        }
    }

    private fun RemoteViews.setSpinVisibility(staticId: Int, spinId: Int, spinning: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setViewVisibility(staticId, if (spinning) View.GONE else View.VISIBLE)
            setViewVisibility(spinId, if (spinning) View.VISIBLE else View.GONE)
        } else {
            setViewVisibility(staticId, View.VISIBLE)
            setViewVisibility(spinId, View.GONE)
        }
    }

    private fun RemoteViews.bindSpinningFlower(staticId: Int, spinId: Int, color: Int, spinning: Boolean) {
        tintMask(staticId, color)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setColorStateList(spinId, "setIndeterminateTintList", ColorStateList.valueOf(color or 0xFF000000.toInt()))
        }
        setSpinVisibility(staticId, spinId, spinning)
    }

    private fun RemoteViews.applyDeckSeeker(cellW: Float, progress: Float, palette: WidgetResolvedPalette) {
        // Card padding, two trailing actions, capsule padding, skip buttons and track margins.
        val seekerDp = (cellW - (24f + 88f + 8f + 64f + 12f)).coerceAtLeast(22f)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // The launcher can stretch the track independently of the reported widget size.
            // Anchor the fill and rotating thumb to the same start edge in dp.
            val unit = android.util.TypedValue.COMPLEX_UNIT_DIP
            val marginDp = (seekerDp - 22f) * progress.coerceIn(0f, 1f)
            setImageViewResource(R.id.pm_progress_img, R.drawable.pm_m_card_pill)
            setViewLayoutHeight(R.id.pm_progress_img, 10f, unit)
            tintMask(R.id.pm_progress_img, palette.progressTrack, 180)
            setViewVisibility(R.id.pm_progress_fill, View.VISIBLE)
            tintMask(R.id.pm_progress_fill, palette.progressFill)
            setViewLayoutWidth(R.id.pm_progress_fill, marginDp + 11f, unit)
            setViewVisibility(R.id.pm_knob_wrap, View.VISIBLE)
            setViewLayoutMargin(R.id.pm_knob_wrap, RemoteViews.MARGIN_START, marginDp, unit)
        } else {
            val barW = (seekerDp * 2f).roundToInt().coerceIn(48, 560)
            setImageViewBitmap(R.id.pm_progress_img, drawDeckSeekerBitmap(barW, 48, progress, palette))
            setInt(R.id.pm_progress_img, "setImageAlpha", 255)
            setInt(R.id.pm_progress_img, "setColorFilter", 0)
            setViewVisibility(R.id.pm_progress_fill, View.GONE)
            setViewVisibility(R.id.pm_knob_wrap, View.GONE)
        }
    }

    private fun resolveCellDp(options: Bundle?, design: MusicWidget): Pair<Float, Float> {
        val minW = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) ?: 0
        val maxH = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT) ?: 0
        val fallbackW = when (design.columns) {
            1 -> 72f
            2 -> 150f
            3 -> 236f
            else -> 320f
        }
        val fallbackH = when (design.rows) {
            1 -> 76f
            2 -> 156f
            else -> 240f
        }
        val w = if (minW > 20) minW.toFloat() else fallbackW
        val h = if (maxH > 20) maxH.toFloat() else fallbackH
        return w to h
    }

    private fun views(
        context: Context,
        design: MusicWidget,
        config: WidgetDesignConfig,
        info: PlayerInfo,
        dynamicColors: com.unshoo.pixelmusic.data.model.WidgetThemeColors?,
        options: Bundle?,
        appWidgetId: Int = -1,
        crossfadePrevArt: Bitmap? = null,
        crossfadePrevBackdrop: Bitmap? = null,
    ): RemoteViews {
        val hasSong = info.songTitle.isNotBlank()
        val hasArtBytes = info.albumArtBitmapData != null || !info.albumArtUri.isNullOrBlank()
        val forceDarkOverlay = hasSong && hasArtBytes &&
            (design == MusicWidget.Deck || design == MusicWidget.Poster || design == MusicWidget.Ribbon)
        val palette = resolveWidgetPalette(
            mode = config.colorMode,
            hasSong = hasSong,
            isDark = info.isDarkTheme,
            artworkColors = info.themeColors,
            appThemeColors = info.appThemeColors,
            dynamicColors = dynamicColors,
            forceDarkOverlay = forceDarkOverlay,
        )
        if (design == MusicWidget.Deck) {
            lastDeckPalette = palette
        }

        val shape = config.shape
        val (cellW, cellH) = resolveCellDp(options, design)
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

        return RemoteViews(context.packageName, design.layout).apply {
            val open = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            setOnClickPendingIntent(R.id.pm_root, PendingIntent.getActivity(context, 0, open, flags))
            for (id in design.actions) {
                val intent = Intent(context, WidgetControlReceiver::class.java).setAction(controls.getValue(id))
                setOnClickPendingIntent(id, PendingIntent.getBroadcast(context, id, intent, flags))
            }

            // Dynamic play/pause & favorite icons + content descriptions
            if (design != MusicWidget.Carousel) {
                setImageViewResource(R.id.pm_play, if (info.isPlaying) R.drawable.pm_pause else R.drawable.pm_play)
            }
            setContentDescription(
                R.id.pm_play,
                context.getString(if (info.isPlaying) R.string.cd_pause else R.string.cd_play),
            )
            if (R.id.pm_heart in design.actions) {
                setImageViewResource(R.id.pm_heart, if (info.isFavorite) R.drawable.pm_heart else R.drawable.pm_empty)
                setContentDescription(
                    R.id.pm_heart,
                    context.getString(
                        if (info.isFavorite) R.string.cd_remove_from_favorites else R.string.cd_add_to_favorites,
                    ),
                )
            }

            // Apply shape masks & colors per design
            when (design) {
                MusicWidget.Bloom -> {
                    // Lock Bloom's inner box to a centered square and proportionally scale + inset the
                    // top-right pill badge and bottom-left play flower so they hug the flower petals
                    // at every size (2x2, 3x3, and even 4x4 on launchers that ignore maxResize).
                    val sideDp = min(cellW, cellH).coerceAtLeast(80f)
                    val density = context.resources.displayMetrics.density
                    val padH = (((cellW - sideDp) / 2f).coerceAtLeast(0f) * density).roundToInt()
                    val padV = (((cellH - sideDp) / 2f).coerceAtLeast(0f) * density).roundToInt()
                    val basePad = (2f * density).roundToInt()
                    setViewPadding(R.id.pm_root, padH + basePad, padV + basePad, padH + basePad, padV + basePad)

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val playDp = (sideDp * 0.30f).coerceIn(50f, 92f)
                        val badgeHDp = (sideDp * 0.24f).coerceIn(42f, 70f)
                        val badgePadDp = (badgeHDp * 0.11f).coerceIn(4f, 8f)
                        val badgeGapDp = (badgeHDp * 0.12f).coerceIn(4f, 8f)
                        val circleDp = badgeHDp - badgePadDp * 2f
                        val badgeWDp = badgePadDp * 2f + circleDp * 2f + badgeGapDp
                        val insetDp = (sideDp * 0.055f).coerceIn(4f, 22f)

                        setViewLayoutWidth(R.id.pm_play_wrap, playDp, android.util.TypedValue.COMPLEX_UNIT_DIP)
                        setViewLayoutHeight(R.id.pm_play_wrap, playDp, android.util.TypedValue.COMPLEX_UNIT_DIP)
                        setViewLayoutMargin(R.id.pm_play_wrap, RemoteViews.MARGIN_START, insetDp, android.util.TypedValue.COMPLEX_UNIT_DIP)
                        setViewLayoutMargin(R.id.pm_play_wrap, RemoteViews.MARGIN_BOTTOM, insetDp, android.util.TypedValue.COMPLEX_UNIT_DIP)
                        val playPadPx = (playDp * 0.13f * density).roundToInt()
                        setViewPadding(R.id.pm_play, playPadPx, playPadPx, playPadPx, playPadPx)

                        setViewLayoutWidth(R.id.pm_badge_wrap, badgeWDp, android.util.TypedValue.COMPLEX_UNIT_DIP)
                        setViewLayoutHeight(R.id.pm_badge_wrap, badgeHDp, android.util.TypedValue.COMPLEX_UNIT_DIP)
                        setViewLayoutMargin(R.id.pm_badge_wrap, RemoteViews.MARGIN_TOP, insetDp, android.util.TypedValue.COMPLEX_UNIT_DIP)
                        setViewLayoutMargin(R.id.pm_badge_wrap, RemoteViews.MARGIN_END, insetDp, android.util.TypedValue.COMPLEX_UNIT_DIP)
                        val bPadPx = (badgePadDp * density).roundToInt()
                        setViewPadding(R.id.pm_badge_row, bPadPx, bPadPx, bPadPx, bPadPx)
                        setViewLayoutWidth(R.id.pm_heart_wrap, circleDp, android.util.TypedValue.COMPLEX_UNIT_DIP)
                        setViewLayoutHeight(R.id.pm_heart_wrap, circleDp, android.util.TypedValue.COMPLEX_UNIT_DIP)
                        setViewLayoutWidth(R.id.pm_next_wrap, circleDp, android.util.TypedValue.COMPLEX_UNIT_DIP)
                        setViewLayoutHeight(R.id.pm_next_wrap, circleDp, android.util.TypedValue.COMPLEX_UNIT_DIP)
                        setViewLayoutMargin(R.id.pm_next_wrap, RemoteViews.MARGIN_START, badgeGapDp, android.util.TypedValue.COMPLEX_UNIT_DIP)
                        val iconPadPx = (circleDp * 0.18f * density).roundToInt()
                        setViewPadding(R.id.pm_heart, iconPadPx, iconPadPx, iconPadPx, iconPadPx)
                        setViewPadding(R.id.pm_next, iconPadPx, iconPadPx, iconPadPx, iconPadPx)
                        val emptyLogoDp = (sideDp * 0.40f).coerceIn(40f, 96f)
                        setViewLayoutWidth(R.id.pm_empty_logo, emptyLogoDp, android.util.TypedValue.COMPLEX_UNIT_DIP)
                        setViewLayoutHeight(R.id.pm_empty_logo, emptyLogoDp, android.util.TypedValue.COMPLEX_UNIT_DIP)
                    }

                    tintMask(R.id.pm_badge_bg, palette.badgeBg, palette.badgeAlpha)
                    tintMask(R.id.pm_heart_bg, palette.circleBg)
                    tintMask(R.id.pm_next_bg, palette.circleBg)
                    tintIcon(R.id.pm_heart, palette.onCircle)
                    tintIcon(R.id.pm_next, palette.onCircle)
                    bindSpinningFlower(R.id.pm_play_bg, R.id.pm_play_spin, palette.playBg, info.isPlaying)
                    tintIcon(R.id.pm_play, palette.onPlay)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val haloA = (palette.playBg and 0x00FFFFFF) or (0x80 shl 24)
                        val haloB = (palette.circleBg and 0x00FFFFFF) or (0x6E shl 24)
                        setColorStateList(R.id.pm_art_halo_a, "setIndeterminateTintList", ColorStateList.valueOf(haloA))
                        setColorStateList(R.id.pm_art_halo_b, "setIndeterminateTintList", ColorStateList.valueOf(haloB))
                        val showHalo = info.isPlaying && hasSong
                        lastBloomHaloVisible = showHalo
                        setViewVisibility(R.id.pm_art_halo_a, if (showHalo) View.VISIBLE else View.GONE)
                        setViewVisibility(R.id.pm_art_halo_b, if (showHalo) View.VISIBLE else View.GONE)
                        setFloat(R.id.pm_art_halo_a, "setAlpha", if (showHalo) 1f else 0f)
                        setFloat(R.id.pm_art_halo_b, "setAlpha", if (showHalo) 1f else 0f)
                    } else {
                        setViewVisibility(R.id.pm_art_halo_a, View.GONE)
                        setViewVisibility(R.id.pm_art_halo_b, View.GONE)
                    }
                    val art = if (hasSong) artwork(context, design, shape, info, cellW, cellH, palette) else null
                    bindCrossfadeArt(
                        appWidgetId = appWidgetId,
                        newArt = art,
                        prevArt = crossfadePrevArt,
                        fallbackRes = R.drawable.pm_m_flower,
                        fallbackTint = palette.prevBg,
                        emptyLogoTint = palette.onPrev,
                    )
                }

                MusicWidget.Petal -> {
                    // Lock Petal's container to a centered square so the scalloped ripple mask stays
                    // clipped strictly inside the inner flower (never spilling onto the outer border).
                    val sideDp = min(cellW, cellH).coerceAtLeast(44f)
                    val density = context.resources.displayMetrics.density
                    val padH = (((cellW - sideDp) / 2f).coerceAtLeast(0f) * density).roundToInt()
                    val padV = (((cellH - sideDp) / 2f).coerceAtLeast(0f) * density).roundToInt()
                    val basePad = (2f * density).roundToInt()
                    setViewPadding(R.id.pm_root, padH + basePad, padV + basePad, padH + basePad, padV + basePad)

                    bindSpinningFlower(R.id.pm_play_outer, R.id.pm_play_outer_spin, palette.cardBg, info.isPlaying)
                    bindSpinningFlower(R.id.pm_play_bg, R.id.pm_play_spin, palette.playBg, info.isPlaying)
                    tintIcon(R.id.pm_play, palette.onPlay)
                }

                MusicWidget.Mini -> {
                    setImageViewResource(R.id.pm_card_bg, cardDrawable(shape))
                    tintMask(R.id.pm_card_bg, palette.cardBg)
                    setImageViewResource(R.id.pm_play_bg, playBgDrawable(design, shape, info.isPlaying))
                    tintMask(R.id.pm_play_bg, palette.playBg)
                    tintIcon(R.id.pm_play, palette.onPlay)
                    setImageViewResource(R.id.pm_prev_bg, bottomLeftDrawable(shape))
                    tintMask(R.id.pm_prev_bg, palette.prevBg)
                    tintIcon(R.id.pm_prev, palette.onPrev)
                    setImageViewResource(R.id.pm_heart_bg, btnDrawable(shape))
                    tintMask(R.id.pm_heart_bg, palette.heartBg)
                    tintIcon(R.id.pm_heart, palette.onHeart)
                    setImageViewResource(R.id.pm_next_bg, bottomRightDrawable(shape))
                    tintMask(R.id.pm_next_bg, palette.nextBg)
                    tintIcon(R.id.pm_next, palette.onNext)
                }

                MusicWidget.Controls -> {
                    setImageViewResource(R.id.pm_card_bg, cardDrawable(shape))
                    tintMask(R.id.pm_card_bg, palette.capsuleBg)
                    setImageViewResource(R.id.pm_prev_bg, leftCapDrawable(shape))
                    tintMask(R.id.pm_prev_bg, palette.prevBg)
                    tintIcon(R.id.pm_prev, palette.onPrev)
                    setImageViewResource(R.id.pm_play_bg, playBgDrawable(design, shape, info.isPlaying))
                    tintMask(R.id.pm_play_bg, palette.playBg)
                    tintIcon(R.id.pm_play, palette.onPlay)
                    setImageViewResource(R.id.pm_next_bg, btnDrawable(shape))
                    tintMask(R.id.pm_next_bg, palette.nextBg)
                    tintIcon(R.id.pm_next, palette.onNext)
                    setImageViewResource(R.id.pm_heart_bg, rightCapDrawable(shape))
                    tintMask(R.id.pm_heart_bg, palette.heartBg)
                    tintIcon(R.id.pm_heart, palette.onHeart)
                }

                MusicWidget.Ribbon -> {
                    setImageViewResource(R.id.pm_glass_bg, cardDrawable(shape))
                    val hasBackdrop = hasSong && hasArtBytes
                    tintMask(R.id.pm_glass_bg, palette.glassBg, if (hasBackdrop) 142 else 255)
                    setImageViewResource(R.id.pm_heart_bg, btnDrawable(shape))
                    tintMask(R.id.pm_heart_bg, palette.heartBg)
                    tintIcon(R.id.pm_heart, palette.onHeart)
                    setImageViewResource(R.id.pm_next_bg, btnDrawable(shape))
                    tintMask(R.id.pm_next_bg, palette.nextBg)
                    tintIcon(R.id.pm_next, palette.onNext)
                    setImageViewResource(R.id.pm_play_bg, playBgDrawable(design, shape, info.isPlaying))
                    tintMask(R.id.pm_play_bg, palette.playBg)
                    tintIcon(R.id.pm_play, palette.onPlay)

                    val backdrop = if (hasSong) {
                        artworkBackdrop(context, shape, info, cellW, cellH)
                    } else null
                    bindCrossfadeBackdrop(
                        appWidgetId = appWidgetId,
                        newBackdrop = backdrop,
                        prevBackdrop = crossfadePrevBackdrop,
                        fallbackRes = cardDrawable(shape),
                        fallbackTint = palette.cardBg,
                    )

                    val art = if (hasSong) artwork(context, design, shape, info, 48f, 48f, palette) else null
                    bindCrossfadeArt(
                        appWidgetId = appWidgetId,
                        newArt = art,
                        prevArt = crossfadePrevArt,
                        fallbackRes = btnDrawable(shape),
                        fallbackTint = palette.prevBg,
                        emptyLogoTint = palette.onPrev,
                    )

                    val titleText = info.songTitle.ifBlank { context.getString(R.string.app_name) }
                    val artistText = info.artistName.ifBlank { context.getString(R.string.widget_tap_to_play) }
                    setTextViewText(R.id.pm_title, titleText)
                    setTextColor(R.id.pm_title, palette.title)
                    setTextViewText(R.id.pm_artist, artistText)
                    setTextColor(R.id.pm_artist, palette.artist)
                    setViewVisibility(R.id.pm_artist, if (config.showArtist) View.VISIBLE else View.GONE)
                }

                MusicWidget.Deck -> {
                    setImageViewResource(R.id.pm_shade_bg, shadeDrawable(shape))
                    tintMask(R.id.pm_shade_bg, palette.shadeColor, if (hasSong && hasArtBytes) 235 else 255)
                    setViewVisibility(R.id.pm_brand_group, if (config.showBranding) View.VISIBLE else View.INVISIBLE)
                    setViewVisibility(R.id.pm_device_group, if (config.showDeviceBadge) View.VISIBLE else View.GONE)
                    tintMask(R.id.pm_note_bg, palette.badgeBg, palette.badgeAlpha)
                    tintIcon(R.id.pm_note_icon, palette.deviceTint)
                    setTextColor(R.id.pm_brand_text, palette.title)
                    tintMask(R.id.pm_device_bg, palette.badgeBg, palette.badgeAlpha)
                    val (devName, devType) = info.outputDeviceName.takeIf { it.isNotBlank() }?.let { it to info.outputDeviceType }
                        ?: resolveActiveOutputDevice(context)
                    setImageViewResource(R.id.pm_device_icon, outputDeviceIconRes(devType))
                    tintIcon(R.id.pm_device_icon, palette.deviceTint)
                    setTextViewText(R.id.pm_device, devName)
                    setTextColor(R.id.pm_device, palette.title)

                    val art = if (hasSong) artwork(context, design, shape, info, cellW, cellH, palette) else null
                    bindCrossfadeArt(
                        appWidgetId = appWidgetId,
                        newArt = art,
                        prevArt = crossfadePrevArt,
                        fallbackRes = cardDrawable(shape),
                        fallbackTint = palette.cardBg,
                    )

                    setTextViewText(R.id.pm_title, info.songTitle.ifBlank { context.getString(R.string.app_name) })
                    setTextColor(R.id.pm_title, palette.title)
                    setTextViewText(R.id.pm_artist, info.artistName.ifBlank { context.getString(R.string.widget_tap_to_play) })
                    setTextColor(R.id.pm_artist, palette.artist)
                    setViewVisibility(R.id.pm_artist, if (config.showArtist) View.VISIBLE else View.GONE)

                    bindSpinningFlower(R.id.pm_play_bg, R.id.pm_play_spin, palette.playBg, info.isPlaying)
                    tintIcon(R.id.pm_play, palette.onPlay)

                    tintMask(R.id.pm_capsule_bg, palette.capsuleBg, 232)
                    tintMask(R.id.pm_prev_bg, palette.playBg)
                    tintIcon(R.id.pm_prev, palette.onPlay)
                    tintMask(R.id.pm_next_bg, palette.circleBg)
                    tintIcon(R.id.pm_next, palette.onCircle)
                    tintMask(R.id.pm_heart_bg, palette.playBg)
                    tintIcon(R.id.pm_heart, palette.onPlay)
                    tintMask(R.id.pm_repeat_bg, palette.playBg)
                    tintIcon(R.id.pm_repeat, palette.onPlay)
                    setImageViewResource(
                        R.id.pm_repeat,
                        if (info.repeatMode == 1) R.drawable.pm_repeat_one else R.drawable.pm_repeat,
                    )
                    setInt(R.id.pm_repeat, "setImageAlpha", if (info.repeatMode == 0) 130 else 255)

                    tintMask(R.id.pm_knob_cutout, palette.capsuleBg)
                    bindSpinningFlower(R.id.pm_knob_static, R.id.pm_knob_spin, palette.progressFill, info.isPlaying)
                    val progress = widgetProgress(info.currentPositionMs, info.totalDurationMs) / 1000f
                    applyDeckSeeker(cellW, progress, palette)
                }

                MusicWidget.Poster -> {
                    setImageViewResource(R.id.pm_shade_bg, shadeDrawable(shape))
                    tintMask(R.id.pm_shade_bg, palette.shadeColor, if (hasSong && hasArtBytes) 235 else 255)
                    setViewVisibility(R.id.pm_brand_group, if (config.showBranding) View.VISIBLE else View.INVISIBLE)
                    setViewVisibility(R.id.pm_device_group, if (config.showDeviceBadge) View.VISIBLE else View.GONE)
                    tintMask(R.id.pm_note_bg, palette.badgeBg, palette.badgeAlpha)
                    tintIcon(R.id.pm_note_icon, palette.deviceTint)
                    setTextColor(R.id.pm_brand_text, palette.title)
                    tintMask(R.id.pm_device_bg, palette.badgeBg, palette.badgeAlpha)
                    val (_, posterDevType) = info.outputDeviceName.takeIf { it.isNotBlank() }?.let { it to info.outputDeviceType }
                        ?: resolveActiveOutputDevice(context)
                    setImageViewResource(R.id.pm_device_icon, outputDeviceIconRes(posterDevType))
                    tintIcon(R.id.pm_device_icon, palette.deviceTint)

                    val art = if (hasSong) artwork(context, design, shape, info, cellW, cellH, palette) else null
                    bindCrossfadeArt(
                        appWidgetId = appWidgetId,
                        newArt = art,
                        prevArt = crossfadePrevArt,
                        fallbackRes = cardDrawable(shape),
                        fallbackTint = palette.cardBg,
                    )

                    setTextViewText(R.id.pm_title, info.songTitle.ifBlank { context.getString(R.string.app_name) })
                    setTextColor(R.id.pm_title, palette.title)
                    setTextViewText(R.id.pm_artist, info.artistName.ifBlank { context.getString(R.string.widget_tap_to_play) })
                    setTextColor(R.id.pm_artist, palette.artist)
                    setViewVisibility(R.id.pm_artist, if (config.showArtist) View.VISIBLE else View.GONE)

                    tintMask(R.id.pm_capsule_bg, palette.capsuleBg, 236)
                    setImageViewResource(R.id.pm_prev_bg, leftCapDrawable(WidgetShape.PILL))
                    tintMask(R.id.pm_prev_bg, palette.prevBg)
                    tintIcon(R.id.pm_prev, palette.onPrev)
                    setImageViewResource(R.id.pm_play_bg, playBgDrawable(design, shape, info.isPlaying))
                    tintMask(R.id.pm_play_bg, palette.playBg)
                    tintIcon(R.id.pm_play, palette.onPlay)
                    setImageViewResource(R.id.pm_next_bg, btnDrawable(shape))
                    tintMask(R.id.pm_next_bg, palette.nextBg)
                    tintIcon(R.id.pm_next, palette.onNext)
                    setImageViewResource(R.id.pm_heart_bg, rightCapDrawable(WidgetShape.PILL))
                    tintMask(R.id.pm_heart_bg, palette.heartBg)
                    tintIcon(R.id.pm_heart, palette.onHeart)
                }

                MusicWidget.Frame -> {
                    setImageViewResource(R.id.pm_card_bg, cardDrawable(shape))
                    tintMask(R.id.pm_card_bg, palette.cardBg)

                    val artW = (cellW - 20f).coerceAtLeast(80f)
                    val artH = (cellH - 86f).coerceAtLeast(60f)
                    val art = if (hasSong) artwork(context, design, shape, info, artW, artH, palette) else null
                    bindCrossfadeArt(
                        appWidgetId = appWidgetId,
                        newArt = art,
                        prevArt = crossfadePrevArt,
                        fallbackRes = btnDrawable(shape),
                        fallbackTint = palette.prevBg,
                        emptyLogoTint = palette.onPrev,
                    )

                    val titleText = info.songTitle.ifBlank { context.getString(R.string.app_name) }
                    val artistText = info.artistName.ifBlank { context.getString(R.string.widget_tap_to_play) }
                    val label = if (config.showArtist) {
                        SpannableStringBuilder().apply {
                            val titleStart = length
                            append(titleText)
                            setSpan(StyleSpan(Typeface.BOLD), titleStart, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                            setSpan(ForegroundColorSpan(palette.title), titleStart, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                            val artistStart = length
                            append("  •  ")
                            append(artistText)
                            setSpan(ForegroundColorSpan(palette.artist), artistStart, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        }
                    } else {
                        SpannableStringBuilder(titleText).apply {
                            setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                            setSpan(ForegroundColorSpan(palette.title), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        }
                    }
                    setTextViewText(R.id.pm_title, label)

                    tintMask(R.id.pm_capsule_bg, palette.capsuleBg)
                    setImageViewResource(R.id.pm_prev_bg, leftCapDrawable(WidgetShape.PILL))
                    tintMask(R.id.pm_prev_bg, palette.prevBg)
                    tintIcon(R.id.pm_prev, palette.onPrev)
                    setImageViewResource(R.id.pm_play_bg, playBgDrawable(design, shape, info.isPlaying))
                    tintMask(R.id.pm_play_bg, palette.playBg)
                    tintIcon(R.id.pm_play, palette.onPlay)
                    setImageViewResource(R.id.pm_next_bg, btnDrawable(shape))
                    tintMask(R.id.pm_next_bg, palette.nextBg)
                    tintIcon(R.id.pm_next, palette.onNext)
                    setImageViewResource(R.id.pm_heart_bg, rightCapDrawable(WidgetShape.PILL))
                    tintMask(R.id.pm_heart_bg, palette.heartBg)
                    tintIcon(R.id.pm_heart, palette.onHeart)
                }

                MusicWidget.Tile -> {
                    setImageViewResource(R.id.pm_card_bg, cardDrawable(shape))
                    tintMask(R.id.pm_card_bg, palette.cardBg)

                    val artW = (cellW - 20f).coerceAtLeast(80f)
                    val artH = ((cellH - 26f) * 0.60f).coerceAtLeast(64f)
                    val art = if (hasSong) artwork(context, design, shape, info, artW, artH, palette) else null
                    bindCrossfadeArt(
                        appWidgetId = appWidgetId,
                        newArt = art,
                        prevArt = crossfadePrevArt,
                        fallbackRes = btnDrawable(shape),
                        fallbackTint = palette.prevBg,
                        emptyLogoTint = palette.onPrev,
                    )

                    setImageViewResource(R.id.pm_play_bg, playBgDrawable(design, shape, info.isPlaying))
                    tintMask(R.id.pm_play_bg, palette.playBg)
                    tintIcon(R.id.pm_play, palette.onPlay)
                    setImageViewResource(R.id.pm_prev_bg, bottomLeftDrawable(shape))
                    tintMask(R.id.pm_prev_bg, palette.prevBg)
                    tintIcon(R.id.pm_prev, palette.onPrev)
                    setImageViewResource(R.id.pm_heart_bg, btnDrawable(shape))
                    tintMask(R.id.pm_heart_bg, palette.heartBg)
                    tintIcon(R.id.pm_heart, palette.onHeart)
                    setImageViewResource(R.id.pm_next_bg, bottomRightDrawable(shape))
                    tintMask(R.id.pm_next_bg, palette.nextBg)
                    tintIcon(R.id.pm_next, palette.onNext)
                }

                MusicWidget.Carousel -> {
                    setImageViewResource(R.id.pm_card_bg, if (shape == WidgetShape.COMPACT || shape == WidgetShape.SOFT) cardDrawable(shape) else R.drawable.pm_m_card_pill)
                    tintMask(R.id.pm_card_bg, palette.cardBg)

                    setTextViewText(R.id.pm_title, info.songTitle.ifBlank { context.getString(R.string.app_name) })
                    setTextColor(R.id.pm_title, palette.title)
                    setTextViewText(R.id.pm_artist, info.artistName.ifBlank { context.getString(R.string.widget_tap_to_play) })
                    setTextColor(R.id.pm_artist, palette.artist)
                    setViewVisibility(R.id.pm_artist, if (config.showArtist) View.VISIBLE else View.GONE)

                    tintMask(R.id.pm_play_bg, palette.playBg)
                    tintMask(R.id.pm_play_badge_bg, palette.playBg)
                    setImageViewResource(R.id.pm_play_badge_icon, if (info.isPlaying) R.drawable.pm_pause else R.drawable.pm_play)
                    tintIcon(R.id.pm_play_badge_icon, palette.onPlay)
                    val art = if (hasSong) artwork(context, design, shape, info, 82f, 82f, palette) else null
                    bindCrossfadeArt(
                        appWidgetId = appWidgetId,
                        newArt = art,
                        prevArt = crossfadePrevArt,
                        fallbackRes = R.drawable.pm_m_circle,
                        fallbackTint = palette.prevBg,
                        emptyLogoTint = palette.onPrev,
                    )

                    tintMask(R.id.pm_prev_bg, palette.prevBg)
                    tintIcon(R.id.pm_prev, palette.onPrev)
                    val prevCircle = if (hasSong) circularThumbFromUri(context, info.prevArtUri, 128) else null
                    if (prevCircle != null) {
                        setImageViewBitmap(R.id.pm_prev_art, prevCircle)
                        setViewVisibility(R.id.pm_prev_art, View.VISIBLE)
                    } else {
                        setViewVisibility(R.id.pm_prev_art, View.GONE)
                    }

                    tintMask(R.id.pm_next_bg, palette.nextBg)
                    tintIcon(R.id.pm_next, palette.onNext)
                    val nextCircle = if (hasSong) circularThumbFromUri(context, info.nextArtUri, 128) else null
                    if (nextCircle != null) {
                        setImageViewBitmap(R.id.pm_next_art, nextCircle)
                        setViewVisibility(R.id.pm_next_art, View.VISIBLE)
                    } else {
                        setViewVisibility(R.id.pm_next_art, View.GONE)
                    }
                }

                MusicWidget.Vinyl -> {
                    setImageViewResource(R.id.pm_card_bg, cardDrawable(shape))
                    tintMask(R.id.pm_card_bg, palette.cardBg)

                    val art = if (hasSong) artwork(context, design, shape, info, 128f, 128f, palette) else null
                    bindCrossfadeArt(
                        appWidgetId = appWidgetId,
                        newArt = art,
                        prevArt = crossfadePrevArt,
                        fallbackRes = R.drawable.pm_m_circle,
                        fallbackTint = palette.prevBg,
                    )
                    tintMask(R.id.pm_disc_ring, palette.cardBg, 224)
                    tintMask(R.id.pm_disc_hole, palette.playBg)
                    setViewVisibility(
                        R.id.pm_vinyl_spin,
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info.isPlaying && hasSong) View.VISIBLE else View.GONE,
                    )

                    setTextViewText(R.id.pm_artist, info.artistName.ifBlank { context.getString(R.string.widget_tap_to_play) })
                    setTextColor(R.id.pm_artist, palette.artist)
                    setViewVisibility(R.id.pm_artist, if (config.showArtist) View.VISIBLE else View.GONE)
                    setTextViewText(R.id.pm_title, info.songTitle.ifBlank { context.getString(R.string.app_name) })
                    setTextColor(R.id.pm_title, palette.title)
                    setTextViewText(
                        R.id.pm_time,
                        "${formatWidgetTime(info.currentPositionMs)} / ${formatWidgetTime(info.totalDurationMs)}",
                    )
                    setTextColor(R.id.pm_time, palette.artist)
                    bindSpinningFlower(R.id.pm_play_bg, R.id.pm_play_spin, palette.playBg, info.isPlaying)
                    tintIcon(R.id.pm_play, palette.onPlay)
                }

                MusicWidget.Disc -> {
                    setImageViewResource(R.id.pm_card_bg, cardDrawable(shape))
                    tintMask(R.id.pm_card_bg, palette.cardBg)
                    tintMask(R.id.pm_disc_ring, palette.playBg)

                    val art = if (hasSong) artwork(context, design, shape, info, 72f, 72f, palette) else null
                    bindCrossfadeArt(
                        appWidgetId = appWidgetId,
                        newArt = art,
                        prevArt = crossfadePrevArt,
                        fallbackRes = R.drawable.pm_m_circle,
                        fallbackTint = palette.prevBg,
                        emptyLogoTint = palette.onPrev,
                    )
                    setViewVisibility(
                        R.id.pm_vinyl_spin,
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info.isPlaying && hasSong) View.VISIBLE else View.GONE,
                    )

                    setTextViewText(R.id.pm_title, info.songTitle.ifBlank { context.getString(R.string.app_name) })
                    setTextColor(R.id.pm_title, palette.title)
                    setTextViewText(R.id.pm_artist, info.artistName.ifBlank { context.getString(R.string.widget_tap_to_play) })
                    setTextColor(R.id.pm_artist, palette.artist)
                    setViewVisibility(R.id.pm_artist, if (config.showArtist) View.VISIBLE else View.GONE)

                    val (_, devType) = info.outputDeviceName.takeIf { it.isNotBlank() }?.let { it to info.outputDeviceType }
                        ?: resolveActiveOutputDevice(context)
                    setImageViewResource(R.id.pm_device_icon, outputDeviceIconRes(devType))
                    tintIcon(R.id.pm_device_icon, palette.deviceTint)
                    setViewVisibility(R.id.pm_device_icon, if (config.showDeviceBadge) View.VISIBLE else View.GONE)

                    tintIcon(R.id.pm_prev, palette.title)
                    setImageViewResource(R.id.pm_play_bg, playBgDrawable(design, shape, info.isPlaying))
                    tintMask(R.id.pm_play_bg, palette.playBg)
                    tintIcon(R.id.pm_play, palette.onPlay)
                    tintIcon(R.id.pm_next, palette.title)
                }
            }
        }
    }

    private fun RemoteViews.bindCrossfadeArt(
        appWidgetId: Int,
        newArt: Bitmap?,
        prevArt: Bitmap?,
        fallbackRes: Int,
        fallbackTint: Int,
        emptyLogoTint: Int? = null,
    ) {
        val canCrossfade = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            newArt != null && prevArt != null && !prevArt.isRecycled && newArt !== prevArt
        if (newArt != null) {
            if (emptyLogoTint != null) {
                setViewVisibility(R.id.pm_empty_logo, View.GONE)
            }
            setImageViewBitmap(R.id.pm_art, newArt)
            setInt(R.id.pm_art, "setColorFilter", 0)
            if (appWidgetId >= 0) synchronized(lastVisualKeys) { lastArtBitmaps[appWidgetId] = newArt }
            if (canCrossfade) {
                setImageViewBitmap(R.id.pm_art_prev, prevArt)
                setViewVisibility(R.id.pm_art_prev, View.VISIBLE)
                setFloat(R.id.pm_art, "setAlpha", 0f)
            } else {
                setViewVisibility(R.id.pm_art_prev, View.GONE)
                setFloat(R.id.pm_art, "setAlpha", 1f)
            }
        } else {
            if (appWidgetId >= 0) synchronized(lastVisualKeys) { lastArtBitmaps.remove(appWidgetId) }
            setViewVisibility(R.id.pm_art_prev, View.GONE)
            setFloat(R.id.pm_art, "setAlpha", 1f)
            setImageViewResource(R.id.pm_art, fallbackRes)
            tintMask(R.id.pm_art, fallbackTint)
            if (emptyLogoTint != null) {
                setViewVisibility(R.id.pm_empty_logo, View.VISIBLE)
                tintIcon(R.id.pm_empty_logo, emptyLogoTint)
            }
        }
    }

    private fun RemoteViews.bindCrossfadeBackdrop(
        appWidgetId: Int,
        newBackdrop: Bitmap?,
        prevBackdrop: Bitmap?,
        fallbackRes: Int,
        fallbackTint: Int,
    ) {
        val canCrossfade = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            newBackdrop != null && prevBackdrop != null && !prevBackdrop.isRecycled && newBackdrop !== prevBackdrop
        if (newBackdrop != null) {
            setImageViewBitmap(R.id.pm_art_bg, newBackdrop)
            setInt(R.id.pm_art_bg, "setColorFilter", 0)
            if (appWidgetId >= 0) synchronized(lastVisualKeys) { lastBackdropBitmaps[appWidgetId] = newBackdrop }
            if (canCrossfade) {
                setImageViewBitmap(R.id.pm_art_bg_prev, prevBackdrop)
                setViewVisibility(R.id.pm_art_bg_prev, View.VISIBLE)
                setFloat(R.id.pm_art_bg, "setAlpha", 0f)
            } else {
                setViewVisibility(R.id.pm_art_bg_prev, View.GONE)
                setFloat(R.id.pm_art_bg, "setAlpha", 1f)
            }
        } else {
            if (appWidgetId >= 0) synchronized(lastVisualKeys) { lastBackdropBitmaps.remove(appWidgetId) }
            setViewVisibility(R.id.pm_art_bg_prev, View.GONE)
            setFloat(R.id.pm_art_bg, "setAlpha", 1f)
            setImageViewResource(R.id.pm_art_bg, fallbackRes)
            tintMask(R.id.pm_art_bg, fallbackTint)
        }
    }

    private fun RemoteViews.tintMask(viewId: Int, color: Int, alpha: Int = 255) {
        setInt(viewId, "setColorFilter", color or 0xFF000000.toInt())
        setInt(viewId, "setImageAlpha", alpha.coerceIn(0, 255))
    }

    private fun RemoteViews.tintIcon(viewId: Int, color: Int) {
        setInt(viewId, "setColorFilter", color or 0xFF000000.toInt())
    }

    private fun artwork(
        context: Context,
        design: MusicWidget,
        shape: WidgetShape,
        info: PlayerInfo,
        targetWdp: Float,
        targetHdp: Float,
        @Suppress("UNUSED_PARAMETER") palette: WidgetResolvedPalette,
    ): Bitmap? {
        val bytes = info.albumArtBitmapData
        val uri = info.albumArtUri
        if (bytes == null && uri.isNullOrBlank()) return null

        val (width, height) = when (design) {
            MusicWidget.Bloom -> 384 to 384
            MusicWidget.Ribbon -> 144 to 144
            MusicWidget.Carousel, MusicWidget.Disc -> 220 to 220
            MusicWidget.Vinyl -> 320 to 320
            else -> {
                val safeAspect = (targetWdp / targetHdp.coerceAtLeast(1f)).coerceIn(0.45f, 3.2f)
                if (safeAspect >= 1f) {
                    512 to (512f / safeAspect).roundToInt().coerceIn(160, 512)
                } else {
                    (512f * safeAspect).roundToInt().coerceIn(160, 512) to 512
                }
            }
        }

        val radiusPx = when (design) {
            MusicWidget.Ribbon -> width * (shape.artRadiusDp / 48f) * 0.72f
            MusicWidget.Frame, MusicWidget.Tile -> min(width, height) * (shape.artRadiusDp / max(targetWdp, targetHdp).coerceAtLeast(1f)) * 1.45f
            else -> {
                val refDp = min(targetWdp, targetHdp).coerceAtLeast(60f)
                min(width, height) * (shape.containerRadiusDp / refDp)
            }
        }.coerceIn(0f, min(width, height) * 0.48f)

        val key = "${design.name}:${shape.name}:${width}x$height:${bytes?.size ?: 0}:${bytes.contentHashCode()}:$uri"
        covers.get(key)?.let { return it }

        val source = bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
            ?: uri?.let { decodeWidgetAlbumArtBitmap(context, it, width, height) } ?: return null
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val scale = max(width.toFloat() / source.width, height.toFloat() / source.height)
        val brush = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(
                    Matrix().apply {
                        setScale(scale, scale)
                        postTranslate((width - scale * source.width) / 2f, (height - scale * source.height) / 2f)
                    },
                )
            }
        }
        val canvas = Canvas(output)
        when (design) {
            MusicWidget.Bloom -> canvas.drawPath(scallopedFlowerPath(width / 2f, height / 2f, width * 0.442f), brush)
            MusicWidget.Carousel, MusicWidget.Vinyl, MusicWidget.Disc ->
                canvas.drawCircle(width / 2f, height / 2f, min(width, height) / 2f, brush)
            else -> canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radiusPx, radiusPx, brush)
        }
        covers.put(key, output)
        return output
    }

    private fun circularThumbFromUri(context: Context, uri: String?, sizePx: Int): Bitmap? {
        if (uri.isNullOrBlank()) return null
        val key = "circ:${sizePx}:$uri"
        covers.get(key)?.let { return it }
        val source = decodeWidgetAlbumArtBitmap(context, uri, sizePx, sizePx) ?: return null
        val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val scale = max(sizePx.toFloat() / source.width, sizePx.toFloat() / source.height)
        val brush = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(
                    Matrix().apply {
                        setScale(scale, scale)
                        postTranslate((sizePx - scale * source.width) / 2f, (sizePx - scale * source.height) / 2f)
                    },
                )
            }
        }
        Canvas(output).drawCircle(sizePx / 2f, sizePx / 2f, sizePx / 2f, brush)
        covers.put(key, output)
        return output
    }

    private fun artworkBackdrop(
        context: Context,
        shape: WidgetShape,
        info: PlayerInfo,
        targetWdp: Float,
        targetHdp: Float,
    ): Bitmap? {
        val bytes = info.albumArtBitmapData
        val uri = info.albumArtUri
        if (bytes == null && uri.isNullOrBlank()) return null
        val aspect = (targetWdp / targetHdp.coerceAtLeast(1f)).coerceIn(2.0f, 5.5f)
        val blurW = 104
        val blurH = (blurW / aspect).roundToInt().coerceIn(24, 52)
        val outW = 480
        val outH = (outW / aspect).roundToInt().coerceIn(96, 220)
        val key = "bg2:${shape.name}:${outW}x$outH:${bytes?.size ?: 0}:${bytes.contentHashCode()}:$uri"
        covers.get(key)?.let { return it }

        val source = bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
            ?: uri?.let { decodeWidgetAlbumArtBitmap(context, it, 200, 200) } ?: return null

        // 1. Center-crop cleanly to Ribbon's exact aspect ratio (never stretch).
        val cropped = Bitmap.createBitmap(blurW, blurH, Bitmap.Config.ARGB_8888)
        val scale = max(blurW.toFloat() / source.width, blurH.toFloat() / source.height)
        val cropPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val cropMatrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate((blurW - scale * source.width) / 2f, (blurH - scale * source.height) / 2f)
        }
        Canvas(cropped).drawBitmap(source, cropMatrix, cropPaint)

        // 2. Real 3-pass separable box blur (smooth Gaussian frosted glass, <2 ms, zero blocky artifacts).
        val blurred = gaussianApproxBlur(cropped, radius = 6, passes = 3)
        if (blurred !== cropped) cropped.recycle()

        // 3. Draw smoothly scaled into rounded card mask matching Ribbon's outer corner radius.
        val output = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val brush = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(blurred, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply { setScale(outW.toFloat() / blurred.width, outH.toFloat() / blurred.height) })
            }
        }
        val radiusPx = (outH * (shape.containerRadiusDp / targetHdp.coerceAtLeast(56f))).coerceIn(0f, outH / 2f)
        Canvas(output).drawRoundRect(0f, 0f, outW.toFloat(), outH.toFloat(), radiusPx, radiusPx, brush)
        blurred.recycle()
        covers.put(key, output)
        return output
    }
}

private fun gaussianApproxBlur(src: Bitmap, radius: Int, passes: Int): Bitmap {
    val w = src.width
    val h = src.height
    if (w <= 2 || h <= 2 || radius <= 0) return src
    val a = IntArray(w * h)
    val b = IntArray(w * h)
    src.getPixels(a, 0, w, 0, 0, w, h)
    val win = radius * 2 + 1

    repeat(passes) {
        // Horizontal sliding-window pass
        for (y in 0 until h) {
            val row = y * w
            var sr = 0; var sg = 0; var sb = 0
            for (k in -radius..radius) {
                val p = a[row + k.coerceIn(0, w - 1)]
                sr += (p ushr 16) and 0xFF
                sg += (p ushr 8) and 0xFF
                sb += p and 0xFF
            }
            for (x in 0 until w) {
                b[row + x] = (0xFF shl 24) or ((sr / win) shl 16) or ((sg / win) shl 8) or (sb / win)
                val outP = a[row + (x - radius).coerceIn(0, w - 1)]
                val inP = a[row + (x + radius + 1).coerceIn(0, w - 1)]
                sr += ((inP ushr 16) and 0xFF) - ((outP ushr 16) and 0xFF)
                sg += ((inP ushr 8) and 0xFF) - ((outP ushr 8) and 0xFF)
                sb += (inP and 0xFF) - (outP and 0xFF)
            }
        }
        // Vertical sliding-window pass
        for (x in 0 until w) {
            var sr = 0; var sg = 0; var sb = 0
            for (k in -radius..radius) {
                val p = b[k.coerceIn(0, h - 1) * w + x]
                sr += (p ushr 16) and 0xFF
                sg += (p ushr 8) and 0xFF
                sb += p and 0xFF
            }
            for (y in 0 until h) {
                a[y * w + x] = (0xFF shl 24) or ((sr / win) shl 16) or ((sg / win) shl 8) or (sb / win)
                val outP = b[(y - radius).coerceIn(0, h - 1) * w + x]
                val inP = b[(y + radius + 1).coerceIn(0, h - 1) * w + x]
                sr += ((inP ushr 16) and 0xFF) - ((outP ushr 16) and 0xFF)
                sg += ((inP ushr 8) and 0xFF) - ((outP ushr 8) and 0xFF)
                sb += (inP and 0xFF) - (outP and 0xFF)
            }
        }
    }

    return Bitmap.createBitmap(a, w, h, Bitmap.Config.ARGB_8888)
}

private fun scallopedFlowerPath(cx: Float, cy: Float, baseRadius: Float): Path {
    val path = Path()
    for (i in 0..180) {
        val a = i * 2.0 * PI / 180.0
        val r = baseRadius * (1.0 - 0.045 * cos(12.0 * a)).toFloat()
        val x = cx + r * cos(a).toFloat()
        val y = cy + r * sin(a).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

/** Renders Deck's thick rounded seeker bar + scalloped flower thumb matching the reference design. */
internal fun drawDeckSeekerBitmap(
    width: Int,
    height: Int,
    progressFraction: Float,
    palette: WidgetResolvedPalette,
): Bitmap {
    val f = progressFraction.coerceIn(0f, 1f)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cy = height / 2f
    val knobR = height * 0.42f
    val trackH = height * 0.40f
    val trackLeft = knobR
    val trackRight = width - knobR
    val trackTop = cy - trackH / 2f
    val trackBottom = cy + trackH / 2f
    val knobX = trackLeft + (trackRight - trackLeft) * f

    val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.progressTrack or 0xFF000000.toInt()
        alpha = 180
    }
    canvas.drawRoundRect(RectF(0f, trackTop, width.toFloat(), trackBottom), trackH / 2f, trackH / 2f, trackPaint)

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.progressFill or 0xFF000000.toInt()
    }
    canvas.drawRoundRect(RectF(0f, trackTop, knobX.coerceAtLeast(trackH), trackBottom), trackH / 2f, trackH / 2f, fillPaint)

    val knobBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.capsuleBg or 0xFF000000.toInt()
    }
    canvas.drawPath(scallopedFlowerPath(knobX, cy, knobR), knobBgPaint)
    canvas.drawPath(scallopedFlowerPath(knobX, cy, knobR * 0.80f), fillPaint)
    return bitmap
}

internal fun widgetProgress(position: Long, duration: Long): Int =
    if (duration <= 0) 0 else (1000.0 * position.coerceIn(0L, duration) / duration).roundToInt()

internal fun formatWidgetTime(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1000L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "$min:${sec.toString().padStart(2, '0')}"
}

internal const val OUTPUT_DEVICE_PHONE = 0
internal const val OUTPUT_DEVICE_BLUETOOTH = 1
internal const val OUTPUT_DEVICE_HEADPHONES = 2

internal fun outputDeviceIconRes(deviceType: Int): Int = when (deviceType) {
    OUTPUT_DEVICE_BLUETOOTH -> R.drawable.pm_bluetooth
    OUTPUT_DEVICE_HEADPHONES -> R.drawable.pm_headphones
    else -> R.drawable.pm_device
}

internal fun resolveActiveOutputDevice(context: Context): Pair<String, Int> {
    val am = runCatching { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }.getOrNull()
    val outputs = runCatching { am?.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrNull().orEmpty()
    val bt = outputs.firstOrNull { d ->
        d.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                (d.type == AudioDeviceInfo.TYPE_BLE_HEADSET || d.type == AudioDeviceInfo.TYPE_BLE_SPEAKER)) ||
            d.type == AudioDeviceInfo.TYPE_HEARING_AID
    }
    if (bt != null) {
        val name = bt.productName?.toString()?.trim().takeUnless { it.isNullOrBlank() } ?: "Bluetooth"
        return name to OUTPUT_DEVICE_BLUETOOTH
    }
    val wired = outputs.firstOrNull { d ->
        d.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            d.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            d.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
            d.type == AudioDeviceInfo.TYPE_USB_DEVICE
    }
    if (wired != null) {
        val name = wired.productName?.toString()?.trim().takeUnless { it.isNullOrBlank() } ?: "Headphones"
        return name to OUTPUT_DEVICE_HEADPHONES
    }
    return Build.MODEL to OUTPUT_DEVICE_PHONE
}

private fun playBgDrawable(design: MusicWidget, shape: WidgetShape, isPlaying: Boolean): Int {
    if (isPlaying) return R.drawable.pm_m_card_pill
    return when (design) {
        MusicWidget.Mini, MusicWidget.Tile -> topBarDrawable(shape)
        MusicWidget.Ribbon -> rightCapDrawable(shape)
        else -> btnDrawable(shape)
    }
}

private fun cardDrawable(shape: WidgetShape): Int = when (shape) {
    WidgetShape.ROUNDED -> R.drawable.pm_m_card_rounded
    WidgetShape.PILL -> R.drawable.pm_m_card_pill
    WidgetShape.SOFT -> R.drawable.pm_m_card_soft
    WidgetShape.COMPACT -> R.drawable.pm_m_card_compact
}

private fun btnDrawable(shape: WidgetShape): Int = when (shape) {
    WidgetShape.ROUNDED -> R.drawable.pm_m_btn_rounded
    WidgetShape.PILL -> R.drawable.pm_m_btn_pill
    WidgetShape.SOFT -> R.drawable.pm_m_btn_soft
    WidgetShape.COMPACT -> R.drawable.pm_m_btn_compact
}

private fun leftCapDrawable(shape: WidgetShape): Int = when (shape) {
    WidgetShape.ROUNDED -> R.drawable.pm_m_cap_l_rounded
    WidgetShape.PILL -> R.drawable.pm_m_cap_l_pill
    WidgetShape.SOFT -> R.drawable.pm_m_cap_l_soft
    WidgetShape.COMPACT -> R.drawable.pm_m_cap_l_compact
}

private fun rightCapDrawable(shape: WidgetShape): Int = when (shape) {
    WidgetShape.ROUNDED -> R.drawable.pm_m_cap_r_rounded
    WidgetShape.PILL -> R.drawable.pm_m_cap_r_pill
    WidgetShape.SOFT -> R.drawable.pm_m_cap_r_soft
    WidgetShape.COMPACT -> R.drawable.pm_m_cap_r_compact
}

private fun topBarDrawable(shape: WidgetShape): Int = when (shape) {
    WidgetShape.ROUNDED -> R.drawable.pm_m_top_rounded
    WidgetShape.PILL -> R.drawable.pm_m_top_pill
    WidgetShape.SOFT -> R.drawable.pm_m_top_soft
    WidgetShape.COMPACT -> R.drawable.pm_m_top_compact
}

private fun bottomLeftDrawable(shape: WidgetShape): Int = when (shape) {
    WidgetShape.ROUNDED -> R.drawable.pm_m_bl_rounded
    WidgetShape.PILL -> R.drawable.pm_m_bl_pill
    WidgetShape.SOFT -> R.drawable.pm_m_bl_soft
    WidgetShape.COMPACT -> R.drawable.pm_m_bl_compact
}

private fun bottomRightDrawable(shape: WidgetShape): Int = when (shape) {
    WidgetShape.ROUNDED -> R.drawable.pm_m_br_rounded
    WidgetShape.PILL -> R.drawable.pm_m_br_pill
    WidgetShape.SOFT -> R.drawable.pm_m_br_soft
    WidgetShape.COMPACT -> R.drawable.pm_m_br_compact
}

private fun shadeDrawable(shape: WidgetShape): Int = when (shape) {
    WidgetShape.ROUNDED -> R.drawable.pm_m_shade_rounded
    WidgetShape.PILL -> R.drawable.pm_m_shade_pill
    WidgetShape.SOFT -> R.drawable.pm_m_shade_soft
    WidgetShape.COMPACT -> R.drawable.pm_m_shade_compact
}
