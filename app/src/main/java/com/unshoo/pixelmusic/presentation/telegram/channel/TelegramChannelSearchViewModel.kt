package com.unshoo.pixelmusic.presentation.telegram.channel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unshoo.pixelmusic.data.telegram.TelegramMusicChat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import com.unshoo.pixelmusic.data.repository.MusicRepository
import com.unshoo.pixelmusic.data.telegram.TelegramRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

import com.unshoo.pixelmusic.presentation.viewmodel.ConnectivityStateHolder
import com.unshoo.pixelmusic.data.database.TelegramChannelEntity

@HiltViewModel
class TelegramChannelSearchViewModel @Inject constructor(
    private val telegramRepository: TelegramRepository,
    private val musicRepository: MusicRepository,
    connectivityStateHolder: ConnectivityStateHolder
) : ViewModel() {

    val isOnline = connectivityStateHolder.isOnline

    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

    private val _matches = MutableStateFlow<List<TelegramMusicChat>>(emptyList())
    val matches = _matches.asStateFlow()
    private var searchJob: Job? = null

    private val _isLoading = MutableStateFlow(false)
    val isLoading = _isLoading.asStateFlow()

    // Status message for errors or "Not Found"
    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage = _statusMessage.asStateFlow()

    fun onQueryChanged(query: String) {
        _searchQuery.value = query
        _matches.value = emptyList()
        _statusMessage.value = null
    }

    fun searchChannel() {
        val query = _searchQuery.value.trim()
        if (query.isEmpty() || _isLoading.value) return
        _isLoading.value = true
        _matches.value = emptyList()
        _statusMessage.value = null
        searchJob = viewModelScope.launch {
            try {
                val results = telegramRepository.searchMusicChats(query)
                _matches.value = results
                if (results.isEmpty()) {
                    _statusMessage.value = "No matching channels or groups. For private chats, join in Telegram first."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _statusMessage.value = "Could not find this chat. Check the link, connection and Telegram membership."
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun syncChat(chatId: Long) {
        if (_isLoading.value || _matches.value.none { it.id == chatId }) return
        _isLoading.value = true
        _matches.value = emptyList()
        _searchQuery.value = ""
        _statusMessage.value = "Syncing songs from Telegram…"

        viewModelScope.launch {
            try {
                val chat = telegramRepository.requireMusicChat(chatId)
                val allSongs = telegramRepository.getAudioMessages(chatId)
                musicRepository.replaceTelegramSongsForChannel(chatId, allSongs)

                val localPhotoPath = try {
                    chat.photoFileId?.let { telegramRepository.downloadFileAwait(it) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null // Optional avatar downloads must not block audio sync.
                }

                val baseEntity = TelegramChannelEntity(
                    chatId = chat.id,
                    title = chat.title,
                    username = chat.username,
                    songCount = allSongs.size,
                    lastSyncTime = System.currentTimeMillis(),
                    photoPath = localPhotoPath
                )

                // Always save base entity first for channel playlist
                musicRepository.saveTelegramChannel(baseEntity)

                if (chat.isForum) {
                    val topics = telegramRepository.getForumTopics(chatId)
                    if (topics.isNotEmpty()) {
                        musicRepository.replaceTopicsForChannel(chatId, topics)
                        var totalSongs = 0
                        topics.forEach { topic ->
                            val topicSongs = telegramRepository.getAudioMessagesByTopic(chatId, topic.threadId)
                            totalSongs += topicSongs.size
                            musicRepository.replaceTelegramSongsForTopic(
                                chatId = chatId,
                                threadId = topic.threadId,
                                topicName = topic.name,
                                songs = topicSongs
                            )
                            musicRepository.saveTelegramTopics(chatId, listOf(
                                topic.copy(
                                    songCount = topicSongs.size,
                                    lastSyncTime = System.currentTimeMillis()
                                )
                            ))
                        }
                        musicRepository.saveTelegramChannel(baseEntity.copy(songCount = totalSongs))
                        _statusMessage.value = "Success! $totalSongs songs across ${topics.size} topics added. You can close this window."
                    } else {
                        _statusMessage.value = "Success! ${allSongs.size} songs added to library. You can close this window."
                    }
                } else {
                    _statusMessage.value = "Success! ${allSongs.size} songs added to library. You can close this window."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _statusMessage.value = "Sync failed. Check your connection and access to this Telegram chat."
            } finally {
                // Guarantee the unified-table sync runs even if forum ingestion threw
                // partway through the topic loop. Without this, topic songs persisted
                // to telegram_songs before the failure would stay invisible until the
                // next unrelated sync. KEEP policy means this is a no-op while another
                // sync is still in flight.
                runCatching { musicRepository.requestTelegramUnifiedSync() }
                _isLoading.value = false
            }
        }
    }

    fun dismiss() {
        searchJob?.cancel()
        searchJob = null
        _searchQuery.value = ""
        _matches.value = emptyList()
        if (!_isLoading.value) _statusMessage.value = null
    }
}
