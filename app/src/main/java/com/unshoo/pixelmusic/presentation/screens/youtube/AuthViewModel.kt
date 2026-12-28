package com.unshoo.pixelmusic.presentation.screens.youtube

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unshoo.pixelmusic.data.model.youtube.Cookies
import com.unshoo.pixelmusic.data.remote.youtube.DatastoreRepository
import com.unshoo.pixelmusic.data.remote.youtube.YouTubePremiumStatus
import com.unshoo.pixelmusic.data.remote.youtube.YoutubeHelper
import com.unshoo.pixelmusic.data.worker.YouTubeLibrarySyncManager
import com.unshoo.pixelmusic.presentation.viewmodel.ListeningStatsTracker
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import unshoo.ianshulyadav.pixelmusic.innertube.PlaybackAuthState
import unshoo.ianshulyadav.pixelmusic.innertube.YouTube
import javax.inject.Inject

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val datastoreRepository: DatastoreRepository,
    private val youTubeLibrarySyncManager: YouTubeLibrarySyncManager,
    private val listeningStatsTracker: ListeningStatsTracker,
) : ViewModel() {
    private val flow = YouTubeLogin(
        scope = viewModelScope,
        discover = { session -> withContext(Dispatchers.IO) { YouTube.channels(session) } },
        fetch = { session ->
            withContext(Dispatchers.IO) { YouTube.accountInfo(session).getOrNull() }
        },
        persist = { session, profile ->
            datastoreRepository.saveYouTubeSession(
                Cookies(session.cookie.orEmpty()), session.dataSyncId.orEmpty(), profile, session.pageId
            )
        },
        activate = { session, profile ->
            YouTube.authState = session.copy(webClientPoTokenEnabled = YouTube.authState.webClientPoTokenEnabled)
            YouTube.useLoginForBrowse = true
            YoutubeHelper.clearStreamCache()
            profile.isPremium?.let { YouTubePremiumStatus.recordChecked(session, it) }
            youTubeLibrarySyncManager.syncAfterLogin()
            listeningStatsTracker.refreshMergedYoutubeHistory()
        },
    )
    internal val login = flow.login

    internal val channels = datastoreRepository.channelLabels

    internal fun selectChannel(id: String) {
        viewModelScope.launch {
            datastoreRepository.savedSession(id)?.let { flow.verify(it, manual = true, switchCurrent = id == "active") }
        }
    }

    internal fun forgetChannel(id: String) {
        viewModelScope.launch { datastoreRepository.forgetChannel(id) }
    }

    internal fun verify(dataSyncId: String, cookie: String?) {
        flow.verify(PlaybackAuthState(cookie = cookie, dataSyncId = dataSyncId).normalized(), manual = false)
    }

    internal fun chooseChannel(index: Int) = flow.chooseChannel(index)
    internal fun backToChannels() = flow.backToChannels()
    internal fun checkProfile() = flow.checkProfile()
    internal fun returnToBrowser() = flow.returnToBrowser()
    internal fun connect() = flow.connect()
}
