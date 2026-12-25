// Adapted from Mochy Music 10.2.2 (87696b2), GPL-3.0. See THIRD_PARTY_NOTICES.md.
package com.unshoo.pixelmusic.presentation.components

import android.view.ViewGroup
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleStartEffect
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.addons.WebCheckRunner

private val CardShape = RoundedCornerShape(30.dp)

/** shows a running site check over everything once it wants a tap; until then its page sits out of sight above the screen, still attached so the check keeps running */
@Composable
internal fun WebCheckCardHost() {
    LifecycleStartEffect(Unit) {
        WebCheckRunner.screenShowing(true)
        onStopOrDispose { WebCheckRunner.screenShowing(false) }
    }
    val running by WebCheckRunner.running.collectAsStateWithLifecycle()
    val check = running ?: return
    val title = stringResource(R.string.web_check_title)
    val top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
    val shown = animateFloatAsState(
        targetValue = if (check.needsTap) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 420f),
        label = "webCheckShown",
    )
    Box(Modifier.fillMaxSize()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = top + 8.dp, start = 4.dp, end = 4.dp)
                .graphicsLayer {
                    val s = shown.value
                    alpha = s
                    // fully hidden it's parked well above the screen, so it can't catch a touch meant for the app
                    translationY = if (s < 0.01f) -(size.height + 400.dp.toPx()) else (1f - s) * -24.dp.toPx()
                }
                .semantics { if (check.needsTap) paneTitle = title else hideFromAccessibility() }
                .clip(CardShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(start = 6.dp, end = 6.dp, top = 14.dp, bottom = 12.dp),
        ) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.web_check_body),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            key(check) {
                AndroidView(
                    factory = {
                        // a recreated screen takes the same view over, so the old one lets go of it first
                        (check.view.parent as? ViewGroup)?.removeView(check.view)
                        check.view
                    },
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .size(WebCheckRunner.CardWidthDp.dp, WebCheckRunner.CardHeightDp.dp),
                )
            }
        }
    }
}
