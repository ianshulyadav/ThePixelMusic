@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.unshoo.pixelmusic.presentation.screens.wrapped

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.presentation.navigation.Screen
import com.unshoo.pixelmusic.presentation.navigation.navigateSafely
import com.unshoo.pixelmusic.presentation.viewmodel.WrappedUiState
import com.unshoo.pixelmusic.presentation.viewmodel.WrappedViewModel
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import java.time.LocalDate

/** The small "PixelWrapped" row on Listening Stats that opens the PixelWrapped page. */
@Composable
fun WrappedEntryCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(c.primaryContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(MaterialShapes.Cookie9Sided.toShape())
                .background(c.onPrimaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = c.primaryContainer, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.wrapped_hub_title),
                color = c.onPrimaryContainer,
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
            )
            Text(
                stringResource(R.string.wrapped_entry_subtitle),
                color = c.onPrimaryContainer.copy(alpha = 0.85f),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = stringResource(R.string.wrapped_entry_cd),
            tint = c.onPrimaryContainer,
        )
    }
}

/** The PixelWrapped page: the recap banner and the privacy note. */
@Composable
fun WrappedHubScreen(
    navController: NavController,
    viewModel: WrappedViewModel = hiltViewModel(),
) {
    val c = MaterialTheme.colorScheme
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val ready = state as? WrappedUiState.Ready
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.surface)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        FilledTonalIconButton(
            onClick = { navController.popBackStack() },
            modifier = Modifier.padding(start = 12.dp, top = 8.dp),
        ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.wrapped_close))
        }
        Text(
            stringResource(R.string.wrapped_hub_title),
            color = c.onSurface,
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.Bold,
            fontSize = 34.sp,
            modifier = Modifier.padding(start = 20.dp, top = 24.dp, bottom = 20.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                .background(c.surfaceContainerLow)
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
        ) {
            WrappedBanner(
                onPlay = { navController.navigateSafely(Screen.Wrapped.route) },
                minutes = ready?.data?.totalMinutes,
                activeDays = ready?.data?.activeDays,
            )
            Row(
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Shield, null, tint = c.onSurfaceVariant, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Text(
                    stringResource(R.string.wrapped_banner_privacy),
                    color = c.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

/**
 * The "Your recap" banner: an "In progress" chip, the year, this year's minutes and active
 * days, and a Play recap button, with soft Material shapes on the right.
 */
@Composable
fun WrappedBanner(
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
    minutes: Long? = null,
    activeDays: Int? = null,
) {
    val c = MaterialTheme.colorScheme
    val year = remember { LocalDate.now().year }
    val container = c.primaryContainer
    val ink = c.onPrimaryContainer
    // The background shapes turn slowly and breathe, so the banner feels alive.
    val motion = rememberInfiniteTransition(label = "bannerShapes")
    val spin by motion.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(24_000, easing = LinearEasing), RepeatMode.Restart),
        label = "bannerSpin",
    )
    val breathe by motion.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(3_200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bannerBreathe",
    )
    val bob by motion.animateFloat(
        initialValue = -8f,
        targetValue = 8f,
        animationSpec = infiniteRepeatable(tween(4_200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bannerBob",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(container)
            .clickable(onClick = onPlay),
    ) {
        Box(
            Modifier
                .size(230.dp)
                .align(Alignment.TopEnd)
                .offset(x = 70.dp, y = (-10).dp)
                .graphicsLayer {
                    rotationZ = spin
                    scaleX = breathe
                    scaleY = breathe
                }
                .clip(MaterialShapes.Clover4Leaf.toShape())
                .background(ink.copy(alpha = 0.08f)),
        )
        Box(
            Modifier
                .size(44.dp)
                .align(Alignment.TopEnd)
                .offset(x = (-40).dp, y = 36.dp)
                .graphicsLayer {
                    translationY = bob * density
                    rotationZ = -spin * 1.5f
                }
                .clip(MaterialShapes.Sunny.toShape())
                .background(ink.copy(alpha = 0.14f)),
        )
        Box(
            Modifier
                .size(26.dp)
                .align(Alignment.CenterEnd)
                .offset(x = (-110).dp, y = 10.dp)
                .graphicsLayer {
                    translationY = -bob * density
                    rotationZ = spin * 2f
                }
                .clip(MaterialShapes.Gem.toShape())
                .background(ink.copy(alpha = 0.12f)),
        )
        Box(
            Modifier
                .size(150.dp)
                .align(Alignment.BottomEnd)
                .offset(x = 10.dp, y = 50.dp)
                .graphicsLayer {
                    rotationZ = -spin
                    translationY = bob * density
                }
                .clip(MaterialShapes.SoftBurst.toShape())
                .background(ink.copy(alpha = 0.08f)),
        )
        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 24.dp)) {
            Text(
                stringResource(R.string.wrapped_banner_in_progress),
                color = container,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(ink)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
            Spacer(Modifier.height(16.dp))
            Text(
                stringResource(R.string.wrapped_banner_title),
                color = ink.copy(alpha = 0.8f),
                fontFamily = GoogleSansRounded,
                fontSize = 24.sp,
            )
            Text(
                year.toString(),
                color = ink,
                fontFamily = WideDisplayFamily,
                fontWeight = FontWeight.Black,
                fontSize = 64.sp,
                lineHeight = 68.sp,
                letterSpacing = (-0.01).em,
            )
            if (minutes != null && activeDays != null) {
                Text(
                    stringResource(R.string.wrapped_banner_stats, formatNumber(minutes), activeDays),
                    color = ink.copy(alpha = 0.8f),
                    fontFamily = GoogleSansRounded,
                    fontSize = 18.sp,
                )
            } else {
                Spacer(Modifier.height(24.dp))
            }
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = onPlay,
                shapes = ButtonDefaults.shapes(),
                colors = ButtonDefaults.buttonColors(containerColor = ink, contentColor = container),
                contentPadding = PaddingValues(horizontal = 24.dp),
                modifier = Modifier.height(56.dp),
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(R.string.wrapped_banner_play),
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                )
            }
        }
    }
}


/** Google Sans Flex at its widest, heaviest and roundest: the big year on the banner. */
@OptIn(ExperimentalTextApi::class)
private val WideDisplayFamily = FontFamily(
    Font(
        resId = R.font.gflex_variable,
        weight = FontWeight.Black,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(900),
            FontVariation.width(140f),
            FontVariation.Setting("ROND", 100f),
        ),
    ),
)
