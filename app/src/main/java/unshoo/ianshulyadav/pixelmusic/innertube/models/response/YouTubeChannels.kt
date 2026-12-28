package unshoo.ianshulyadav.pixelmusic.innertube.models.response

import kotlinx.serialization.json.*
import unshoo.ianshulyadav.pixelmusic.innertube.PlaybackAuthState
import unshoo.ianshulyadav.pixelmusic.innertube.models.AccountInfo

internal data class YouTubeChannel(
    val name: String,
    val handle: String?,
    val avatar: String?,
    val pageId: String?,
    val ownerId: String?,
    val selected: Boolean,
) {
    fun sessionFor(login: PlaybackAuthState) = PlaybackAuthState(
        cookie = login.cookie,
        pageId = pageId,
        dataSyncId = pageId ?: ownerId ?: login.dataSyncId.takeIf { login.pageId == null },
    ).normalized()

    fun matches(profile: AccountInfo): Boolean =
        if (handle != null && profile.channelHandle != null) handle.equals(profile.channelHandle, true)
        else name == profile.name
}

private fun JsonObject.obj(key: String) = this[key] as? JsonObject
private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.ifEmpty { null }
private fun JsonObject.label(key: String): String? {
    val value = obj(key) ?: return null
    return value.text("simpleText") ?: (value["runs"] as? JsonArray)?.joinToString("") {
        ((it as? JsonObject)?.get("text") as? JsonPrimitive)?.contentOrNull.orEmpty()
    }?.trim()?.ifEmpty { null }
}

private fun JsonObject.channel(): YouTubeChannel? {
    if (text("isDisabled") == "true" || text("hasChannel") == "false") return null
    val handle = label("channelHandle") ?: label("accountByline")?.takeIf { it.startsWith("@") }
    val name = label("accountName") ?: handle ?: return null
    val endpoint = obj("serviceEndpoint")?.obj("selectActiveIdentityEndpoint")
    val tokens = (endpoint?.get("supportedTokens") as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()
    fun token(type: String, key: String) = tokens.firstNotNullOfOrNull { it.obj(type)?.text(key) }
    val sync = token("datasyncIdToken", "datasyncId") ?: token("dataSyncIdToken", "dataSyncId")
        ?: token("datasyncIdToken", "dataSyncId")
    // A personal channel has "owner||". A Brand Account has "page||owner".
    val left = sync?.substringBefore("||")?.trim()?.ifBlank { null }
    val right = sync?.substringAfter("||", "")?.trim()?.ifBlank { null }
    val owner = right ?: left
    val page = token("pageIdToken", "pageId") ?: endpoint?.text("pageId") ?: text("pageId")
        ?: left?.takeIf { right != null }
        ?: token("accountStateToken", "obfuscatedGaiaId")?.takeIf {
            it != owner && sync == null && text("isSelected") != "true"
        }
    if (page != null && !page.matches(Regex("[0-9]{1,32}"))) return null
    val avatar = (obj("accountPhoto")?.get("thumbnails") as? JsonArray)
        ?.mapNotNull { (it as? JsonObject)?.text("url") }?.lastOrNull()
        ?.let { if (it.startsWith("//")) "https:$it" else it }?.takeIf { it.startsWith("https://") }
    return YouTubeChannel(name, handle, avatar, page, owner, text("isSelected") == "true")
}

internal fun parseYouTubeChannels(root: JsonElement): List<YouTubeChannel> {
    val sections = mutableListOf<MutableList<YouTubeChannel>>()
    val ungrouped = mutableListOf<YouTubeChannel>()
    fun visit(node: JsonElement, group: MutableList<YouTubeChannel>) {
        when (node) {
            is JsonArray -> node.forEach { visit(it, group) }
            is JsonObject -> node.forEach { (key, value) ->
                when (key) {
                    "accountItemSectionRenderer", "accountItemSection" ->
                        visit(value, mutableListOf<YouTubeChannel>().also { sections.add(it) })
                    "accountItem", "accountItemRenderer" -> (value as? JsonObject)?.channel()?.let(group::add)
                    else -> visit(value, group)
                }
            }
            else -> Unit
        }
    }
    visit(root, ungrouped)
    // The signed-in web slot can only act for channels belonging to its own Google account.
    val groups = (sections + listOf(ungrouped)).filter { it.isNotEmpty() }
    val group = groups.firstOrNull { rows -> rows.any { it.selected } } ?: groups.firstOrNull().orEmpty()
    val owner = group.firstOrNull { it.selected }?.ownerId ?: group.firstOrNull { it.pageId == null }?.ownerId
    // Some responses put the owner's brands in a separate section.
    val related = if (owner == null) emptyList() else groups.filterNot { it === group }
        .flatten().filter { it.ownerId == owner }
    return (group + related).filter { owner == null || it.ownerId == null || it.ownerId == owner }
        .distinctBy { it.pageId }
}
