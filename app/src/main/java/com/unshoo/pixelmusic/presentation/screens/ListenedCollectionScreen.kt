package com.unshoo.pixelmusic.presentation.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.presentation.components.ExpressiveScrollBar
import com.unshoo.pixelmusic.presentation.components.MiniPlayerHeight
import com.unshoo.pixelmusic.presentation.components.PlaylistBottomSheet
import com.unshoo.pixelmusic.presentation.components.SmartImage
import com.unshoo.pixelmusic.presentation.components.resolveNavBarOccupiedHeight
import com.unshoo.pixelmusic.presentation.navigation.Screen
import com.unshoo.pixelmusic.presentation.navigation.navigateSafely
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import com.unshoo.pixelmusic.presentation.viewmodel.PlaylistViewModel
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Songs of one album played from a listened artist, for the artist layout. */
private data class ListenedAlbumGroup(
    val key: String,
    val title: String,
    val year: Int?,
    val art: String?,
    val songs: List<Song>
)

private val HeaderHeight = 254.dp
private val ActionHeight = 60.dp
private val ActionPadding = 12.dp
private val ActionRowHeight = ActionHeight + ActionPadding * 2

/**
 * An album or artist opened from Most listened. It lists only the songs played
 * from it: an album as song cards, an artist as album groups of song cards.
 */
@Composable
fun ListenedCollectionScreen(
    navController: NavController,
    playerViewModel: PlayerViewModel,
    isArtist: Boolean,
    title: String,
    subtitle: String?,
    image: String?,
    avatar: String?,
    songIds: List<String>
) {
    val songs by produceState<List<Song>?>(initialValue = null, songIds) {
        val byId = loadSongsByStatsId(playerViewModel, songIds)
        value = songIds.mapNotNull { byId[it] }.distinctBy { it.id }
    }
    val currentSongId by remember(playerViewModel.stablePlayerState) {
        playerViewModel.stablePlayerState.map { it.currentSong?.id }
    }.collectAsStateWithLifecycle(initialValue = null)
    var songForOptions by remember { mutableStateOf<Song?>(null) }
    var songsForPlaylist by remember { mutableStateOf<List<Song>?>(null) }
    val expanded = remember { mutableStateMapOf<String, Boolean>() }
    val scope = rememberCoroutineScope()

    val scheme = rememberListenedColors(image)
    val background = scheme.surface
    val cardColor = scheme.surfaceContainerLow
    val groupColor = scheme.surfaceContainerLow
    val sideButtonColor = scheme.surfaceContainerHighest
    val playButtonColor = lerp(Color(0xFFF7F2F2), scheme.primary, 0.24f)
    val loaded = songs.orEmpty()
    val groups = remember(loaded) {
        loaded.groupBy { it.album.ifBlank { it.title } }
            .map { (album, albumSongs) ->
                ListenedAlbumGroup(
                    key = album,
                    title = album,
                    year = albumSongs.mapNotNull { s -> s.year.takeIf { it > 0 } }.maxOrNull(),
                    art = albumSongs.firstNotNullOfOrNull { it.albumArtUriString },
                    songs = albumSongs
                )
            }
    }
    val totalMinutes = remember(loaded) { (loaded.sumOf { it.duration.coerceAtLeast(0L) } / 60_000L).toInt() }
    val queueName = title.ifBlank { "Most listened" }
    val playSong: (Song, List<Song>) -> Unit = { song, context ->
        playerViewModel.showAndPlaySong(song, context, queueName)
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    val listState = rememberLazyListState()
    val barHeight = statusTop + 60.dp
    val collapseAt = with(LocalDensity.current) { (HeaderHeight - barHeight).roundToPx() }
    val collapsed by remember(listState, collapseAt) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset >= collapseAt
        }
    }
    val songCount = if (loaded.size == 1) stringResource(R.string.listened_one_song)
        else stringResource(R.string.listened_songs, loaded.size)
    val albumCount = if (groups.size == 1) stringResource(R.string.listened_one_album)
        else stringResource(R.string.listened_albums, groups.size)
    val bottomInset = navBottom + if (currentSongId == null) 0.dp else MiniPlayerHeight

    MaterialTheme(colorScheme = scheme) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(background)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = listState,
                contentPadding = PaddingValues(bottom = bottomInset + 32.dp)
            ) {
                item(key = "header") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(HeaderHeight)
                    ) {
                        SmartImage(
                            model = image,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0f to background.copy(alpha = 0.15f),
                                        0.45f to background.copy(alpha = 0.35f),
                                        1f to background
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.headlineLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(10.dp))
                            if (isArtist) {
                                Text(
                                    text = albumCount,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = scheme.onSurfaceVariant
                                )
                            } else if (!subtitle.isNullOrBlank()) {
                                ArtistChip(
                                    name = subtitle,
                                    avatar = avatar,
                                    color = sideButtonColor,
                                    onClick = {
                                        scope.launch {
                                            val artistName = subtitle.substringBefore(',').trim()
                                            val id = playerViewModel.resolveArtistIdByName(artistName)
                                            navController.navigateSafely(
                                                id?.let { Screen.ArtistDetail.createRoute(it) }
                                                    ?: Screen.ArtistDetail.createRoute(android.net.Uri.encode(artistName))
                                            )
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                item(key = "actions") { Spacer(Modifier.height(ActionRowHeight)) }

                item(key = "count") {
                    Text(
                        text = if (totalMinutes >= 60) {
                            stringResource(R.string.listened_count_hours, songCount, totalMinutes / 60, totalMinutes % 60)
                        } else stringResource(R.string.listened_count_duration, songCount, totalMinutes),
                        style = MaterialTheme.typography.titleSmall,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 24.dp, top = 12.dp, bottom = 10.dp)
                    )
                }

                if (songs == null) {
                    item(key = "loading") {
                        Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                } else if (!isArtist) {
                    itemsIndexed(loaded, key = { _, song -> song.id }) { index, song ->
                        ListenedSongCard(
                            song = song,
                            isPlaying = song.id == currentSongId,
                            color = cardColor,
                            shape = segmentShape(index, loaded.size),
                            onClick = { playSong(song, loaded) },
                            onMore = { songForOptions = song },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                        )
                    }
                } else {
                    groups.forEach { group ->
                        item(key = "group_${group.key}") {
                            val isOpen = expanded[group.key] ?: true
                            ListenedAlbumGroupCard(
                                group = group,
                                isOpen = isOpen,
                                currentSongId = currentSongId,
                                groupColor = groupColor,
                                cardColor = cardColor,
                                onToggle = { expanded[group.key] = !isOpen },
                                onPlayGroup = { group.songs.firstOrNull()?.let { playSong(it, group.songs) } },
                                onSongClick = { song -> playSong(song, loaded) },
                                onSongMore = { songForOptions = it },
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // Follow the artwork until the controls meet the compact title bar.
            Row(
                modifier = Modifier
                    .offset {
                        val scroll = if (listState.firstVisibleItemIndex == 0) {
                            listState.firstVisibleItemScrollOffset
                        } else collapseAt
                        IntOffset(0, HeaderHeight.roundToPx() - scroll.coerceAtMost(collapseAt))
                    }
                    .fillMaxWidth()
                    .background(background)
                    .padding(horizontal = 38.dp, vertical = ActionPadding),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                ActionSegment(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp, topEnd = 10.dp, bottomEnd = 10.dp),
                    color = sideButtonColor,
                    onClick = { if (loaded.isNotEmpty()) playerViewModel.playSongsShuffled(loaded, queueName, startAtZero = true) }
                ) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = stringResource(R.string.cd_shuffle_play_album), tint = scheme.onSurface)
                }
                ActionSegment(
                    modifier = Modifier.weight(2f),
                    shape = RoundedCornerShape(10.dp),
                    color = playButtonColor,
                    onClick = { loaded.firstOrNull()?.let { playSong(it, loaded) } }
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color(0xFF1F1A1A))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.play_playback),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color(0xFF1F1A1A)
                    )
                }
                ActionSegment(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp, topEnd = 28.dp, bottomEnd = 28.dp),
                    color = sideButtonColor,
                    onClick = { if (loaded.isNotEmpty()) songsForPlaylist = loaded }
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.cd_add_to_playlist), tint = scheme.onSurface)
                }
            }

            AnimatedVisibility(visible = collapsed, enter = fadeIn(), exit = fadeOut()) {
                Column(
                    Modifier.fillMaxWidth().background(background).padding(top = statusTop)
                        .height(60.dp).padding(start = 68.dp, end = 20.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                        color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (isArtist) albumCount else listOfNotNull(subtitle, songCount).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            ExpressiveScrollBar(
                listState = listState,
                modifier = Modifier.align(Alignment.CenterEnd).padding(top = barHeight + ActionRowHeight, bottom = bottomInset + 8.dp)
            )
            IconButton(
                onClick = { navController.popBackStack() },
                modifier = Modifier
                    .padding(start = 12.dp, top = statusTop + 8.dp)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.35f))
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = Color.White
                )
            }
        }
    }

    songForOptions?.let { song ->
        MostListenedSongOptions(
            song = song,
            rankedSongs = loaded,
            navController = navController,
            playerViewModel = playerViewModel,
            onDismiss = { songForOptions = null }
        )
    }

    songsForPlaylist?.let { playlistSongs ->
        val playlistViewModel: PlaylistViewModel = hiltViewModel()
        val playlistUiState by playlistViewModel.uiState.collectAsStateWithLifecycle()
        val navBarCompactMode by playerViewModel.navBarCompactMode.collectAsStateWithLifecycle()
        PlaylistBottomSheet(
            playlistUiState = playlistUiState,
            songs = playlistSongs,
            onDismiss = { songsForPlaylist = null },
            bottomBarHeight = resolveNavBarOccupiedHeight(navBottom, navBarCompactMode),
            playerViewModel = playerViewModel,
        )
    }
}

/** Rounded at the list's outer ends, nearly square where cards meet. */
private fun segmentShape(index: Int, count: Int): Shape {
    val outer = 22.dp
    val inner = 6.dp
    return RoundedCornerShape(
        topStart = if (index == 0) outer else inner,
        topEnd = if (index == 0) outer else inner,
        bottomStart = if (index == count - 1) outer else inner,
        bottomEnd = if (index == count - 1) outer else inner
    )
}

@Composable
private fun ActionSegment(
    modifier: Modifier,
    shape: Shape,
    color: Color,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Row(
        modifier = modifier
            .height(ActionHeight)
            .clip(shape)
            .background(color)
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) { content() }
}

@Composable
private fun ArtistChip(name: String, avatar: String?, color: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(color)
            .clickable(onClick = onClick)
            .padding(start = 6.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center
        ) {
            if (avatar != null) {
                SmartImage(model = avatar, contentDescription = null, modifier = Modifier.fillMaxSize())
            } else {
                Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = name,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ListenedSongCard(
    song: Song,
    isPlaying: Boolean,
    color: Color,
    shape: Shape,
    onClick: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(color)
            .clickable(onClick = onClick)
            .padding(start = 20.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                color = if (isPlaying) scheme.primary else scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = song.displayArtist,
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onMore) {
            Icon(
                Icons.Rounded.MoreVert,
                contentDescription = stringResource(R.string.presentation_batch_g_selection_cd_more),
                tint = scheme.onSurface
            )
        }
    }
}

@Composable
private fun ListenedAlbumGroupCard(
    group: ListenedAlbumGroup,
    isOpen: Boolean,
    currentSongId: String?,
    groupColor: Color,
    cardColor: Color,
    onToggle: () -> Unit,
    onPlayGroup: () -> Unit,
    onSongClick: (Song) -> Unit,
    onSongMore: (Song) -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(groupColor)
            .padding(bottom = if (isOpen) 8.dp else 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(start = 8.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SmartImage(
                model = group.art,
                contentDescription = null,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.size(64.dp)
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = group.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val count = if (group.songs.size == 1) stringResource(R.string.listened_one_song)
                else stringResource(R.string.listened_songs, group.songs.size)
                Text(
                    text = group.year?.let { "$it • $count" } ?: count,
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 14.sp,
                    color = scheme.onSurfaceVariant
                )
            }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(scheme.primaryContainer)
                    .clickable(onClick = onPlayGroup),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(R.string.play_playback), tint = scheme.onPrimaryContainer)
            }
            IconButton(onClick = onToggle) {
                Icon(
                    if (isOpen) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = scheme.onSurface
                )
            }
        }
        if (isOpen) {
            group.songs.forEachIndexed { index, song ->
                ListenedSongCard(
                    song = song,
                    isPlaying = song.id == currentSongId,
                    color = cardColor,
                    shape = segmentShape(index, group.songs.size),
                    onClick = { onSongClick(song) },
                    onMore = { onSongMore(song) },
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}
