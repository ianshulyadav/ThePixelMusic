package unshoo.ianshulyadav.pixelmusic.innertube

import kotlinx.serialization.json.*
import unshoo.ianshulyadav.pixelmusic.innertube.models.body.Action
import unshoo.ianshulyadav.pixelmusic.innertube.models.body.CustomThumbnail

internal fun thumbnailAction(blob: String?): Action =
    if (blob == null) Action("ACTION_REMOVE_CUSTOM_THUMBNAIL")
    else Action("ACTION_SET_CUSTOM_THUMBNAIL", addedCustomThumbnail = CustomThumbnail(blob))

// A header-only edit may omit status. Never mistake an error or an unrelated avatar for artwork.
internal fun editedPlaylistArtwork(body: String): String? {
    val result = Json.parseToJsonElement(body).jsonObject
    val status = result["status"]?.jsonPrimitive?.contentOrNull
    val header = result["newHeader"] ?: result["header"]
    check("error" !in result && (status == "STATUS_SUCCEEDED" || ("status" !in result && header is JsonObject))) {
        "YouTube rejected the playlist cover edit"
    }
    fun artwork(node: JsonObject): String? {
        val images = node["thumbnails"] as? JsonArray
        images?.filterIsInstance<JsonObject>()
            ?.filter { !it["url"]?.jsonPrimitive?.contentOrNull.isNullOrBlank() }
            ?.maxByOrNull { it["width"]?.jsonPrimitive?.intOrNull ?: 0 }
            ?.get("url")?.jsonPrimitive?.contentOrNull?.let { return if (it.startsWith("//")) "https:$it" else it }
        return listOf("musicEditablePlaylistDetailHeaderRenderer", "header", "musicResponsiveHeaderRenderer",
            "musicDetailHeaderRenderer", "musicPlaylistEditHeaderRenderer", "thumbnail", "musicThumbnailRenderer",
            "croppedSquareThumbnailRenderer", "musicAnimatedThumbnailRenderer", "backupRenderer")
            .firstNotNullOfOrNull { key -> (node[key] as? JsonObject)?.let(::artwork) }
    }
    return artwork(header as? JsonObject ?: result)
}
