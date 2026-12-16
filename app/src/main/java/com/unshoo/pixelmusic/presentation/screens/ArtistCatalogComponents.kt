package com.unshoo.pixelmusic.presentation.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.presentation.components.SmartImage
import com.unshoo.pixelmusic.presentation.viewmodel.ArtistDetailUiState

@Composable
internal fun <T> ArtistShelf(
    entries: List<T>,
    key: (T) -> Any,
    card: @Composable (T) -> Unit
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 6.dp)
    ) {
        items(entries, key = key) { card(it) }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ArtistMediaCard(
    title: String,
    subtitle: String?,
    image: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.width(156.dp),
    video: Boolean = false,
    portrait: Boolean = false
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val radius by animateDpAsState(
        if (pressed) 12.dp else 24.dp,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "Artist card press"
    )
    val align = if (portrait) TextAlign.Center else TextAlign.Start
    Card(
        onClick = onClick,
        interactionSource = interaction,
        modifier = if (video) Modifier.width(264.dp) else modifier,
        shape = RoundedCornerShape(radius),
        colors = CardDefaults.cardColors(
            containerColor = if (portrait) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(Modifier.fillMaxWidth().padding(10.dp)) {
            Box {
                SmartImage(
                    model = image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    shape = if (portrait) CircleShape else MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().aspectRatio(if (video) 16f / 9f else 1f)
                )
                if (video) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, Modifier.padding(6.dp))
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = title,
                modifier = Modifier.fillMaxWidth(),
                textAlign = align,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = align,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun ArtistAbout(description: String) {
    var expanded by rememberSaveable(description) { mutableStateOf(false) }
    var truncated by remember(description) { mutableStateOf(false) }
    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(Modifier.padding(20.dp).animateContentSize()) {
            Text(stringResource(R.string.screen_about), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            Text(
                description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (expanded) Int.MAX_VALUE else 4,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (!expanded) truncated = it.hasVisualOverflow }
            )
            if (expanded || truncated) {
                TextButton(onClick = { expanded = !expanded }) {
                    Text(stringResource(if (expanded) R.string.artist_show_less else R.string.artist_read_more))
                }
            }
        }
    }
}

@Composable
internal fun ArtistCatalogStatus(state: ArtistDetailUiState, retry: () -> Unit) {
    when {
        state.isCatalogLoading || state.isLoading -> {
            val loading = stringResource(R.string.artist_catalog_loading)
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 16.dp).semantics { contentDescription = loading })
        }
        state.catalogIncomplete || state.error != null -> {
            Column(
                Modifier.fillMaxWidth().padding(vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(state.error ?: stringResource(R.string.artist_catalog_partial), textAlign = TextAlign.Center)
                TextButton(onClick = retry) { Text(stringResource(R.string.library_retry)) }
            }
        }
        state.songs.isEmpty() && state.albumSections.isEmpty() && state.singlesAndEPs.isEmpty() &&
            state.videos.isEmpty() && state.playlists.isEmpty() -> {
            Text(stringResource(R.string.artist_no_items), Modifier.padding(vertical = 16.dp))
        }
    }
}
