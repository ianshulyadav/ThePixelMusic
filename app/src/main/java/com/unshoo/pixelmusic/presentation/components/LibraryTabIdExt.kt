package com.unshoo.pixelmusic.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import com.unshoo.pixelmusic.data.model.LibraryTabId
import java.util.Locale

@Composable
fun LibraryTabId.getDisplayTitle(): String {
    val raw = stringResource(titleRes)
    return remember(raw) {
        raw.lowercase().replaceFirstChar { char ->
            if (char.isLowerCase()) char.titlecase(Locale.getDefault()) else char.toString()
        }
    }
}
