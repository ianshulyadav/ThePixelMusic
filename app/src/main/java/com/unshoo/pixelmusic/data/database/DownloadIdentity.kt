package com.unshoo.pixelmusic.data.database

import java.net.URI
import java.net.URLDecoder

/** Match a public download to MediaStore without changing the URI used for playback. */
internal fun downloadIdentity(location: String?, primaryRoot: String): String? {
    if (location.isNullOrBlank()) return null
    if (location.startsWith('/')) return location
    val uri = runCatching { URI(location) }.getOrNull() ?: return null
    if (uri.scheme == "file" && uri.authority == null) return uri.path
    if (uri.scheme != "content") return null
    if (uri.authority != "com.android.externalstorage.documents") return location
    val raw = uri.rawPath.substringAfterLast("/document/", "")
    if (raw.isEmpty()) return location
    // Document IDs encode '/' and ':'. A literal '+' is a filename character.
    val id = URLDecoder.decode(raw.replace("+", "%2B"), "UTF-8")
    val volume = id.substringBefore(':')
    val relative = id.substringAfter(':', "")
    if (relative.split('/').any { it.isEmpty() || it == "." || it == ".." }) return location
    val root = when {
        volume == "primary" -> primaryRoot
        volume.matches(Regex("[0-9a-fA-F]{4}-[0-9a-fA-F]{4}")) -> "/storage/$volume"
        else -> return location
    }
    return "${root.trimEnd('/')}/$relative"
}
