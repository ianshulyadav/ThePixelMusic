package com.unshoo.pixelmusic.data.telegram

import org.drinkless.tdlib.TdApi

data class TelegramMusicChat(
    val id: Long,
    val title: String,
    val username: String?,
    val isChannel: Boolean,
    val isForum: Boolean,
    val photoFileId: Int?
)

/** Resolve only channels and groups. Invite links are checked, never joined or persisted. */
internal class TelegramChatDiscovery(
    private val send: suspend (TdApi.Function<*>) -> TdApi.Object
) {
    private val link = Regex("""(?i)^(?:https?://)?(?:www\.)?(?:t\.me|telegram\.me)/([^?#]+)(?:[?#].*)?$""")
    private val username = Regex("[A-Za-z][A-Za-z0-9_]{0,31}")

    suspend fun search(input: String): List<TelegramMusicChat> {
        val query = input.trim()
        if (query.isEmpty()) return emptyList()
        val path = link.matchEntire(query)?.groupValues?.get(1)?.trimEnd('/')
        if (path != null) {
            val url = "https://t.me/$path"
            val id = when {
                path.startsWith("+") || path.startsWith("joinchat/") ->
                    (send(TdApi.CheckChatInviteLink(url)) as TdApi.ChatInviteLinkInfo).chatId
                path.startsWith("c/") ->
                    (send(TdApi.GetMessageLinkInfo(url)) as TdApi.MessageLinkInfo).chatId
                else -> return publicChat(path.removePrefix("s/").substringBefore('/').removePrefix("@"))
            }
            return if (id == 0L) emptyList() else listOfNotNull(resolve(id, requireMembership = true))
        }
        if (query.startsWith("@")) return publicChat(query.drop(1))
        if (query.contains("://") || query.startsWith("+") || query.startsWith("joinchat/")) return emptyList()

        // Search both the local chat database and Telegram's account-specific server index.
        val local = (send(TdApi.SearchChats(query, 50)) as TdApi.Chats).chatIds
        val remote = try {
            (send(TdApi.SearchChatsOnServer(query, 50)) as TdApi.Chats).chatIds
        } catch (e: TdlibRequestException) {
            if (local.isEmpty()) throw e
            longArrayOf()
        }
        val matches = (local + remote).distinct().mapNotNull { id ->
            try {
                resolve(id, requireMembership = true)
            } catch (_: TdlibRequestException) {
                null // A stale chat must not hide other results.
            }
        }
        return matches.ifEmpty { publicChat(query) }
    }

    private suspend fun publicChat(name: String): List<TelegramMusicChat> {
        if (!username.matches(name)) return emptyList()
        val chat = send(TdApi.SearchPublicChat(name)) as TdApi.Chat
        return listOfNotNull(describe(chat, requireMembership = false))
    }

    suspend fun resolve(id: Long, requireMembership: Boolean): TelegramMusicChat? =
        describe(send(TdApi.GetChat(id)) as TdApi.Chat, requireMembership)

    private suspend fun describe(chat: TdApi.Chat, requireMembership: Boolean): TelegramMusicChat? {
        val photo = chat.photo?.small?.id
        return when (val type = chat.type) {
            is TdApi.ChatTypeSupergroup -> {
                val group = send(TdApi.GetSupergroup(type.supergroupId)) as TdApi.Supergroup
                val handle = group.usernames?.activeUsernames?.firstOrNull { it.isNotBlank() }
                if ((requireMembership || handle == null) && !group.status.isJoined()) return null
                TelegramMusicChat(chat.id, chat.title, handle, type.isChannel, group.isForum, photo)
            }
            is TdApi.ChatTypeBasicGroup -> {
                val group = send(TdApi.GetBasicGroup(type.basicGroupId)) as TdApi.BasicGroup
                if (!group.status.isJoined()) return null
                TelegramMusicChat(chat.id, chat.title, null, false, false, photo)
            }
            else -> null
        }
    }

    private fun TdApi.ChatMemberStatus?.isJoined(): Boolean = when (this) {
        is TdApi.ChatMemberStatusCreator -> isMember
        is TdApi.ChatMemberStatusAdministrator, is TdApi.ChatMemberStatusMember -> true
        is TdApi.ChatMemberStatusRestricted -> isMember
        else -> false
    }
}
