package com.unshoo.pixelmusic.presentation.screens

import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.preferences.UserPreferencesRepository
import com.unshoo.pixelmusic.presentation.components.CollapsibleCommonTopBar
import com.unshoo.pixelmusic.presentation.viewmodel.ArtistSettingsViewModel
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
fun DelimiterConfigScreen(
    navController: NavController,
    viewModel: ArtistSettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val spaceLabel = stringResource(R.string.delimiter_label_space)
    StringListConfigScreen(
        navController = navController,
        toolbarTitle = stringResource(R.string.path_delimiters_toolbar_title),
        sectionTitle = stringResource(R.string.delimiter_section_title),
        sectionSubtitle = stringResource(R.string.delimiter_section_subtitle),
        emptyText = null,
        addTitle = stringResource(R.string.delimiter_add_title),
        addHint = stringResource(R.string.delimiter_hint),
        addContentDescription = stringResource(R.string.cd_add_path_delimiter),
        helpTitle = stringResource(R.string.delimiter_defaults_title),
        helpBody = UserPreferencesRepository.DEFAULT_ARTIST_DELIMITERS.joinToString("  •  ") { "\"$it\"" },
        helpBodyIsMedium = true,
        resetTitle = stringResource(R.string.delimiter_reset_title),
        resetMessage = stringResource(R.string.delimiter_reset_message),
        toastAdded = stringResource(R.string.delimiter_toast_added),
        toastInvalid = stringResource(R.string.delimiter_toast_invalid),
        toastReset = stringResource(R.string.delimiter_toast_reset),
        items = uiState.artistDelimiters,
        canRemoveItem = uiState.artistDelimiters.size > 1,
        formatChipLabel = { delimiter -> if (delimiter == " ") spaceLabel else "\"$delimiter\"" },
        onAdd = viewModel::addDelimiter,
        onRemove = { delimiter ->
            if (uiState.artistDelimiters.size > 1) {
                viewModel.removeDelimiter(delimiter)
            } else {
                Toast.makeText(
                    context,
                    context.getString(R.string.delimiter_toast_at_least_one),
                    Toast.LENGTH_SHORT
                ).show()
            }
        },
        onReset = viewModel::resetDelimitersToDefault
    )
}

@Composable
fun WordDelimiterConfigScreen(
    navController: NavController,
    viewModel: ArtistSettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    StringListConfigScreen(
        navController = navController,
        toolbarTitle = stringResource(R.string.word_delimiters_screen_title),
        sectionTitle = stringResource(R.string.word_delimiter_section_title),
        sectionSubtitle = stringResource(R.string.word_delimiter_section_subtitle),
        emptyText = stringResource(R.string.word_delimiter_empty),
        addTitle = stringResource(R.string.word_delimiter_add_title),
        addHint = stringResource(R.string.word_delimiter_hint),
        addContentDescription = stringResource(R.string.cd_add_word_delimiter),
        helpTitle = stringResource(R.string.word_delimiter_help_title),
        helpBody = stringResource(R.string.word_delimiter_help_body),
        helpBodyIsMedium = false,
        resetTitle = stringResource(R.string.word_delimiter_reset_title),
        resetMessage = stringResource(R.string.word_delimiter_reset_message),
        toastAdded = stringResource(R.string.word_delimiter_toast_added),
        toastInvalid = stringResource(R.string.word_delimiter_toast_invalid),
        toastReset = stringResource(R.string.word_delimiter_toast_reset),
        items = uiState.wordDelimiters,
        canRemoveItem = true,
        formatChipLabel = { it },
        onAdd = viewModel::addWordDelimiter,
        onRemove = viewModel::removeWordDelimiter,
        onReset = viewModel::resetWordDelimitersToDefault
    )
}

@Composable
fun FilterKeywordsConfigScreen(
    navController: NavController,
    viewModel: ArtistSettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    StringListConfigScreen(
        navController = navController,
        toolbarTitle = "Filtered Words",
        sectionTitle = "Current Filtered Words",
        sectionSubtitle = "Songs with these keywords in their title, artist, or album will be hidden from Explore recommendations and queues. Tap a chip to remove it.",
        emptyText = "No filter words configured.",
        addTitle = "Add Filter Word",
        addHint = "e.g., cover, lofi, acoustic, remix",
        addContentDescription = "Add Filter Word",
        helpTitle = "How Filter Words Work",
        helpBody = "Filter words are matched case-insensitively using smart word boundaries. \"cover\" and \"lofi\" will match standalone words, covers in brackets or parentheses (e.g. \"(Cover)\", \"[Piano Cover]\"), and artist credits, while preserving legitimate song titles like \"Cover Me\" or \"Under Cover of Darkness\".\n\nAny custom word you add here will immediately be filtered out from Explore recommendations, mix builders, and auto-generated queues.",
        helpBodyIsMedium = false,
        resetTitle = "Reset Filter Words",
        resetMessage = "This will restore the default filter keywords (cover, covers, lofi, lo-fi, chillhop, slowed, reverb). Any custom words you added will be removed.",
        toastAdded = "Filter word added",
        toastInvalid = "Already exists or invalid",
        toastReset = "Filter words reset to defaults",
        items = uiState.filterKeywords,
        canRemoveItem = true,
        formatChipLabel = { it },
        onAdd = viewModel::addFilterKeyword,
        onRemove = viewModel::removeFilterKeyword,
        onReset = viewModel::resetFilterKeywordsToDefault
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun StringListConfigScreen(
    navController: NavController,
    toolbarTitle: String,
    sectionTitle: String,
    sectionSubtitle: String,
    emptyText: String?,
    addTitle: String,
    addHint: String,
    addContentDescription: String,
    helpTitle: String,
    helpBody: String,
    helpBodyIsMedium: Boolean,
    resetTitle: String,
    resetMessage: String,
    toastAdded: String,
    toastInvalid: String,
    toastReset: String,
    items: List<String>,
    canRemoveItem: Boolean,
    formatChipLabel: (String) -> String,
    onAdd: (String) -> Boolean,
    onRemove: (String) -> Unit,
    onReset: () -> Unit
) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var input by remember { mutableStateOf("") }
    var showResetDialog by remember { mutableStateOf(false) }

    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val lazyListState = rememberLazyListState()

    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val minTopBarHeight = 64.dp + statusBarHeight
    val maxTopBarHeight = 180.dp
    val minTopBarHeightPx = with(density) { minTopBarHeight.toPx() }
    val maxTopBarHeightPx = with(density) { maxTopBarHeight.toPx() }

    val topBarHeight = remember { Animatable(maxTopBarHeightPx) }
    val collapseFraction by remember(minTopBarHeightPx, maxTopBarHeightPx) {
        derivedStateOf {
            1f - ((topBarHeight.value - minTopBarHeightPx) / (maxTopBarHeightPx - minTopBarHeightPx)).coerceIn(0f, 1f)
        }
    }

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                val isScrollingDown = delta < 0
                if (!isScrollingDown && (lazyListState.firstVisibleItemIndex > 0 || lazyListState.firstVisibleItemScrollOffset > 0)) {
                    return Offset.Zero
                }
                val previousHeight = topBarHeight.value
                val newHeight = (previousHeight + delta).coerceIn(minTopBarHeightPx, maxTopBarHeightPx)
                val consumed = newHeight - previousHeight
                if (consumed.roundToInt() != 0) {
                    coroutineScope.launch { topBarHeight.snapTo(newHeight) }
                }
                val canConsumeScroll = !(isScrollingDown && newHeight == minTopBarHeightPx)
                return if (canConsumeScroll) Offset(0f, consumed) else Offset.Zero
            }
        }
    }

    LaunchedEffect(lazyListState.isScrollInProgress) {
        if (!lazyListState.isScrollInProgress) {
            val shouldExpand = topBarHeight.value > (minTopBarHeightPx + maxTopBarHeightPx) / 2
            val canExpand = lazyListState.firstVisibleItemIndex == 0 && lazyListState.firstVisibleItemScrollOffset == 0
            val targetValue = if (shouldExpand && canExpand) maxTopBarHeightPx else minTopBarHeightPx
            if (topBarHeight.value != targetValue) {
                coroutineScope.launch {
                    topBarHeight.animateTo(targetValue, spring(stiffness = Spring.StiffnessMedium))
                }
            }
        }
    }

    fun submitInput() {
        if (input.isBlank()) return
        if (onAdd(input)) {
            input = ""
            keyboardController?.hide()
            Toast.makeText(context, toastAdded, Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, toastInvalid, Toast.LENGTH_SHORT).show()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .nestedScroll(nestedScrollConnection)
    ) {
        val currentTopBarHeightDp = with(density) { topBarHeight.value.toDp() }

        LazyColumn(
            state = lazyListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = currentTopBarHeightDp + 8.dp, start = 16.dp, end = 16.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "current_items", contentType = "config_card") {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = sectionTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = sectionSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        if (items.isEmpty() && emptyText != null) {
                            Text(
                                text = emptyText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(0.dp)
                            ) {
                                items.forEach { value ->
                                    InputChip(
                                        selected = true,
                                        onClick = { onRemove(value) },
                                        label = {
                                            Text(
                                                text = formatChipLabel(value),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium
                                            )
                                        },
                                        trailingIcon = if (canRemoveItem) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = stringResource(R.string.cd_remove),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        } else null,
                                        colors = InputChipDefaults.inputChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            selectedTrailingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        ),
                                        border = null
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "add_item", contentType = "config_card") {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = addTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            TextField(
                                value = input,
                                onValueChange = { input = it },
                                placeholder = {
                                    Text(
                                        text = addHint,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                    )
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { submitInput() }),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outline
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            FilledIconButton(
                                onClick = { submitInput() },
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = addContentDescription
                                )
                            }
                        }
                    }
                }
            }

            item(key = "help_card", contentType = "config_card") {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.3f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = helpTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = helpBody,
                            style = if (helpBodyIsMedium) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        CollapsibleCommonTopBar(
            title = toolbarTitle,
            collapseFraction = collapseFraction,
            headerHeight = currentTopBarHeightDp,
            onBackClick = { navController.popBackStack() },
            actions = {
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .padding(end = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    FilledIconButton(
                        onClick = { showResetDialog = true },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        modifier = Modifier
                            .width(52.dp)
                            .height(36.dp),
                        shape = CircleShape
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = stringResource(R.string.cd_reset_defaults),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        )

        if (showResetDialog) {
            AlertDialog(
                onDismissRequest = { showResetDialog = false },
                title = {
                    Text(
                        text = resetTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        text = resetMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onReset()
                            Toast.makeText(context, toastReset, Toast.LENGTH_SHORT).show()
                            showResetDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        )
                    ) {
                        Text(stringResource(R.string.action_reset))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showResetDialog = false }) {
                        Text(stringResource(R.string.cancel), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(24.dp)
            )
        }
    }
}
