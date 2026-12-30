@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.unshoo.pixelmusic.presentation.screens.wrapped

import androidx.annotation.StringRes
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.toShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.MutableCubic
import androidx.graphics.shapes.RoundedPolygon
import com.google.android.material.color.utilities.Hct
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.presentation.components.MeshColors
import com.unshoo.pixelmusic.presentation.components.SmartImage
import com.unshoo.pixelmusic.presentation.components.meshGradient
import com.unshoo.pixelmusic.presentation.viewmodel.WrappedData
import com.unshoo.pixelmusic.presentation.viewmodel.WrappedViewModel
import com.unshoo.pixelmusic.ui.theme.FontSettings
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import com.unshoo.pixelmusic.ui.theme.LocalPerformanceModeEnabled
import java.time.format.TextStyle as DayStyle
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

internal enum class ShareStyle(@StringRes val label: Int) {
    AUTO(R.string.wrapped_auto),
    ORIGINAL(R.string.wrapped_original),
    WARM(R.string.wrapped_warm),
    COOL(R.string.wrapped_cool),
    FRESH(R.string.wrapped_fresh),
}

@Immutable
internal data class PosterPalette(
    val base: Color, val glow: Color, val accent: Color, val second: Color, val third: Color,
) {
    val ink get() = darkInk
    val button get() = MeshColors(second, third, accent, lerp(accent, Color.White, .24f), ink)
}

private val grape = PosterPalette(Color(0xff100e27), Color(0xff5032b2), Color(0xffc5afff), Color(0xff97baff), Color(0xfff1b6e8))
private val forest = PosterPalette(Color(0xff081e19), Color(0xff1c744c), Color(0xffbcf781), Color(0xff73e2bd), Color(0xfff9e595))
private val ember = PosterPalette(Color(0xff280f12), Color(0xffa13727), Color(0xffffa38e), Color(0xffffd294), Color(0xffff98b2))
private val marine = PosterPalette(Color(0xff09142b), Color(0xff204fa1), Color(0xff9ed9ff), Color(0xffa7a6ff), Color(0xff93efdc))
private val rose = PosterPalette(Color(0xff29102a), Color(0xff9c315e), Color(0xffffadd4), Color(0xffffb298), Color(0xffddaaff))
private val honey = PosterPalette(Color(0xff251808), Color(0xff995214), Color(0xffffdd76), Color(0xffffac81), Color(0xffdfef88))
private val jade = PosterPalette(Color(0xff072128), Color(0xff046d79), Color(0xff75ebd4), Color(0xff9cceff), Color(0xffddfb9b))
private val darkInk = Color(0xff171321)
private val white = Color(0xfffffaf4)

/** Keep print contrast stable across artwork, light/dark themes and Android wallpaper colours. */
internal fun posterPalette(seed: Hct): PosterPalette {
    val chroma = if (seed.chroma < 8.0) seed.chroma else seed.chroma.coerceIn(38.0, 64.0)
    fun tone(hueShift: Double, saturation: Double, lightness: Double) =
        Color(Hct.from(seed.hue + hueShift, chroma * saturation, lightness).toInt())
    return PosterPalette(
        base = tone(0.0, .35, 9.0),
        glow = tone(-10.0, 1.0, 35.0),
        accent = tone(0.0, 1.0, 84.0),
        second = tone(44.0, .84, 80.0),
        third = tone(-56.0, .76, 86.0),
    )
}

internal fun WrappedCardType.artwork(data: WrappedData): String? = when (this) {
    WrappedCardType.TOP_ARTIST, WrappedCardType.TOP_ARTISTS -> data.topArtists.firstOrNull()?.imageUrl
    WrappedCardType.TOP_ALBUMS -> data.topAlbums.firstOrNull()?.artUri
    WrappedCardType.INTRO, WrappedCardType.TOP_SONG, WrappedCardType.TOP_SONGS,
    WrappedCardType.SUMMARY -> data.topSongs.firstOrNull()?.artUri
    else -> null
}?.takeIf { it.isNotBlank() }

@Immutable
internal data class PosterLook(val style: ShareStyle, val palette: PosterPalette)

internal fun WrappedCardType.palette(style: ShareStyle, automatic: PosterPalette): PosterPalette {
    val original = when (this) {
        WrappedCardType.INTRO, WrappedCardType.SUMMARY -> honey
        WrappedCardType.MINUTES, WrappedCardType.HABITS -> ember
        WrappedCardType.TOP_SONG, WrappedCardType.TOP_SONGS -> forest
        WrappedCardType.TOP_ARTIST, WrappedCardType.TOP_ARTISTS -> grape
        WrappedCardType.TOP_ALBUMS -> jade
        WrappedCardType.GENRE -> rose
        WrappedCardType.CLOCK, WrappedCardType.PERSONALITY -> marine
    }
    return when (style) {
        ShareStyle.AUTO -> automatic
        ShareStyle.ORIGINAL -> original
        ShareStyle.WARM -> if (original == ember || original == honey) rose else ember
        ShareStyle.COOL -> if (original == marine) grape else marine
        ShareStyle.FRESH -> if (original == forest) jade else forest
    }
}

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private val headline = FontFamily(
    Font(
        R.font.genre_variable, weight = FontWeight.Black,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(780), FontVariation.width(53f), FontVariation.Setting("opsz", 42f),
        ),
    ),
)

@Composable
private fun Type(
    text: String, size: Int, modifier: Modifier = Modifier, color: Color = white,
    display: Boolean = false, lines: Int = 1, align: TextAlign = TextAlign.Start,
    weight: FontWeight = FontWeight.Bold, serif: Boolean = false,
) {
    val family = when {
        FontSettings.useSystemFont -> FontFamily.Default
        serif -> FontFamily.Serif
        display -> headline
        else -> GoogleSansRounded
    }
    BasicText(
        text, modifier,
        style = TextStyle(
            color = color, fontFamily = family, fontWeight = if (display) FontWeight.Black else weight,
            fontSize = size.sp, lineHeight = (if (display) .98 else 1.16).em, textAlign = align,
            letterSpacing = (if (display) -.012 else if (size >= 18) -.025 else 0.0).em,
        ),
        maxLines = lines, overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = size.sp),
    )
}

private fun percent(value: Float): String =
    String.format(Locale.getDefault(), if (value < 10f) "%.1f%%" else "%.0f%%", value)

@Composable
internal fun Transition<PosterLook>.colors(): PosterPalette {
    val reduced = LocalPerformanceModeEnabled.current
    val motion = MaterialTheme.motionScheme
    @Composable fun channel(get: (PosterPalette) -> Color) = animateColor(
        transitionSpec = { if (reduced) snap() else motion.defaultEffectsSpec() },
    ) { get(it.palette) }.value
    return PosterPalette(channel { it.base }, channel { it.glow }, channel { it.accent }, channel { it.second }, channel { it.third })
}

/** The carousel measures this at 1080 × 1920 pixels. Screen and font settings only scale the editor. */
@Composable
internal fun ShareCanvas(
    data: WrappedData, type: WrappedCardType, transition: Transition<PosterLook>, modifier: Modifier = Modifier,
) {
    val p = transition.colors()
    val reduced = LocalPerformanceModeEnabled.current
    val motion = MaterialTheme.motionScheme
    val morph = transition.animateFloat(
        transitionSpec = { if (reduced) snap() else motion.defaultSpatialSpec() }, label = "Silhouette",
    ) {
        when (it.style) {
            ShareStyle.AUTO, ShareStyle.ORIGINAL -> 0f
            ShareStyle.WARM -> 1f / 3
            ShareStyle.COOL -> 2f / 3
            ShareStyle.FRESH -> 1f
        }
    }
    val period = data.period.label
    val light = type == WrappedCardType.CLOCK
    val ink = if (light) p.ink else white
    CompositionLocalProvider(LocalDensity provides Density(3f, 1f)) {
        Box(modifier.clipToBounds().storyField(p, light)) {
            val leading = type.ordinal % 2 == 0
            Box(
                Modifier.align(if (leading) Alignment.BottomStart else Alignment.BottomEnd)
                    .offset(if (leading) (-146).dp else 146.dp, 98.dp).size(320.dp)
                    .silhouette(MaterialShapes.Cookie12Sided, MaterialShapes.Flower, morph)
                    .background(if (light) p.glow.copy(.08f) else p.glow.copy(.39f)),
            )
            Column(Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 20.dp)) {
                Row(Modifier.fillMaxWidth().height(32.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_pixelmusic_logo_monochrome), null, Modifier.size(32.dp), if (light) p.glow else p.accent)
                    Type(stringResource(R.string.wrapped_brand), 17, Modifier.weight(1f), ink)
                    if (type != WrappedCardType.INTRO) Type(period, 16, Modifier.widthIn(max = 104.dp), ink)
                }
                Column(
                    Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    when (type) {
                        WrappedCardType.INTRO -> Cover(data, p, period, morph)
                        WrappedCardType.MINUTES -> Minutes(data, p)
                        WrappedCardType.TOP_SONG -> Song(data, p, morph)
                        WrappedCardType.TOP_ARTIST -> Artist(data, p, morph)
                        WrappedCardType.TOP_SONGS -> Ranking(data, p, artists = false)
                        WrappedCardType.TOP_ARTISTS -> Ranking(data, p, artists = true)
                        WrappedCardType.TOP_ALBUMS -> Albums(data, p)
                        WrappedCardType.GENRE -> Genres(data, p)
                        WrappedCardType.CLOCK -> Clock(data, p, morph)
                        WrappedCardType.HABITS -> Habits(data, p)
                        WrappedCardType.PERSONALITY -> Personality(data, p, morph)
                        WrappedCardType.SUMMARY -> Recap(data, p)
                    }
                }
                Type(stringResource(R.string.wrapped_site_lower), 13, Modifier.fillMaxWidth(), ink.copy(.8f),
                    align = TextAlign.Center, weight = FontWeight.Medium)
            }
        }
    }
}

private fun Modifier.storyField(p: PosterPalette, light: Boolean) = drawWithCache {
    val base = if (light) Color(0xfffff3e3) else p.base
    fun field(color: Color, x: Float, y: Float, radius: Float) = Brush.radialGradient(
        listOf(color, color.copy(alpha = 0f)), Offset(size.width * x, size.height * y), size.width * radius,
    )
    val top = field(if (light) p.second.copy(.64f) else p.glow, 1.02f, .04f, 1.04f)
    val corner = field(if (light) p.accent.copy(.68f) else p.glow.copy(.8f), -.1f, 1f, .96f)
    val sheen = field(p.third.copy(if (light) .4f else .13f), .17f, -.14f, .9f)
    onDrawBehind {
        drawRect(base)
        drawRect(top)
        drawRect(corner)
        drawRect(sheen)
    }
}

// Reuse the cubics during a colour change. The same image stays mounted behind the mask.
@Composable
private fun Modifier.silhouette(from: RoundedPolygon, to: RoundedPolygon, progress: State<Float>): Modifier {
    val morph = remember(from, to) { Morph(from, to) }
    val path = remember { Path() }
    val curve = remember { MutableCubic() }
    return drawWithCache {
        onDrawWithContent {
            path.rewind()
            var first = true
            val w = size.width
            morph.forEachCubic(progress.value.coerceIn(0f, 1f), curve) {
                if (first) {
                    path.moveTo(it.anchor0X * w, it.anchor0Y * w)
                    first = false
                }
                path.cubicTo(it.control0X * w, it.control0Y * w, it.control1X * w, it.control1Y * w,
                    it.anchor1X * w, it.anchor1Y * w)
            }
            path.close()
            clipPath(path) { this@onDrawWithContent.drawContent() }
        }
    }
}

@Composable
private fun Art(uri: String?, name: String, p: PosterPalette, modifier: Modifier, shape: Shape = RectangleShape) {
    if (!uri.isNullOrBlank()) {
        SmartImage(model = uri, contentDescription = null, modifier = modifier, shape = shape,
            allowHardware = false, placeHolderBackgroundColor = p.glow)
    } else {
        Box(modifier.background(p.accent, shape), contentAlignment = Alignment.Center) {
            val first = if (name.isBlank()) "♪" else String(Character.toChars(name.codePointAt(0)))
            Type(first.uppercase(Locale.getDefault()), 104, Modifier.fillMaxWidth(.62f), p.ink,
                display = true, align = TextAlign.Center)
        }
    }
}

@Composable
private fun Stat(value: String, label: String, fill: Color, modifier: Modifier, ink: Color = darkInk) {
    Column(
        modifier.background(fill, RoundedCornerShape(22.dp)).padding(horizontal = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Type(value, 36, color = ink, display = true)
        Type(label, 13, color = ink, align = TextAlign.Center, weight = FontWeight.Medium)
    }
}

@Composable
private fun Cover(data: WrappedData, p: PosterPalette, period: String, morph: State<Float>) {
    Type(stringResource(R.string.wrapped_my_year), 38, color = white, serif = true)
    Spacer(Modifier.height(24.dp))
    Box(Modifier.size(308.dp).silhouette(MaterialShapes.Cookie12Sided, MaterialShapes.Sunny, morph)
        .meshGradient(p.button), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(244.dp)) {
            drawCircle(p.ink)
            repeat(12) {
                drawCircle(p.accent, size.width * (.276f + it * .018f), alpha = if (it % 4 == 0) .36f else .16f,
                    style = Stroke(.9.dp.toPx()))
            }
        }
        val song = data.topSongs.firstOrNull()
        if (song != null) Art(song.artUri, song.title, p, Modifier.size(122.dp), CircleShape)
        else Icon(Icons.Rounded.MusicNote, null, Modifier.size(80.dp), p.accent)
    }
    Spacer(Modifier.height(6.dp))
    Type(period, 116, color = p.accent, display = true)
}

@Composable
private fun Minutes(data: WrappedData, p: PosterPalette) {
    Type(stringResource(R.string.wrapped_i_listened), 32, Modifier.fillMaxWidth(), serif = true)
    Type(formatNumber(data.totalMinutes), 136, Modifier.fillMaxWidth(), display = true)
    Type(stringResource(R.string.wrapped_minutes_unit), 60, Modifier.fillMaxWidth(), p.accent, serif = true)
    Spacer(Modifier.height(14.dp))
    Type(stringResource(R.string.wrapped_per_active_day, (data.totalMinutes / data.activeDays.coerceAtLeast(1)).toInt()),
        22, Modifier.fillMaxWidth(), weight = FontWeight.Medium)
    Spacer(Modifier.height(54.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        val cell = Modifier.weight(1f).height(92.dp)
        Stat(formatNumber(data.uniqueSongs.toLong()), stringResource(R.string.wrapped_hub_songs_label), p.accent, cell)
        Stat(formatNumber(data.uniqueArtists.toLong()), stringResource(R.string.wrapped_artists_unit), p.second, cell)
        Stat(formatNumber(data.activeDays.toLong()), stringResource(R.string.wrapped_hub_active_days_label), p.third, cell)
    }
}

@Composable
private fun Song(data: WrappedData, p: PosterPalette, morph: State<Float>) {
    val s = data.topSongs.first()
    Type(stringResource(R.string.wrapped_card_my_top_song), 25, serif = true)
    Spacer(Modifier.height(20.dp))
    Art(s.artUri, s.title, p, Modifier.size(300.dp).silhouette(MaterialShapes.Square, MaterialShapes.Cookie9Sided, morph))
    Spacer(Modifier.height(18.dp))
    Type(s.title, 51, Modifier.heightIn(max = 82.dp), display = true, align = TextAlign.Center,
        lines = if (s.title.length > 22) 2 else 1)
    Type(s.artist, 21, color = p.accent, align = TextAlign.Center)
    Spacer(Modifier.height(16.dp))
    Row(Modifier.background(p.accent, CircleShape).padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(Icons.Rounded.Repeat, null, Modifier.size(20.dp), p.ink)
        Type(stringResource(R.string.wrapped_plays_short, s.plays), 18, color = p.ink)
    }
}

@Composable
private fun Artist(data: WrappedData, p: PosterPalette, morph: State<Float>) {
    val artist = data.topArtists.first()
    Type(stringResource(R.string.wrapped_card_my_top_artist), 26, serif = true)
    Spacer(Modifier.height(20.dp))
    Art(artist.imageUrl, artist.name, p,
        Modifier.size(294.dp).silhouette(MaterialShapes.Cookie12Sided, MaterialShapes.Circle, morph))
    Spacer(Modifier.height(18.dp))
    Type(artist.name, 56, Modifier.heightIn(max = 76.dp), display = true, align = TextAlign.Center,
        lines = if (artist.name.length > 22) 2 else 1)
    Spacer(Modifier.height(20.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val tile = Modifier.weight(1f).height(82.dp)
        Stat(formatNumber(artist.minutes), stringResource(R.string.wrapped_minutes_unit), p.accent, tile)
        Stat(percent(artist.sharePercent), stringResource(R.string.wrapped_badge_of_my_time), p.second, tile)
    }
}

@Composable
private fun Ranking(data: WrappedData, p: PosterPalette, artists: Boolean) {
    val people = data.topArtists.take(5)
    val songs = data.topSongs.take(5)
    val count = if (artists) people.size else songs.size
    val caption = if (artists) {
        val total = people.sumOf { it.sharePercent.toDouble() }.toFloat().coerceAtMost(100f)
        stringResource(R.string.wrapped_artist_total, percent(total))
    } else {
        stringResource(R.string.wrapped_song_total, formatNumber(songs.sumOf { it.plays.toLong() }), formatNumber(data.totalPlays.toLong()))
    }
    Type(stringResource(if (artists) R.string.wrapped_summary_top_artists else R.string.wrapped_summary_top_songs),
        58, Modifier.fillMaxWidth(), display = true)
    Type(caption, 20, Modifier.fillMaxWidth(), p.accent, serif = true)
    Spacer(Modifier.height(24.dp))
    repeat(count) { i ->
        val name: String
        val detail: String
        val stat: String
        val image: String?
        if (artists) {
            val person = people[i]
            name = person.name
            detail = stringResource(R.string.wrapped_minutes_value, formatNumber(person.minutes))
            stat = percent(person.sharePercent)
            image = person.imageUrl
        } else {
            val song = songs[i]
            name = song.title
            detail = song.artist
            stat = stringResource(R.string.wrapped_plays_short, song.plays)
            image = song.artUri
        }
        val first = i == 0
        val ink = if (first) p.ink else white
        val shape = when (i) {
            0 -> MaterialShapes.Cookie9Sided
            1 -> MaterialShapes.Puffy
            2 -> MaterialShapes.Clover4Leaf
            3 -> MaterialShapes.Sunny
            else -> MaterialShapes.Cookie12Sided
        }
        val badge = when (i) {
            0 -> p.ink
            1, 4 -> p.third
            2 -> p.second
            else -> p.accent
        }
        Row(
            Modifier.fillMaxWidth().height(if (first) 88.dp else 77.dp)
                .background(if (first) p.accent else Color.Transparent, RoundedCornerShape(26.dp))
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(28.dp).background(badge, shape.toShape()), contentAlignment = Alignment.Center) {
                Type((i + 1).toString(), 16, color = if (first) p.accent else p.ink)
            }
            Art(image, name, p, Modifier.size(if (first) 54.dp else 46.dp),
                if (artists) CircleShape else RoundedCornerShape(12.dp))
            Column(Modifier.weight(1f)) {
                Type(name, if (first) 21 else 19, color = ink, display = true, lines = if (name.length > 22) 2 else 1)
                Type(detail, 13, color = ink.copy(.82f), weight = FontWeight.Medium)
            }
            Type(stat, if (artists) 21 else 15, Modifier.widthIn(max = 68.dp), ink)
        }
    }
}

@Composable
private fun Albums(data: WrappedData, p: PosterPalette) {
    val albums = data.topAlbums.take(5)
    val top = albums.first()
    Type(stringResource(R.string.wrapped_label_top_albums), 54, Modifier.fillMaxWidth(), display = true)
    Spacer(Modifier.height(16.dp))
    Box(Modifier.fillMaxWidth().height(186.dp), contentAlignment = Alignment.Center) {
        albums.getOrNull(1)?.let {
            Art(it.artUri, it.name, p, Modifier.align(Alignment.CenterStart).size(130.dp).graphicsLayer { rotationZ = -11f },
                RoundedCornerShape(20.dp))
        }
        albums.getOrNull(2)?.let {
            Art(it.artUri, it.name, p, Modifier.align(Alignment.CenterEnd).size(130.dp).graphicsLayer { rotationZ = 11f },
                RoundedCornerShape(20.dp))
        }
        Art(top.artUri, top.name, p, Modifier.size(186.dp), RoundedCornerShape(26.dp))
    }
    Spacer(Modifier.height(24.dp))
    albums.forEachIndexed { i, album ->
        val ink = if (i == 0) p.ink else white
        Row(
            Modifier.fillMaxWidth().height(44.dp)
                .background(if (i == 0) p.accent else Color.Transparent, CircleShape).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Type((i + 1).toString(), 18, Modifier.width(18.dp), if (i == 0) ink else p.accent)
            Type(album.name, 18, Modifier.weight(1f), ink)
            Type(stringResource(R.string.wrapped_plays_short, album.plays), 14, Modifier.widthIn(max = 86.dp), ink)
        }
    }
}

@Composable
private fun ColumnScope.Genres(data: WrappedData, p: PosterPalette) {
    val genres = data.topGenres.take(5)
    val peak = genres.first().percent.coerceAtLeast(.01f)
    Type(stringResource(R.string.wrapped_my_genres), 60, Modifier.fillMaxWidth(), display = true)
    Spacer(Modifier.height(28.dp))
    genres.forEachIndexed { index, genre ->
        val ratio = (genre.percent / peak).coerceIn(0f, 1f)
        val color = when (index) {
            0 -> p.accent
            1 -> p.second
            2 -> p.third
            3 -> lerp(p.second, white, .6f)
            else -> lerp(p.accent, p.third, .5f)
        }
        Row(
            Modifier.align(Alignment.Start).fillMaxWidth(.63f + .37f * ratio)
                .height(if (index == 0) 106.dp else 70.dp)
                .background(color, RoundedCornerShape(14.dp, 60.dp, 60.dp, 14.dp)).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Type(genre.name, if (index == 0) 50 else 30, Modifier.weight(1f), p.ink, display = true)
            Type(String.format(Locale.getDefault(), "%.0f%%", genre.percent), 18, color = p.ink)
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun Clock(data: WrappedData, p: PosterPalette, morph: State<Float>) {
    val peak = data.peakHour ?: return
    val parts = dayParts(data.hourly)
    val active = parts.maxBy { it.second }
    val time = listeningTimeOf(data.hourly)
    Type(stringResource(R.string.wrapped_label_clock), 19, color = p.glow, serif = true)
    Spacer(Modifier.height(6.dp))
    Type(stringResource(time.type), 45, color = p.ink, display = true)
    Box(Modifier.size(300.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val max = data.hourly.maxOrNull()?.coerceAtLeast(1L) ?: 1L
            repeat(24) { hour ->
                val value = data.hourly.getOrNull(hour) ?: 0L
                val ratio = value.toFloat() / max
                val angle = hour * Math.PI / 12
                val ray = Offset(sin(angle).toFloat(), -cos(angle).toFloat())
                drawLine(if (hour == peak) p.glow else p.glow.copy(.18f + .52f * ratio),
                    center + ray * 77.dp.toPx(), center + ray * (84 + 53 * ratio).dp.toPx(),
                    if (hour == peak) 14.dp.toPx() else 9.dp.toPx(), StrokeCap.Round)
            }
        }
        Column(
            Modifier.size(134.dp).silhouette(MaterialShapes.Cookie12Sided, MaterialShapes.Circle, morph).background(p.base),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Type(WrappedViewModel.hourLabel(peak), 30, Modifier.widthIn(max = 108.dp), display = true)
            Type(stringResource(R.string.wrapped_clock_peak), 14, color = p.accent)
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        parts.forEach { part ->
            val selected = part == active
            Stat(percent(part.second), stringResource(part.first), if (selected) p.base else white.copy(.76f),
                Modifier.weight(1f).height(76.dp), if (selected) white else p.ink)
        }
    }
    data.loudestDay?.let {
        Spacer(Modifier.height(18.dp))
        Type(stringResource(R.string.wrapped_loudest) + " · " + it.getDisplayName(DayStyle.FULL, Locale.getDefault()), 17, color = p.ink)
    }
}

@Composable
private fun Habits(data: WrappedData, p: PosterPalette) {
    Type(stringResource(R.string.wrapped_my_habits), 54, Modifier.fillMaxWidth(), display = true)
    Spacer(Modifier.height(24.dp))
    Row(
        Modifier.fillMaxWidth().height(150.dp).background(p.accent, RoundedCornerShape(32.dp)).padding(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Type(formatNumber(data.activeDays.toLong()), 74, color = p.ink, display = true)
            Type(stringResource(R.string.wrapped_habits_active_days, data.daysInRange), 16, color = p.ink)
        }
        Canvas(Modifier.size(100.dp)) {
            val stroke = Stroke(width = 13.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(p.ink.copy(.12f), style = stroke)
            drawArc(p.ink, -90f, 360f * (data.activeDays.toFloat() / data.daysInRange.coerceAtLeast(1)).coerceIn(0f, 1f),
                false, style = stroke)
        }
    }
    Spacer(Modifier.height(6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val tile = Modifier.weight(1f).height(128.dp)
        Stat(formatNumber(data.longestStreakDays.toLong()), stringResource(R.string.wrapped_habits_streak), p.second, tile)
        Stat(formatSessionLength(data.longestSessionMinutes), stringResource(R.string.wrapped_habits_session), p.third, tile)
    }
    Spacer(Modifier.height(6.dp))
    Row(
        Modifier.fillMaxWidth().height(86.dp).background(white.copy(.13f), RoundedCornerShape(24.dp)).padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Type(formatNumber(data.totalSessions.toLong()), 42, Modifier.widthIn(max = 132.dp), p.accent, display = true)
        Type(stringResource(R.string.wrapped_habits_sessions), 19, Modifier.weight(1f), lines = 2)
    }
}

@Composable
private fun Personality(data: WrappedData, p: PosterPalette, morph: State<Float>) {
    val info = personalityInfo(data.personality)
    Type(stringResource(R.string.wrapped_label_personality), 22, color = p.accent, serif = true)
    Spacer(Modifier.height(26.dp))
    Box(Modifier.size(260.dp).silhouette(info.shape, MaterialShapes.Cookie9Sided, morph)
        .meshGradient(p.button), contentAlignment = Alignment.Center) {
        Icon(info.icon, null, Modifier.size(142.dp), p.base)
    }
    Spacer(Modifier.height(22.dp))
    Type(stringResource(info.title), 58, display = true, align = TextAlign.Center)
    Spacer(Modifier.height(16.dp))
    Type(stringResource(info.description), 19, Modifier.fillMaxWidth(.94f), lines = 4, align = TextAlign.Center,
        weight = FontWeight.Medium)
}

@Composable
private fun Recap(data: WrappedData, p: PosterPalette) {
    val song = data.topSongs.firstOrNull()
    Type(stringResource(R.string.wrapped_my_year), 46, Modifier.fillMaxWidth(), display = true)
    Spacer(Modifier.height(14.dp))
    Row(
        Modifier.fillMaxWidth().height(118.dp).background(p.accent, RoundedCornerShape(30.dp)).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (song != null) Art(song.artUri, song.title, p, Modifier.size(90.dp), MaterialShapes.Cookie9Sided.toShape())
        Column(Modifier.weight(1f)) {
            Type(formatNumber(data.totalMinutes), 64, color = p.ink, display = true)
            Type(stringResource(R.string.wrapped_minutes_unit), 17, color = p.ink)
        }
    }
    Spacer(Modifier.height(20.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        @Composable fun ListColumn(title: Int, names: List<String>) {
            if (names.isEmpty()) return
            Column(Modifier.weight(1f)) {
                Type(stringResource(title), 20, color = p.accent, serif = true)
                Spacer(Modifier.height(6.dp))
                names.take(5).forEachIndexed { i, name ->
                    Row(Modifier.height(30.dp), verticalAlignment = Alignment.CenterVertically) {
                        Type((i + 1).toString(), 15, Modifier.width(17.dp), p.accent)
                        Type(name, 15, Modifier.weight(1f))
                    }
                }
            }
        }
        ListColumn(R.string.wrapped_summary_top_artists, data.topArtists.map { it.name })
        ListColumn(R.string.wrapped_summary_top_songs, data.topSongs.map { it.title })
    }
    Spacer(Modifier.height(14.dp))
    @Composable fun Detail(label: Int, value: String) {
        Row(
            Modifier.fillMaxWidth().height(50.dp).background(white.copy(.13f), RoundedCornerShape(18.dp)).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Type(stringResource(label), 14, Modifier.weight(.36f), color = p.accent, weight = FontWeight.Medium)
            Type(value, 18, Modifier.weight(.64f), align = TextAlign.End)
        }
    }
    data.topGenres.firstOrNull()?.let {
        Detail(R.string.wrapped_summary_top_genre, it.name)
        Spacer(Modifier.height(6.dp))
    }
    Detail(R.string.wrapped_summary_personality, stringResource(personalityInfo(data.personality).title))
}
