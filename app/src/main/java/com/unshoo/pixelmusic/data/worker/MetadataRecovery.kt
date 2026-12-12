package com.unshoo.pixelmusic.data.worker

/** Restore a damaged tag only when every surviving character agrees with the source. */
internal fun String.matchesDamagedMetadata(source: String): Boolean =
    '\uFFFD' in this && length == source.length && '\uFFFD' !in source &&
        indices.all { this[it] == source[it] || (this[it] == '\uFFFD' && source[it].code > 127) }

internal fun preferredLocalTag(saved: String, source: String): String =
    if (saved.isBlank() || saved.matchesDamagedMetadata(source)) source else saved
