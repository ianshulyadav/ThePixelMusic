@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.unshoo.pixelmusic.presentation.screens.lossless

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.feed.YouTubeMusicTrack
import com.unshoo.pixelmusic.data.lossless.SourceCheckService
import com.unshoo.pixelmusic.data.lossless.constants.AudioSourceType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

internal typealias SongSearch = suspend (String) -> List<YouTubeMusicTrack>

@Composable
internal fun ModuleSongTest(source: AudioSourceType, search: SongSearch, busy: Boolean, onRunning: (Boolean) -> Unit) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<YouTubeMusicTrack>()) }
    var searching by remember { mutableStateOf(false) }
    var searchFailed by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf<YouTubeMusicTrack?>(null) }
    var test by remember { mutableStateOf(SourceCheckService.SongTest()) }
    var attempt by remember { mutableIntStateOf(0) }
    val song = chosen
    val running = song != null && test.error == null && !test.played

    // Leaving the module or changing the query cancels the lookup and releases the sample player.
    LaunchedEffect(query, song, attempt) {
        if (song == null) {
            if (query.isBlank()) return@LaunchedEffect
            searching = true
            try {
                delay(350)
                val matches = withTimeoutOrNull(12_000L) { search(query.trim()) }
                searchFailed = matches == null
                results = matches.orEmpty()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                searchFailed = true
            } finally {
                searching = false
            }
        } else {
            test = SourceCheckService.testSong(
                context, source, song.title, song.artist, song.album,
                song.durationSeconds?.takeIf { it > 0 }?.times(1000L),
            ) { test = it }
        }
    }
    LaunchedEffect(running) { onRunning(running) }

    fun editQuery(value: String) {
        query = value
        chosen = null
        results = emptyList()
        test = SourceCheckService.SongTest()
        searchFailed = false
        searching = value.isNotBlank()
    }

    Text(stringResource(R.string.module_test_title), Modifier.padding(top = 16.dp, start = 8.dp).semantics { heading() },
        style = MaterialTheme.typography.titleLarge)
    Text(stringResource(if (source == AudioSourceType.MONOCHROME) R.string.module_probe_hint else R.string.module_test_hint), Modifier.padding(horizontal = 8.dp),
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    TextField(
        value = query, onValueChange = ::editQuery,
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        shape = RoundedCornerShape(28.dp),
        colors = TextFieldDefaults.colors(
            unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
            focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
        ),
        singleLine = true,
        placeholder = { Text(stringResource(R.string.module_test_search)) },
        leadingIcon = { Icon(Icons.Outlined.Search, null) },
        trailingIcon = {
            if (query.isNotEmpty()) IconButton(onClick = { editQuery("") }) {
                Icon(Icons.Outlined.Close, stringResource(R.string.module_test_clear))
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
    )
    when {
        song != null -> {
            SongRow(song, enabled = !busy && !running, retry = true) {
                test = SourceCheckService.SongTest()
                attempt++
            }
            Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.fillMaxWidth().padding(18.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    TestStep(stringResource(R.string.module_test_find), test.recording ?: "${song.title} · ${song.artist}", true)
                    TestStep(stringResource(R.string.module_test_stream),
                        test.quality ?: test.error ?: stringResource(R.string.module_test_opening),
                        test.quality != null, test.quality == null && test.error != null)
                    if (test.quality != null) {
                        TestStep(stringResource(R.string.module_test_play),
                            test.error ?: test.detail ?: stringResource(if (test.played) R.string.module_test_decoded else R.string.module_test_decoding),
                            test.played, test.error != null)
                    }
                }
            }
        }
        searching -> LinearProgressIndicator(Modifier.fillMaxWidth())
        searchFailed -> TextButton(onClick = { attempt++ }) { Text(stringResource(R.string.module_search_retry)) }
        results.isNotEmpty() -> results.forEach { track ->
            SongRow(track, enabled = !busy, retry = false) {
                focus.clearFocus()
                chosen = track
            }
        }
        query.isNotBlank() -> Text(stringResource(R.string.module_test_empty), Modifier.padding(8.dp))
    }
}

@Composable
private fun SongRow(song: YouTubeMusicTrack, enabled: Boolean, retry: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(MaterialTheme.shapes.medium), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.MusicNote, null)
                AsyncImage(song.artworkUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Column(Modifier.weight(1f)) {
                Text(song.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(song.artist, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (retry && enabled) Icon(Icons.Outlined.Refresh, stringResource(R.string.module_retry))
            if (!retry) Icon(Icons.Outlined.PlayArrow, stringResource(R.string.module_test_title))
        }
    }
}

@Composable
private fun TestStep(label: String, detail: String, done: Boolean, failed: Boolean = false) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        when {
            done -> Icon(Icons.Outlined.CheckCircle, stringResource(R.string.module_test_passed), tint = MaterialTheme.colorScheme.primary)
            failed -> Icon(Icons.Outlined.ErrorOutline, stringResource(R.string.module_test_failed), tint = MaterialTheme.colorScheme.error)
            else -> LoadingIndicator(Modifier.size(24.dp))
        }
        Column {
            Text(label, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodyMedium,
                color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
