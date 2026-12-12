package com.unshoo.pixelmusic.data.telegram

import kotlinx.coroutines.runBlocking
import org.drinkless.tdlib.TdApi
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class TelegramChatDiscoveryTest {
    private val channelId = -1001234567890L
    private val groupId = -456L
    private val requests = mutableListOf<TdApi.Function<*>>()
    private var membership: TdApi.ChatMemberStatus = TdApi.ChatMemberStatusMember()
    private var forum = false
    private var inviteId = channelId
    private var publicHandle: String? = null

    private fun chat(id: Long) = TdApi.Chat().apply {
        this.id = id
        title = "My music"
        type = when (id) {
            channelId -> TdApi.ChatTypeSupergroup(1234567890L, !forum)
            groupId -> TdApi.ChatTypeBasicGroup(456)
            else -> TdApi.ChatTypePrivate()
        }
    }

    private val discovery = TelegramChatDiscovery { request ->
        requests += request
        when (request) {
            is TdApi.SearchChats -> TdApi.Chats().apply { chatIds = longArrayOf(15, channelId) }
            is TdApi.SearchChatsOnServer -> TdApi.Chats().apply { chatIds = longArrayOf(channelId, groupId) }
            is TdApi.GetChat -> chat(request.chatId)
            is TdApi.GetSupergroup -> TdApi.Supergroup().apply {
                isForum = forum
                status = membership
                usernames = publicHandle?.let { TdApi.Usernames().apply { activeUsernames = arrayOf(it) } }
            }
            is TdApi.GetBasicGroup -> TdApi.BasicGroup().apply { status = membership }
            is TdApi.CheckChatInviteLink -> TdApi.ChatInviteLinkInfo().apply { chatId = inviteId }
            is TdApi.GetMessageLinkInfo -> TdApi.MessageLinkInfo().apply { chatId = channelId }
            is TdApi.SearchPublicChat -> chat(channelId)
            else -> error("Unexpected TDLib operation")
        }
    }

    @Test
    fun titleSearchMergesByIdAndExcludesDirectMessages() = runBlocking {
        val results = discovery.search("My music")
        assertEquals(listOf(channelId, groupId), results.map { it.id })
        assertTrue(results.first().isChannel)
        assertFalse(results.last().isChannel)
        assertTrue(results.all { it.username == null })
        assertEquals(channelId, discovery.resolve(channelId, false)?.id)
    }

    @Test
    fun privateLinksResolveOnlyThroughTelegramWithoutSavingTokens() = runBlocking {
        for (link in listOf("https://t.me/+aBcd", "t.me/joinchat/aBcd", "t.me/c/1234567890/42?single")) {
            val result = discovery.search(link).single()
            assertNull(result.username)
            assertEquals(channelId, result.id)
        }
        assertEquals(2, requests.count { it is TdApi.CheckChatInviteLink })
        assertEquals(1, requests.count { it is TdApi.GetMessageLinkInfo })
        assertFalse(requests.any { it is TdApi.SearchPublicChat })
    }

    @Test
    fun inaccessibleAndPreviewOnlyChatsCannotSync() = runBlocking {
        inviteId = 0
        assertTrue(discovery.search("t.me/+invalid").isEmpty())
        assertFalse(requests.any { it is TdApi.GetChat })
        inviteId = channelId
        membership = TdApi.ChatMemberStatusLeft()
        assertTrue(discovery.search("https://t.me/+preview").isEmpty())
        assertNull(discovery.resolve(channelId, false))
        assertTrue(discovery.search("https://example.org/t.me/+aBcd").isEmpty())
    }

    @Test
    fun privateForumOwnershipAndRestrictedMembershipAreCheckedOnRefresh() = runBlocking {
        forum = true
        membership = TdApi.ChatMemberStatusCreator().apply { isMember = true }
        val chat = discovery.search("https://t.me/c/1234567890/5/42").single()
        assertTrue(chat.isForum)
        assertFalse(chat.isChannel)
        membership = TdApi.ChatMemberStatusRestricted().apply { isMember = true }
        assertEquals(chat, discovery.resolve(channelId, false))
        membership = TdApi.ChatMemberStatusRestricted().apply { isMember = false }
        assertNull(discovery.resolve(channelId, false))
    }

    @Test
    fun publicHandlesStillWorkWithoutMembership() = runBlocking {
        membership = TdApi.ChatMemberStatusLeft()
        publicHandle = "music_channel"
        for (query in listOf("@music_channel", "https://t.me/music_channel/123")) {
            assertEquals(publicHandle, discovery.search(query).single().username)
        }
        assertTrue(requests.filterIsInstance<TdApi.SearchPublicChat>().all { it.username == publicHandle })
    }
}
