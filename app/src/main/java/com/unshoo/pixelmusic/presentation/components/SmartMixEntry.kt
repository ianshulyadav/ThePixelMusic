package com.unshoo.pixelmusic.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded

/** Home card that opens the Smart Mix composer. */
@Composable
fun SmartMixEntry(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        color = colors.surfaceContainer,
    ) {
        Row(
            Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            NeuralMixEmblem()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(R.string.mix_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    stringResource(R.string.smart_mix_home_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(22.dp), tint = colors.onSurface)
        }
    }
}

/** Floating expressive Smart Mix action shown above the Search button across top-level tabs except Search. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SmartMixFloatingButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shape = remember { MixPolygonShape(MaterialShapes.Clover4Leaf) }
    val label = stringResource(R.string.mix_title)
    Surface(
        onClick = onClick,
        modifier = modifier
            .size(56.dp)
            .semantics {
                contentDescription = label
                role = Role.Button
            },
        shape = shape,
        color = colors.secondaryContainer,
        contentColor = colors.onSecondaryContainer,
        tonalElevation = 0.dp,
        shadowElevation = com.unshoo.pixelmusic.ui.theme.rememberMinimalShadow(
            com.unshoo.pixelmusic.ui.theme.MinimalShadows.Card
        ),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(R.drawable.ic_smart_mix),
                contentDescription = null,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}
