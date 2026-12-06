package com.unshoo.pixelmusic.presentation.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unshoo.pixelmusic.data.listenbrainz.ListenBrainz
import com.unshoo.pixelmusic.data.listenbrainz.MixTrack
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.model.Playlist
import com.unshoo.pixelmusic.data.preferences.PlaylistPreferencesRepository
import com.unshoo.pixelmusic.data.preferences.UserPreferencesRepository
import com.unshoo.pixelmusic.data.repository.MusicRepository
import com.unshoo.pixelmusic.data.remote.youtube.toNativeSong
import unshoo.ianshulyadav.pixelmusic.innertube.YouTube
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.filterVideo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import java.util.UUID
import kotlin.math.absoluteValue
import timber.log.Timber

data class SmartMixUiState(
    val isListenBrainzLoggedIn: Boolean = false,
    val username: String = "",
    val isGenerating: Boolean = false,
    val generationProgress: String = "",
    val selectedMode: String? = null,
    val trackCount: Int = 25,
    val timePeriod: String = "overall", // overall, 12month, 6month, 3month, 1month, 7day
    val seedTrackName: String = "",
    /** MBID of a seed picked from search or top tracks; cleared when the name is typed by hand. */
    val seedTrackMbid: String? = null,
    val seedArtistName: String = "",
    val seedArtistInput: String = "",
    val tagInput: String = "",
    val isSearchingSeed: Boolean = false,
    val searchTrackResults: List<MixTrack> = emptyList(),
    val searchArtistResults: List<String> = emptyList(),
    val topTracksForSeed: List<MixTrack> = emptyList(),
    val topArtistsForSeed: List<String> = emptyList(),
    val isSearchingTopSeeds: Boolean = false,
    val toastMessage: String? = null,
    val generatedPlaylistId: String? = null
)

@HiltViewModel
class SmartMixViewModel @Inject constructor(
    private val musicRepository: MusicRepository,
    private val playlistPreferencesRepository: PlaylistPreferencesRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val dailyMixStateHolder: DailyMixStateHolder,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(SmartMixUiState())
    
    // Daily Mix generation states for the ListenBrainz recommendation generator
    private val _dailyMixGenGenerating = MutableStateFlow(false)
    val dailyMixGenGenerating: StateFlow<Boolean> = _dailyMixGenGenerating.asStateFlow()

    private val _dailyMixGenProgress = MutableStateFlow<String?>(null)
    val dailyMixGenProgress: StateFlow<String?> = _dailyMixGenProgress.asStateFlow()

    private val _dailyMixGenError = MutableStateFlow<String?>(null)
    val dailyMixGenError: StateFlow<String?> = _dailyMixGenError.asStateFlow()

    private val _dailyMixGenSuccess = MutableStateFlow(false)
    val dailyMixGenSuccess: StateFlow<Boolean> = _dailyMixGenSuccess.asStateFlow()
    val uiState: StateFlow<SmartMixUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            userPreferencesRepository.listenBrainzTokenFlow.collect { session ->
                _uiState.update { it.copy(isListenBrainzLoggedIn = session.isNotEmpty()) }
            }
        }
        viewModelScope.launch {
            userPreferencesRepository.listenBrainzUsernameFlow.collect { username ->
                _uiState.update { it.copy(username = username) }
            }
        }
    }

    fun setSelectedMode(mode: String?) {
        _uiState.update { it.copy(selectedMode = mode) }
    }

    fun setTrackCount(count: Int) {
        _uiState.update { it.copy(trackCount = count) }
    }

    fun setTimePeriod(period: String) {
        _uiState.update { it.copy(timePeriod = period) }
    }

    fun setSeedTrackName(name: String) {
        _uiState.update { it.copy(seedTrackName = name, seedTrackMbid = null) }
    }

    fun setSeedArtistName(name: String) {
        _uiState.update { it.copy(seedArtistName = name, seedTrackMbid = null) }
    }

    /** Uses a track picked from search results or top tracks as the seed, keeping its MBID. */
    fun selectSeedTrack(track: MixTrack) {
        _uiState.update {
            it.copy(seedTrackName = track.name, seedArtistName = track.artist, seedTrackMbid = track.recordingMbid)
        }
    }

    fun setSeedArtistInput(name: String) {
        _uiState.update { it.copy(seedArtistInput = name) }
    }

    fun setTagInput(tag: String) {
        _uiState.update { it.copy(tagInput = tag) }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun clearGeneratedPlaylistId() {
        _uiState.update { it.copy(generatedPlaylistId = null) }
    }

    // --- Search Seed Methods ---

    fun searchSeedTrack() {
        val track = _uiState.value.seedTrackName.trim()
        val artist = _uiState.value.seedArtistName.trim()
        if (track.isEmpty()) {
            _uiState.update { it.copy(toastMessage = "Enter track name to search") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSearchingSeed = true, searchTrackResults = emptyList()) }
            try {
                val tracks = ListenBrainz.searchRecordings(track, artist.ifEmpty { null }, 15)
                _uiState.update { it.copy(searchTrackResults = tracks, isSearchingSeed = false) }
            } catch (e: Exception) {
                Timber.e(e, "Track search failed")
                _uiState.update { it.copy(isSearchingSeed = false, toastMessage = "Search failed: ${e.localizedMessage}") }
            }
        }
    }

    fun searchSeedArtist() {
        val artist = _uiState.value.seedArtistInput.trim()
        if (artist.isEmpty()) {
            _uiState.update { it.copy(toastMessage = "Enter artist name to search") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSearchingSeed = true, searchArtistResults = emptyList()) }
            try {
                val artists = ListenBrainz.searchArtists(artist, 15).map { it.name }
                _uiState.update { it.copy(searchArtistResults = artists, isSearchingSeed = false) }
            } catch (e: Exception) {
                Timber.e(e, "Artist search failed")
                _uiState.update { it.copy(isSearchingSeed = false, toastMessage = "Search failed: ${e.localizedMessage}") }
            }
        }
    }

    fun loadTopTracksForSeed() {
        val user = _uiState.value.username
        if (user.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSearchingTopSeeds = true, topTracksForSeed = emptyList()) }
            try {
                val tracks = ListenBrainz.topRecordings(user, "all_time", 20)
                _uiState.update { it.copy(topTracksForSeed = tracks, isSearchingTopSeeds = false) }
            } catch (e: Exception) {
                Timber.e(e, "Load top tracks failed")
                _uiState.update { it.copy(isSearchingTopSeeds = false, toastMessage = "Failed to load top tracks: ${e.localizedMessage}") }
            }
        }
    }

    fun loadTopArtistsForSeed() {
        val user = _uiState.value.username
        if (user.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSearchingTopSeeds = true, topArtistsForSeed = emptyList()) }
            try {
                val artists = ListenBrainz.topArtists(user, "all_time", 20).map { it.name }
                _uiState.update { it.copy(topArtistsForSeed = artists, isSearchingTopSeeds = false) }
            } catch (e: Exception) {
                Timber.e(e, "Load top artists failed")
                _uiState.update { it.copy(isSearchingTopSeeds = false, toastMessage = "Failed to load top artists: ${e.localizedMessage}") }
            }
        }
    }

    // --- Generation Method ---

    fun generatePlaylist() {
        val state = _uiState.value
        val mode = state.selectedMode ?: return
        val user = state.username
        val limit = state.trackCount

        if (user.isEmpty()) {
            _uiState.update { it.copy(toastMessage = "Link your ListenBrainz account first") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isGenerating = true, generationProgress = "Connecting to ListenBrainz...") }
            try {
                // Step 1: Ask ListenBrainz for tracks
                val candidateTracks = withContext(Dispatchers.IO) {
                    when (mode) {
                        "top" -> fetchTopTracks(user, limit, state.timePeriod)
                        "library" -> fetchTopTracks(user, limit, "overall")
                        "recent" -> fetchRecentTracks(user, limit)
                        "similar-tracks" -> {
                            if (state.seedTrackName.isBlank() || state.seedArtistName.isBlank()) {
                                throw IllegalArgumentException("Enter a seed track and artist")
                            }
                            fetchSimilarTracks(state.seedTrackName, state.seedArtistName, state.seedTrackMbid, limit)
                        }
                        "similar-artists" -> {
                            if (state.seedArtistInput.isBlank()) {
                                throw IllegalArgumentException("Enter a seed artist")
                            }
                            fetchSimilarArtistTracks(state.seedArtistInput, limit)
                        }
                        "tag" -> {
                            if (state.tagInput.isBlank()) {
                                throw IllegalArgumentException("Enter a genre/tag")
                            }
                            fetchTagTracks(state.tagInput, limit)
                        }
                        "mix" -> fetchMix(user, limit)
                        "recommendations" -> fetchRecommendations(user, limit)
                        else -> emptyList()
                    }
                }

                if (candidateTracks.isEmpty()) {
                    throw Exception("No tracks found on ListenBrainz for your selections. New accounts may need a day before stats appear.")
                }

                // Step 2: Resolve tracks to YouTube Music IDs
                val basePlaylistName = generatePlaylistName(mode, state, candidateTracks)
                val allPlaylists = playlistPreferencesRepository.userPlaylistsFlow.first()
                
                // Always generate a unique professional playlist name (e.g. "For You #2", "Weekly Vibe #3") so older mixes are preserved
                var finalPlaylistName = basePlaylistName
                var suffixCounter = 1
                while (allPlaylists.any { it.name.equals(finalPlaylistName, ignoreCase = true) }) {
                    suffixCounter++
                    finalPlaylistName = "$basePlaylistName #$suffixCounter"
                }

                _uiState.update { it.copy(generationProgress = "Resolving streamable tracks on YouTube Music (0/${candidateTracks.size})...") }

                val resolvedSongs = resolveInOrder(candidateTracks, limit) { done ->
                    _uiState.update { it.copy(generationProgress = "Resolving streamable tracks on YouTube Music ($done/${candidateTracks.size})...") }
                }

                val finalSongs = resolvedSongs

                if (finalSongs.isEmpty()) {
                    throw Exception("Could not find playable matches on YouTube Music for any generated tracks.")
                }

                // Step 3: Insert songs into Room database
                _uiState.update { it.copy(generationProgress = "Saving tracks to local database...") }
                withContext(Dispatchers.IO) {
                    musicRepository.insertYoutubeSongs(finalSongs)
                }

                // Step 4: Create unique mix playlist in Room database
                _uiState.update { it.copy(generationProgress = "Creating your mix playlist...") }
                val songIds = finalSongs.map { "youtube_${it.youtubeId}" }
                
                val coverImage = candidateTracks.firstOrNull { it.imageUrl.isNotEmpty() }?.imageUrl

                val newPlaylist = withContext(Dispatchers.IO) {
                    playlistPreferencesRepository.createPlaylist(
                        name = finalPlaylistName,
                        songIds = songIds,
                        isAiGenerated = true,
                        coverImageUri = coverImage,
                        // Stored id kept from the Last.fm days so existing mixes stay grouped.
                        source = "LASTFM_MIX"
                    )
                }

                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        generatedPlaylistId = newPlaylist.id,
                        toastMessage = "Smart Mix created successfully!"
                    )
                }
            } catch (e: Exception) {
                Timber.e(e, "Mix generation failed")
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        toastMessage = "Generation failed: ${e.localizedMessage}"
                    )
                }
            }
        }
    }

    /**
     * Matches [candidates] on YouTube Music a few at a time and returns up to [limit] songs in
     * the candidates' own order (so ranked modes keep their ranking), without repeating a video.
     */
    private suspend fun resolveInOrder(
        candidates: List<MixTrack>,
        limit: Int,
        onProgress: (Int) -> Unit,
    ): List<Song> = coroutineScope {
        val semaphore = Semaphore(3)
        val done = java.util.concurrent.atomic.AtomicInteger(0)
        val matches = candidates.map { track ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    resolveTrackToYoutubeSong(track).also { onProgress(done.incrementAndGet()) }
                }
            }
        }.awaitAll()
        val seen = HashSet<String>()
        matches.filterNotNull()
            .filter { song -> song.youtubeId?.let(seen::add) == true }
            .take(limit)
    }

    private suspend fun resolveTrackToYoutubeSong(track: MixTrack): Song? {
        return try {
            val query = "${track.name} ${track.artist}"
            val result = YouTube.search(query, YouTube.SearchFilter.FILTER_SONG).getOrNull()
            val songsList = result?.items?.filterIsInstance<SongItem>()?.filterVideo(true).orEmpty()
            
            // Prefer ATV (official audio tracks)
            val songItem = songsList.firstOrNull {
                val musicVideoType = it.endpoint?.watchEndpointMusicSupportedConfigs?.watchEndpointMusicConfig?.musicVideoType
                musicVideoType == "MUSIC_VIDEO_TYPE_ATV"
            } ?: songsList.firstOrNull() ?: return null

            val native = songItem.toNativeSong()
            native.copy(
                title = if (track.name.isNotBlank()) track.name else native.title,
                artist = if (track.artist.isNotBlank()) track.artist else native.artist,
                album = native.album.takeIf { it.isNotBlank() && it != "YouTube Music" } ?: "YouTube Music"
            )
        } catch (e: Exception) {
            null
        }
    }

    private fun generatePlaylistName(mode: String, state: SmartMixUiState, tracks: List<MixTrack>): String {
        val artistRaw = tracks.firstOrNull()?.artist?.takeIf { it.isNotBlank() }
            ?: state.seedArtistInput.takeIf { it.isNotBlank() }
            ?: state.seedArtistName.takeIf { it.isNotBlank() }
        
        val artistClean = artistRaw?.replace(Regex("[^a-zA-Z0-9]"), "")
            ?.let { if (it.length > 9) it.take(9) else it }
            ?.replaceFirstChar { it.uppercase() }

        val trackRaw = state.seedTrackName.takeIf { it.isNotBlank() } ?: tracks.firstOrNull()?.name
        val trackClean = trackRaw?.replace(Regex("[^a-zA-Z0-9]"), "")
            ?.let { if (it.length > 9) it.take(9) else it }
            ?.replaceFirstChar { it.uppercase() }

        val tagClean = state.tagInput.takeIf { it.isNotBlank() }
            ?.replace(Regex("[^a-zA-Z0-9]"), "")
            ?.let { if (it.length > 9) it.take(9) else it }
            ?.replaceFirstChar { it.uppercase() }

        return when (mode) {
            "top" -> {
                val prefix = artistClean ?: "Sonic"
                when (state.timePeriod) {
                    "overall" -> "${prefix}Era"
                    "12month" -> "${prefix}Spectrum"
                    "6month" -> "${prefix}Pulse"
                    "3month" -> "${prefix}Drift"
                    "1month" -> "${prefix}Wave"
                    "7day" -> "${prefix}Flow"
                    else -> "${prefix}Sphere"
                }
            }
            "library" -> if (artistClean != null) "${artistClean}Vault" else "VaultCraft"
            "recent" -> if (artistClean != null) "${artistClean}Rotation" else "HeavyRotation"
            "similar-tracks" -> {
                val seed = trackClean ?: artistClean ?: "Track"
                "${seed}Echo"
            }
            "similar-artists" -> {
                val seed = artistClean ?: "Artist"
                "${seed}Radio"
            }
            "tag" -> {
                val seed = tagClean ?: artistClean ?: "Genre"
                "${seed}Hood"
            }
            "mix" -> if (artistClean != null) "${artistClean}Algo" else "AlgorhythmFlow"
            "recommendations" -> if (artistClean != null) "${artistClean}Mix" else "AstroPulse"
            else -> if (artistClean != null) "${artistClean}Flow" else "CyberVibe"
        }
    }

    // --- ListenBrainz track fetch helpers ---

    private fun trackKey(track: MixTrack) = "${track.name}|${track.artist}".lowercase()

    private suspend fun fetchTopTracks(user: String, limit: Int, period: String): List<MixTrack> {
        val fetchLimit = (limit * 3).coerceAtMost(100)
        val range = ListenBrainz.rangeFor(period)
        // A random page now and then, so repeated mixes don't always start from the same songs.
        val offset = listOf(0, 0, fetchLimit).random()
        val tracks = ListenBrainz.topRecordings(user, range, fetchLimit, offset).ifEmpty {
            if (offset > 0) ListenBrainz.topRecordings(user, range, fetchLimit, 0) else emptyList()
        }
        return tracks.shuffled()
    }

    private suspend fun fetchRecentTracks(user: String, limit: Int): List<MixTrack> =
        ListenBrainz.recentListens(user, (limit * 3).coerceAtMost(100))
            .map { it.track }
            .distinctBy(::trackKey)

    /** Songs played in the same sessions as [seed]; uses its MBID when ListenBrainz gave one. */
    private suspend fun similarTo(seed: MixTrack, count: Int): List<MixTrack> =
        seed.recordingMbid?.let { ListenBrainz.similarRecordingsByMbid(it, count) }
            ?.takeIf { it.isNotEmpty() }
            ?: ListenBrainz.similarRecordings(seed.name, seed.artist, count)

    private suspend fun fetchSimilarTracks(track: String, artist: String, mbid: String?, limit: Int): List<MixTrack> =
        similarTo(MixTrack(track, artist, recordingMbid = mbid), (limit * 4).coerceAtMost(100)).shuffled()

    private suspend fun fetchSimilarArtistTracks(artist: String, limit: Int): List<MixTrack> {
        val artists = ListenBrainz.similarArtists(artist, 20).shuffled().take(8)
        val perArtist = (limit / 5).coerceAtLeast(4)
        return coroutineScope {
            artists.map { a ->
                async { runCatching { ListenBrainz.artistTopRecordings(a, 30).shuffled().take(perArtist) }.getOrDefault(emptyList()) }
            }.awaitAll().flatten()
        }.shuffled()
    }

    private suspend fun fetchTagTracks(tag: String, limit: Int): List<MixTrack> =
        ListenBrainz.tagRecordings(tag, (limit * 3).coerceAtMost(100)).shuffled()

    private suspend fun fetchMix(user: String, total: Int): List<MixTrack> {
        val weighted = java.util.Collections.synchronizedList(mutableListOf<Pair<MixTrack, Int>>())

        coroutineScope {
            // Bucket A (weight 4) - heavy rotation: the user's top songs across a few time ranges
            launch {
                val periods = listOf("7day", "1month", "3month", "6month", "12month", "overall").shuffled().take(3)
                for (period in periods) {
                    runCatching {
                        ListenBrainz.topRecordings(user, ListenBrainz.rangeFor(period), 50, listOf(0, 0, 50).random())
                            .shuffled().forEach { weighted.add(it to 4) }
                    }
                }
            }

            // Bucket B (weight 3) - recent plays and songs similar to them
            launch {
                runCatching {
                    val recentSeeds = ListenBrainz.recentListens(user, 50).map { it.track }.shuffled().take(8)
                    recentSeeds.forEach { weighted.add(it to 3) }
                    for (seed in recentSeeds.take(5)) {
                        runCatching { similarTo(seed, 30).shuffled().forEach { weighted.add(it to 3) } }
                    }
                }
            }

            // Bucket C (weight 2) - top songs of artists similar to the user's favourites
            launch {
                runCatching {
                    val range = ListenBrainz.rangeFor(listOf("overall", "12month", "6month", "3month").random())
                    val topArtists = ListenBrainz.topArtists(user, range, 40).shuffled().take(5)
                    for (artist in topArtists) {
                        runCatching {
                            val similar = artist.mbid?.let { ListenBrainz.similarArtistsByMbid(it, 15) }
                                ?: ListenBrainz.similarArtists(artist.name, 15)
                            for (sa in similar.shuffled().take(3)) {
                                runCatching {
                                    ListenBrainz.artistTopRecordings(sa, 30).shuffled().take(12)
                                        .forEach { weighted.add(it to 2) }
                                }
                            }
                        }
                    }
                }
            }

            // Bucket D (weight 1) - the user's favourite genres
            launch {
                runCatching {
                    val tags = ListenBrainz.userTopTags(user, 12)
                    for (tag in tags.shuffled().take(4)) {
                        runCatching { ListenBrainz.tagRecordings(tag, 25).shuffled().forEach { weighted.add(it to 1) } }
                    }
                }
            }
        }

        // Deduplicate - keep highest weight
        val deduped = mutableMapOf<String, Pair<MixTrack, Int>>()
        for ((track, weight) in weighted.toList()) {
            val k = trackKey(track)
            val existing = deduped[k]
            if (existing == null || weight > existing.second) {
                deduped[k] = track to weight
            }
        }

        // Merge tiers, shuffling within each weight tier for variety
        val merged = listOf(4, 3, 2, 1).flatMap { w ->
            deduped.values.filter { it.second == w }.map { it.first }.shuffled()
        }

        // Strict artist cap: max 2 tracks per artist for wide variety
        val artistCount = mutableMapOf<String, Int>()
        return merged.filter { track ->
            val ak = track.artist.lowercase()
            val count = artistCount[ak] ?: 0
            artistCount[ak] = count + 1
            count < 2
        }.take(total * 2) // spare candidates for songs YouTube Music can't match
    }

    private suspend fun fetchRecommendations(user: String, total: Int): List<MixTrack> {
        // Build the taste profile
        val topTrackKeys = mutableSetOf<String>()
        val topTrackSeeds = mutableListOf<MixTrack>()
        val recentTrackKeys = mutableSetOf<String>()
        val recentTrackSeeds = mutableListOf<MixTrack>()
        val topArtists = mutableListOf<com.unshoo.pixelmusic.data.listenbrainz.LbArtist>()
        val recentArtists = mutableSetOf<String>()
        val topTags = mutableListOf<String>()

        coroutineScope {
            val d1 = async { runCatching { ListenBrainz.topRecordings(user, "all_time", 50) }.getOrDefault(emptyList()) }
            val d2 = async { runCatching { ListenBrainz.recentListens(user, 50).map { it.track } }.getOrDefault(emptyList()) }
            val d3 = async { runCatching { ListenBrainz.topArtists(user, "all_time", 30) }.getOrDefault(emptyList()) }
            val d4 = async { runCatching { ListenBrainz.userTopTags(user, 15) }.getOrDefault(emptyList()) }

            d1.await().forEach { t ->
                topTrackKeys.add(trackKey(t))
                topTrackSeeds.add(t)
            }
            d2.await().forEach { t ->
                recentTrackKeys.add(trackKey(t))
                recentTrackSeeds.add(t)
                recentArtists.add(t.artist.lowercase())
            }
            topArtists.addAll(d3.await())
            topTags.addAll(d4.await().map { it.lowercase() })
        }
        val topArtistNames = topArtists.map { it.name.lowercase() }.toSet()

        val weighted = java.util.Collections.synchronizedList(mutableListOf<Pair<MixTrack, Int>>()) // thread-safe: concurrent launches write to this

        coroutineScope {
            // Bucket A (weight 4) - similar to recent seeds
            launch {
                recentTrackSeeds.distinctBy(::trackKey).shuffled().take(6).forEach { seed ->
                    runCatching { similarTo(seed, 30).forEach { weighted.add(it to 4) } }
                }
            }
            // Bucket B (weight 3) - similar to top seeds
            launch {
                topTrackSeeds.shuffled().take(5).forEach { seed ->
                    runCatching { similarTo(seed, 25).forEach { weighted.add(it to 3) } }
                }
            }
            // Bucket C (weight 2) - top tracks from similar artists
            launch {
                topArtists.shuffled().take(6).forEach { artist ->
                    runCatching {
                        val similar = artist.mbid?.let { ListenBrainz.similarArtistsByMbid(it, 15) }
                            ?: ListenBrainz.similarArtists(artist.name, 15)
                        similar.shuffled().take(4).forEach { sa ->
                            runCatching {
                                ListenBrainz.artistTopRecordings(sa, 20).shuffled().take(10)
                                    .forEach { weighted.add(it to 2) }
                            }
                        }
                    }
                }
            }
            // Bucket D (weight 1) - genre discoveries
            if (topTags.isNotEmpty()) {
                launch {
                    val perTag = (total * 0.35).toInt().coerceAtLeast(5)
                    topTags.shuffled().take(4).forEach { tag ->
                        runCatching { ListenBrainz.tagRecordings(tag, perTag).forEach { weighted.add(it to 1) } }
                    }
                }
            }
        }

        // Deduplicate
        val deduped = mutableMapOf<String, Pair<MixTrack, Int>>()
        for ((track, weight) in weighted.toList()) {
            val k = trackKey(track)
            val existing = deduped[k]
            if (existing == null || weight > existing.second) {
                deduped[k] = track to weight
            }
        }

        // Scoring candidates
        val scored = deduped.values.map { (track, weight) ->
            val score = scoreTrack(track, weight, recentTrackKeys, topArtistNames, recentArtists, topTrackKeys)
            Triple(track, weight, score)
        }

        // Filter and balance
        // Strict pass: score >= 30
        var filtered = scored.filter { it.third >= 30 }
        // Relax if thin
        if (filtered.size < (total * 0.65).toInt()) {
            filtered = scored.filter { it.third >= 10 }
        }
        // Supplement if still thin
        if (filtered.size < (total * 0.5).toInt()) {
            val filteredKeys = filtered.map { trackKey(it.first) }.toSet()
            val supplements = scored.filter { it.third != -1 && trackKey(it.first) !in filteredKeys }
                .sortedByDescending { it.third }
            filtered = filtered + supplements
        }

        filtered = filtered.sortedByDescending { it.third }

        // 60/40 balance of familiar (weight >= 3) vs discovery (weight <= 2)
        val familiarTarget = (total * 0.60).toInt()
        val discoveryTarget = (total * 0.40).toInt()
        val familiarPool = filtered.filter { it.second >= 3 }
        val discoveryPool = filtered.filter { it.second <= 2 }

        var balanced = familiarPool.take(familiarTarget) + discoveryPool.take(discoveryTarget)
        if (balanced.size < total) {
            val balancedKeys = balanced.map { trackKey(it.first) }.toSet()
            val extras = filtered.filter { trackKey(it.first) !in balancedKeys }
            balanced = balanced + extras
        }

        // Artist diversity - max 2 tracks per artist
        val artistCount = mutableMapOf<String, Int>()
        return balanced.map { it.first }.filter { track ->
            val ak = track.artist.lowercase()
            val count = artistCount[ak] ?: 0
            artistCount[ak] = count + 1
            count < 2
        }.take(total * 2) // best `total` first; the rest stand in for songs YouTube Music can't match
    }

    private fun scoreTrack(
        track: MixTrack,
        bucketWeight: Int,
        recentTrackKeys: Set<String>,
        topArtistNames: Set<String>,
        recentArtists: Set<String>,
        topTrackKeys: Set<String>
    ): Int {
        val trackKey = trackKey(track)
        val artistKey = track.artist.lowercase()

        // Hard reject: recently heard
        if (recentTrackKeys.contains(trackKey)) return -1

        var score = 0

        // Bucket confidence
        when (bucketWeight) {
            4 -> score += 40
            3 -> score += 30
            2 -> score += 20
        }

        // Artist familiarity
        if (topArtistNames.contains(artistKey)) score += 50
        if (recentArtists.contains(artistKey)) score += 30

        // Known favourite penalty
        if (topTrackKeys.contains(trackKey)) score -= 15

        return score.coerceAtLeast(0)
    }

    // Dynamic coroutine helper
    private suspend fun <T> coroutineScope(block: suspend kotlinx.coroutines.CoroutineScope.() -> T): T {
        return kotlinx.coroutines.coroutineScope(block)
    }

    fun dismissDailyMixGenSheet() {
        _dailyMixGenError.value = null
        _dailyMixGenSuccess.value = false
        _dailyMixGenGenerating.value = false
        _dailyMixGenProgress.value = null
    }

    fun generateDailyMixListenBrainz(
        mode: String,
        trackCount: Int,
        timePeriod: String = "overall",
        seedTrackName: String = "",
        seedArtistName: String = "",
        seedTrackMbid: String? = null,
        seedArtistInput: String = "",
        tagInput: String = ""
    ) {
        val user = _uiState.value.username
        if (user.isEmpty()) {
            _dailyMixGenError.value = "Link your ListenBrainz account first in settings."
            return
        }

        viewModelScope.launch {
            _dailyMixGenGenerating.value = true
            _dailyMixGenError.value = null
            _dailyMixGenSuccess.value = false
            _dailyMixGenProgress.value = "Connecting to ListenBrainz..."

            try {
                // Step 1: Ask ListenBrainz for tracks
                val candidateTracks = withContext(Dispatchers.IO) {
                    when (mode) {
                        "top" -> fetchTopTracks(user, trackCount, timePeriod)
                        "library" -> fetchTopTracks(user, trackCount, "overall")
                        "recent" -> fetchRecentTracks(user, trackCount)
                        "similar-tracks" -> {
                            if (seedTrackName.isBlank() || seedArtistName.isBlank()) {
                                throw IllegalArgumentException("Enter a seed track and artist")
                            }
                            fetchSimilarTracks(seedTrackName, seedArtistName, seedTrackMbid, trackCount)
                        }
                        "similar-artists" -> {
                            if (seedArtistInput.isBlank()) {
                                throw IllegalArgumentException("Enter a seed artist")
                            }
                            fetchSimilarArtistTracks(seedArtistInput, trackCount)
                        }
                        "tag" -> {
                            if (tagInput.isBlank()) {
                                throw IllegalArgumentException("Enter a genre/tag")
                            }
                            fetchTagTracks(tagInput, trackCount)
                        }
                        "mix" -> fetchMix(user, trackCount)
                        "recommendations" -> fetchRecommendations(user, trackCount)
                        else -> emptyList()
                    }
                }

                if (candidateTracks.isEmpty()) {
                    throw Exception("No tracks found on ListenBrainz for your selections. New accounts may need a day before stats appear.")
                }

                _dailyMixGenProgress.value = "Resolving tracks on YouTube Music (0/${candidateTracks.size})..."

                // Step 2: Resolve tracks to YouTube Music IDs
                val resolvedSongs = resolveInOrder(candidateTracks, trackCount) { done ->
                    _dailyMixGenProgress.value = "Resolving tracks on YouTube Music ($done/${candidateTracks.size})..."
                }

                if (resolvedSongs.isEmpty()) {
                    throw Exception("Could not find playable matches on YouTube Music.")
                }

                // Step 3: Insert songs into Room database
                _dailyMixGenProgress.value = "Saving tracks to local database..."
                withContext(Dispatchers.IO) {
                    musicRepository.insertYoutubeSongs(resolvedSongs)
                }

                // Step 4: ONLY set Daily Mix songs
                _dailyMixGenProgress.value = "Updating Daily Mix songs..."
                dailyMixStateHolder.setDailyMixSongs(resolvedSongs)
                
                _dailyMixGenSuccess.value = true
                _dailyMixGenProgress.value = "Success! Daily Mix updated."
            } catch (e: Exception) {
                Timber.e(e, "Daily Mix ListenBrainz generation failed")
                _dailyMixGenError.value = e.localizedMessage ?: "Unknown error"
            } finally {
                _dailyMixGenGenerating.value = false
            }
        }
    }
}
