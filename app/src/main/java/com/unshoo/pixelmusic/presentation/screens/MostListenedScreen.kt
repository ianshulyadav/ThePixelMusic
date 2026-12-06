package com.unshoo.pixelmusic.presentation.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.ToggleFloatingActionButtonDefaults.animateIcon
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.stats.PlaybackStatsRepository
import com.unshoo.pixelmusic.data.stats.StatsTimeRange
import com.unshoo.pixelmusic.presentation.components.EqualizerAnimation
import com.unshoo.pixelmusic.presentation.components.MiniPlayerHeight
import com.unshoo.pixelmusic.presentation.components.PlaylistBottomSheet
import com.unshoo.pixelmusic.presentation.components.SongInfoBottomSheet
import com.unshoo.pixelmusic.presentation.components.resolveNavBarOccupiedHeight
import com.unshoo.pixelmusic.presentation.viewmodel.PlaylistViewModel
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.presentation.components.SmartImage
import com.unshoo.pixelmusic.presentation.components.rememberArtworkCardColor
import com.unshoo.pixelmusic.presentation.navigation.Screen
import com.unshoo.pixelmusic.presentation.navigation.navigateSafely
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import com.unshoo.pixelmusic.presentation.viewmodel.StatsViewModel
import com.unshoo.pixelmusic.ui.theme.LocalPixelMusicDarkTheme
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** What the Most listened page ranks. Ordinals match the Home section's tabs. */
enum class MostListenedKind(val labelRes: Int, val icon: ImageVector) {
    SONGS(R.string.home_most_played_songs, Icons.Rounded.MusicNote),
    ALBUMS(R.string.home_most_played_albums, Icons.Rounded.Album),
    ARTISTS(R.string.home_most_played_artists, Icons.Rounded.Person)
}

private data class RankedEntry(
    val id: String,
    /** A played song's stats id: albums and artists find their page through it. */
    val songId: String? = null,
    val title: String,
    val subtitle: String?,
    val playCount: Int,
    val image: String?,
    val circular: Boolean,
    /** Stats ids of the songs played from this album or artist. */
    val playedSongIds: List<String> = emptyList()
)

private const val MAX_ENTRIES = 50

/**
 * Full "Most listened" ranking opened from the Home section: a podium for the top three,
 * the ranked list below, and a floating menu that switches between songs, albums and artists.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MostListenedScreen(
    navController: NavController,
    playerViewModel: PlayerViewModel,
    initialKind: Int,
    range: StatsTimeRange,
    statsViewModel: StatsViewModel = hiltViewModel()
) {
    LaunchedEffect(range) { statsViewModel.loadMostListened(range) }
    val summary by statsViewModel.mostListenedOverview.collectAsStateWithLifecycle()
    val artistImages by statsViewModel.artistImages.collectAsStateWithLifecycle()
    val currentSongId by remember(playerViewModel.stablePlayerState) {
        playerViewModel.stablePlayerState.map { it.currentSong?.id }
    }.collectAsStateWithLifecycle(initialValue = null)

    var kindIndex by rememberSaveable { mutableIntStateOf(initialKind.coerceIn(0, MostListenedKind.entries.lastIndex)) }
    val kind = MostListenedKind.entries[kindIndex]
    var menuExpanded by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = menuExpanded) { menuExpanded = false }

    val entriesByKind = remember(summary, artistImages) { summary?.let { buildEntries(it, artistImages) } }
    val entries = entriesByKind?.get(kind).orEmpty()

    // Full Song objects for the ranked songs, so ⋮ can open the song options sheet.
    val songEntries = entriesByKind?.get(MostListenedKind.SONGS).orEmpty()
    val songsById by androidx.compose.runtime.produceState(emptyMap<String, Song>(), songEntries) {
        value = loadSongsByStatsId(playerViewModel, songEntries.map { it.id })
    }
    var songForOptions by remember { mutableStateOf<Song?>(null) }

    val scope = rememberCoroutineScope()
    val onEntryClick: (RankedEntry) -> Unit = { entry ->
        when (kind) {
            MostListenedKind.SONGS -> scope.launch {
                val byId = songsById.ifEmpty { loadSongsByStatsId(playerViewModel, entries.map { it.id }) }
                val ordered = entries.mapNotNull { byId[it.id] }
                byId[entry.id]?.let { target ->
                    playerViewModel.showAndPlaySong(target, ordered, "Most listened")
                }
            }
            MostListenedKind.ALBUMS -> navController.navigateSafely(
                Screen.ListenedCollection.createRoute(
                    isArtist = false,
                    title = entry.title,
                    subtitle = entry.subtitle,
                    image = entry.image,
                    avatar = entry.subtitle?.let { artistImages[it.substringBefore(',').trim().lowercase()] },
                    songIds = entry.playedSongIds.ifEmpty { listOfNotNull(entry.songId) }
                )
            )
            MostListenedKind.ARTISTS -> navController.navigateSafely(
                Screen.ListenedCollection.createRoute(
                    isArtist = true,
                    title = entry.title,
                    subtitle = null,
                    image = entry.image,
                    avatar = null,
                    songIds = entry.playedSongIds.ifEmpty { listOfNotNull(entry.songId) }
                )
            )
        }
    }


    val scheme = MaterialTheme.colorScheme
    val isDark = LocalPixelMusicDarkTheme.current
    val heroColor = rememberArtworkCardColor(entries.firstOrNull()?.image, scheme.primaryContainer, isDark)

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    // 0 = header fully visible, 1 = header scrolled away (the compact bar takes over).
    val headerProgress by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / with(density) { 260.dp.toPx() }).coerceIn(0f, 1f)
        }
    }
    // The compact bar (solid, with the title) takes over once the big title has
    // scrolled under it, even when the list is too short to hide the whole header.
    val showCompactBar by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 ||
                listState.firstVisibleItemScrollOffset > with(density) { 200.dp.toPx() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(scheme.surface)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(460.dp)
                // The artwork gradient fades out as the header scrolls away.
                .graphicsLayer { alpha = 1f - headerProgress }
                .background(
                    Brush.verticalGradient(
                        0f to heroColor.copy(alpha = 0.85f),
                        1f to scheme.surface
                    )
                )
        )

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = statusBarTop + 64.dp + ListTopGap,
                bottom = MiniPlayerHeight + navBottom + 112.dp
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "header", contentType = "header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer { alpha = 1f - headerProgress }
                ) {
                    AnimatedContent(
                        targetState = kind,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "podium"
                    ) { shownKind ->
                        Podium(
                            entries = entriesByKind?.get(shownKind).orEmpty().take(3),
                            onClick = onEntryClick
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                    Text(
                        text = stringResource(R.string.home_most_played_title),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    KindChip(
                        kind = kind,
                        totalPlays = entries.sumOf { it.playCount },
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                }
            }

            if (summary != null && entries.isEmpty()) {
                item(key = "empty", contentType = "empty") {
                    Text(
                        text = stringResource(R.string.most_listened_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            }

            itemsIndexed(entries, key = { _, e -> "${kind.name}_${e.id}" }, contentType = { _, _ -> "row" }) { index, entry ->
                RankedRow(
                    rank = index + 1,
                    entry = entry,
                    showChevron = kind != MostListenedKind.SONGS,
                    isPlaying = kind == MostListenedKind.SONGS && currentSongId != null &&
                        (entry.id == currentSongId || songsById[entry.id]?.id == currentSongId),
                    onClick = { onEntryClick(entry) },
                    onMoreClick = if (kind == MostListenedKind.SONGS) {
                        songsById[entry.id]?.let { song -> { songForOptions = song } }
                    } else null,
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .animateItem()
                )
            }
            // A short list could not scroll the header away, leaving a gap under the
            // compact bar: pad it so the rows can always reach the bar.
            item(key = "fill", contentType = "fill") {
                val viewportPx = listState.layoutInfo.viewportSize.height
                val fill = with(density) {
                    val rows = (RowHeight + 8.dp) * entries.size
                    val pads = statusBarTop + 64.dp + ListTopGap + MiniPlayerHeight + navBottom + 112.dp
                    (viewportPx.toDp() - pads - rows).coerceAtLeast(0.dp)
                }
                Spacer(Modifier.height(fill))
            }
        }

        // Top bar: back button always, title once the big header has scrolled away.
        val barColor by animateColorAsState(
            if (showCompactBar) lerp(scheme.surfaceContainer, heroColor, 0.18f) else Color.Transparent,
            label = "mostListenedBar"
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(barColor)
                .padding(top = statusBarTop)
                .height(64.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { navController.popBackStack() },
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = if (showCompactBar) lerp(heroColor, Color.White, 0.8f) else scheme.surfaceContainerHighest,
                    contentColor = if (showCompactBar) Color(0xFF1B1B1F) else scheme.onSurface
                )
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
            }
            AnimatedVisibility(visible = showCompactBar, enter = fadeIn(), exit = fadeOut()) {
                Text(
                    text = stringResource(R.string.home_most_played_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    modifier = Modifier.padding(start = 12.dp)
                )
            }
        }

        FloatingActionButtonMenu(
            expanded = menuExpanded,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = MiniPlayerHeight + navBottom + 8.dp),
            button = {
                ToggleFloatingActionButton(
                    checked = menuExpanded,
                    onCheckedChange = { menuExpanded = it }
                ) {
                    val icon by remember {
                        derivedStateOf { if (checkedProgress > 0.5f) Icons.Rounded.Close else Icons.Rounded.FilterList }
                    }
                    Icon(
                        painter = rememberVectorPainter(icon),
                        contentDescription = stringResource(R.string.most_listened_filter),
                        modifier = Modifier.animateIcon({ checkedProgress })
                    )
                }
            }
        ) {
            MostListenedKind.entries.forEach { option ->
                // Only the kind being shown is coloured; the others stay neutral.
                val selected = option == kind
                FloatingActionButtonMenuItem(
                    containerColor = if (selected) scheme.primaryContainer else scheme.surfaceContainerHighest,
                    contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                    onClick = {
                        kindIndex = option.ordinal
                        menuExpanded = false
                        scope.launch { listState.scrollToItem(0) }
                    },
                    icon = { Icon(option.icon, contentDescription = null) },
                    text = { Text(stringResource(option.labelRes)) }
                )
            }
        }

        songForOptions?.let { song ->
            MostListenedSongOptions(
                song = song,
                rankedSongs = songEntries.mapNotNull { songsById[it.id] },
                navController = navController,
                playerViewModel = playerViewModel,
                onDismiss = { songForOptions = null }
            )
        }
    }
}

/**
 * Looks up library songs for playback-stats song ids. Stats keep YouTube songs as
 * "youtube_<videoId>" while the library returns them under a numeric id, so a song also
 * matches through its YouTube id.
 */
internal suspend fun loadSongsByStatsId(playerViewModel: PlayerViewModel, statsIds: List<String>): Map<String, Song> {
    if (statsIds.isEmpty()) return emptyMap()
    val songs = playerViewModel.getSongs(statsIds)
    return statsIds.mapNotNull { id ->
        songs.firstOrNull { song ->
            song.id == id ||
                (!song.youtubeId.isNullOrBlank() && id == "youtube_${song.youtubeId}") ||
                song.contentUriString == "youtube://" + id.removePrefix("youtube_")
        }?.let { id to it }
    }.toMap()
}

/** The song options sheet (as in Search), plus the playlist picker it can open. */
@Composable
internal fun MostListenedSongOptions(
    song: Song,
    rankedSongs: List<Song>,
    navController: NavController,
    playerViewModel: PlayerViewModel,
    onDismiss: () -> Unit
) {
    val playlistViewModel: PlaylistViewModel = hiltViewModel()
    val playlistUiState by playlistViewModel.uiState.collectAsStateWithLifecycle()
    val favoriteSongIds by playerViewModel.favoriteSongIds.collectAsStateWithLifecycle()
    val navBarCompactMode by playerViewModel.navBarCompactMode.collectAsStateWithLifecycle()
    val systemNavBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var showPlaylistSheet by remember { mutableStateOf(false) }

    if (showPlaylistSheet) {
        PlaylistBottomSheet(
            playlistUiState = playlistUiState,
            songs = listOf(song),
            onDismiss = {
                showPlaylistSheet = false
                onDismiss()
            },
            bottomBarHeight = resolveNavBarOccupiedHeight(systemNavBarInset, navBarCompactMode),
            playerViewModel = playerViewModel,
        )
        return
    }

    SongInfoBottomSheet(
        song = song,
        playerViewModel = playerViewModel,
        isFavorite = favoriteSongIds.contains(song.id),
        onToggleFavorite = { playerViewModel.toggleFavoriteSpecificSong(song) },
        onDismiss = onDismiss,
        onPlaySong = {
            playerViewModel.showAndPlaySong(song, rankedSongs.ifEmpty { listOf(song) }, "Most listened")
            onDismiss()
        },
        onAddToQueue = {
            playerViewModel.addSongToQueue(song)
            onDismiss()
        },
        onAddNextToQueue = {
            playerViewModel.addSongNextToQueue(song)
            onDismiss()
        },
        onAddToPlayList = { showPlaylistSheet = true },
        onDeleteFromDevice = playerViewModel::deleteFromDevice,
        onNavigateToAlbum = {
            onDismiss()
            navController.navigateSafely(Screen.AlbumDetail.createRoute(song.albumId))
        },
        onNavigateToArtist = {
            onDismiss()
            navController.navigateSafely(Screen.ArtistDetail.createRoute(song.artistId))
        },
        onNavigateToArtistById = { artistId ->
            onDismiss()
            navController.navigateSafely(Screen.ArtistDetail.createRoute(artistId))
        },
        onEditSong = { newTitle, newArtist, newAlbum, newAlbumArtist, newComposer, newGenre, newLyrics, newTrackNumber, newDiscNumber, replayGainTrackGainDb, replayGainAlbumGainDb, coverArtUpdate ->
            playerViewModel.editSongMetadata(
                song, newTitle, newArtist, newAlbum, newAlbumArtist, newComposer, newGenre, newLyrics,
                newTrackNumber, newDiscNumber, replayGainTrackGainDb, replayGainAlbumGainDb, coverArtUpdate
            )
        },
        generateAiMetadata = { fields -> playerViewModel.generateAiMetadata(song, fields) },
        removeFromListTrigger = {}
    )
}

private fun buildEntries(
    summary: PlaybackStatsRepository.PlaybackStatsSummary,
    artistImages: Map<String, String>
): Map<MostListenedKind, List<RankedEntry>> {
    val songs = summary.topSongs.take(MAX_ENTRIES).map {
        RankedEntry(it.songId, it.songId, it.title, it.artist.takeIf(String::isNotBlank), it.playCount, it.albumArtUri, circular = false)
    }
    val albums = summary.topAlbums.take(MAX_ENTRIES).map {
        RankedEntry(it.album, it.songId, it.album, it.artist?.takeIf(String::isNotBlank), it.playCount, it.albumArtUri, circular = false, playedSongIds = it.songIds)
    }
    val allSongs = summary.topSongs + summary.songs
    val artists = summary.topArtists
        .filterNot { a ->
            val n = a.artist.trim().lowercase()
            n.isEmpty() || n == "<unknown>" || n == "unknown" || n == "unknown artist"
        }
        .take(MAX_ENTRIES)
        .map { artist ->
            val artistSong = allSongs.firstOrNull { song ->
                song.artist.equals(artist.artist, ignoreCase = true) ||
                    song.artist.split(",", "&", " feat.", " ft.").any { it.trim().equals(artist.artist, ignoreCase = true) }
            }
            val art = artistImages[artist.artist.trim().lowercase()] ?: artistSong?.albumArtUri
            RankedEntry(artist.artist, artist.songIds.firstOrNull() ?: artistSong?.songId, artist.artist, null, artist.playCount, art, circular = true, playedSongIds = artist.songIds)
        }
    return mapOf(
        MostListenedKind.SONGS to songs,
        MostListenedKind.ALBUMS to albums,
        MostListenedKind.ARTISTS to artists
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Podium(entries: List<RankedEntry>, onClick: (RankedEntry) -> Unit) {
    if (entries.isEmpty()) {
        Spacer(Modifier.height(180.dp))
        return
    }
    val scheme = MaterialTheme.colorScheme
    // Visual order: 2nd, 1st, 3rd.
    val slots = listOf(1, 0, 2)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        slots.forEach { slot ->
            val entry = entries.getOrNull(slot)
            Box(modifier = Modifier.weight(1f)) {
                if (entry != null) {
                    val (pillarHeight, imageSize, colors) = when (slot) {
                        // Tall enough that the rank and plays stay clear of the artwork above.
                        0 -> Triple(132.dp, 88.dp, scheme.primaryContainer to scheme.onPrimaryContainer)
                        1 -> Triple(112.dp, 72.dp, scheme.secondaryContainer to scheme.onSecondaryContainer)
                        else -> Triple(104.dp, 72.dp, scheme.tertiaryContainer to scheme.onTertiaryContainer)
                    }
                    PodiumStep(
                        rank = slot + 1,
                        entry = entry,
                        pillarHeight = pillarHeight,
                        imageSize = imageSize,
                        container = colors.first,
                        content = colors.second,
                        // Each step has its own shape: scalloped for 1st, soft hexagon for 2nd,
                        // circle for 3rd.
                        imageShape = when (slot) {
                            0 -> MaterialShapes.Cookie12Sided.toShape()
                            1 -> MaterialShapes.Cookie6Sided.toShape()
                            else -> CircleShape
                        },
                        onClick = { onClick(entry) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PodiumStep(
    rank: Int,
    entry: RankedEntry,
    pillarHeight: Dp,
    imageSize: Dp,
    container: Color,
    content: Color,
    imageShape: Shape,
    onClick: () -> Unit
) {
    val overlap = 20.dp + PodiumOutline
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 12.dp, bottomEnd = 12.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .padding(top = imageSize - overlap)
                .fillMaxWidth()
                .height(pillarHeight)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 12.dp, bottomEnd = 12.dp))
                .background(container)
                .padding(bottom = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Bottom
        ) {
            Text(
                text = rank.toString(),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = content
            )
            Text(
                text = stringResource(R.string.presentation_batch_g_stats_n_plays, entry.playCount),
                style = MaterialTheme.typography.labelSmall,
                color = content.copy(alpha = 0.8f),
                maxLines = 1
            )
        }
        // Dark outline around the artwork, following its shape.
        Box(
            modifier = Modifier
                .zIndex(1f)
                .size(imageSize + PodiumOutline * 2)
                .clip(imageShape)
                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                .padding(PodiumOutline)
        ) {
            SmartImage(
                model = entry.image,
                contentDescription = entry.title,
                shape = imageShape,
                targetSize = PodiumImageSize,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun KindChip(kind: MostListenedKind, totalPlays: Int, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    AnimatedContent(
        targetState = kind to totalPlays,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "kindChip",
        modifier = modifier
    ) { (shownKind, plays) ->
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(scheme.primaryContainer)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = shownKind.icon,
                contentDescription = null,
                tint = scheme.onPrimaryContainer,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.most_listened_kind_plays, stringResource(shownKind.labelRes), plays),
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onPrimaryContainer
            )
        }
    }
}

@Composable
private fun RankedRow(
    rank: Int,
    entry: RankedEntry,
    showChevron: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onMoreClick: (() -> Unit)? = null
) {
    val scheme = MaterialTheme.colorScheme
    val isDark = LocalPixelMusicDarkTheme.current
    val container = rememberArtworkCardColor(entry.image, scheme.surfaceContainerHigh, isDark)
    val lightContainer = container.luminance() > 0.45f
    val content = if (lightContainer) Color(0xFF1B1B1F) else Color(0xFFF6F2FA)
    val rankBg = lerp(container, Color.White, if (lightContainer) 0.45f else 0.62f)
    val moreBg = lerp(container, if (lightContainer) Color.Black else Color.White, 0.10f)
    // The playing song's row turns into a full pill with an outline.
    val corner by animateDpAsState(if (isPlaying) 40.dp else 20.dp, label = "rowCorner")
    val shape = RoundedCornerShape(corner)
    // Its artwork turns round too.
    val artCorner by animateDpAsState(if (isPlaying) 27.dp else 12.dp, label = "rowArtCorner")

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(RowHeight)
            .clip(shape)
            .background(container)
            .then(if (isPlaying) Modifier.border(2.dp, rankBg, shape) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Rank in a tall pill.
        Box(
            modifier = Modifier
                .size(width = 38.dp, height = 48.dp)
                .clip(CircleShape)
                .background(rankBg),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = rank.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF1B1B1F)
            )
        }
        Spacer(Modifier.width(12.dp))
        SmartImage(
            model = entry.image,
            contentDescription = entry.title,
            shape = if (entry.circular) CircleShape else RoundedCornerShape(artCorner),
            targetSize = RowImageSize,
            modifier = Modifier.size(54.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = entry.subtitle ?: stringResource(R.string.presentation_batch_g_stats_n_plays, entry.playCount),
                style = MaterialTheme.typography.bodyMedium,
                color = content.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (isPlaying) {
            EqualizerAnimation(
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .size(width = 16.dp, height = 16.dp),
                color = content
            )
        }
        if (onMoreClick != null) {
            // Song options (⋮) in a pill, like the rank.
            Box(
                modifier = Modifier
                    .padding(start = 4.dp)
                    .size(width = 38.dp, height = 48.dp)
                    .clip(CircleShape)
                    .background(moreBg)
                    .clickable(onClick = onMoreClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.MoreVert,
                    contentDescription = stringResource(R.string.presentation_batch_g_selection_cd_more),
                    tint = content
                )
            }
        } else if (showChevron) {
            // Albums and artists: a plain arrow; the row opens the page.
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = content.copy(alpha = 0.7f),
                modifier = Modifier.padding(start = 8.dp, end = 4.dp)
            )
        }
    }
}

private val PodiumImageSize = coil.size.Size(256, 256)
private val PodiumOutline = 3.dp
private val RowHeight = 80.dp
/** Space between the compact bar and the first row once scrolled. */
private val ListTopGap = 12.dp
private val RowImageSize = coil.size.Size(160, 160)
