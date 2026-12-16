
package com.unshoo.pixelmusic.data.lossless.audiosource

import java.text.Normalizer
import com.unshoo.pixelmusic.data.lossless.constants.AudioSourceType
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class DirectStream(
    val uri: String,
    val mimeType: String,
    val codecs: String,
    val contentLength: Long?,

    val label: String,
    val source: AudioSourceType,

    val matchedTitle: String? = null,
    val matchedArtist: String? = null,
    val matchedAlbum: String? = null,
    val matchedDurationMs: Long? = null,

    val sampleRate: Int? = null,
    val bitDepth: Int? = null,
)

fun DirectStream.pcmBitrateOrNull(channels: Int = 2): Int? {
    val rate = sampleRate?.takeIf { it > 0 } ?: return null
    val depth = bitDepth?.takeIf { it > 0 } ?: return null
    return rate * depth * channels
}

object TitleMatch {
    const val ACCEPT_THRESHOLD = 0.85
    private const val TITLE_ONLY_THRESHOLD = 0.95
    private const val MIN_TITLE_WITH_METADATA = 0.88
    private const val MIN_ARTIST = 0.80
    private const val DURATION_HARD_GATE_MS = 6_000L

    data class Result(
        val accepted: Boolean,
        val score: Double,
        val title: Double,
        val artist: Double?,
        val duration: Double?,
        val reason: String,
    )

    fun normalize(value: String?): String =
        (value ?: "")
            .lowercase()
            .let { Normalizer.normalize(it, Normalizer.Form.NFD) }
            .replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .replace(Regex("""\b(feat|ft|featuring)\b.*$"""), "")
            .replace(Regex("""\b(explicit|clean|remaster|remastered|version|audio|official)\b"""), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    fun ratio(
        wanted: String?,
        candidate: String?,
    ): Double {
        val a = normalize(wanted)
        val b = normalize(candidate)
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0
        val direct = jaroWinkler(a, b)

        val wantedSegments = splitRawTitleSegments(wanted)
        val candidateSegments = splitRawTitleSegments(candidate)
        val wantedNormalized = wantedSegments.map(::normalize).filter { it.length >= 3 }
        val candidateNormalized = candidateSegments.map(::normalize).filter { it.length >= 3 }

        val bestWantedSegment = wantedNormalized.maxOfOrNull { jaroWinkler(it, b) } ?: 0.0
        val bestCandidateSegment = candidateNormalized.maxOfOrNull { jaroWinkler(a, it) } ?: 0.0
        val bestCrossSegment =
            wantedNormalized.maxOfOrNull { ws ->
                candidateNormalized.maxOfOrNull { jaroWinkler(ws, it) } ?: 0.0
            } ?: 0.0
        return maxOf(direct, bestWantedSegment, bestCandidateSegment, bestCrossSegment)
    }

    private fun splitRawTitleSegments(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        val split =
            raw
                .split(Regex("""\s*[-/|:]\s*|\s*[－／｜：]\s*"""))
                .map { it.trim() }
                .filter { it.isNotEmpty() }
        return if (split.size <= 1) emptyList() else split
    }

    fun evaluate(
        wantedTitle: String,
        wantedArtists: List<String>,
        wantedAlbum: String?,
        wantedDurationMs: Long?,
        stream: DirectStream,
        strictMatch: Boolean = false,
    ): Result {
        if (strictMatch) {
            return recording(
                wantedTitle, wantedArtists, wantedAlbum, wantedDurationMs,
                stream.matchedTitle, stream.matchedArtist, stream.matchedAlbum, stream.matchedDurationMs,
            )
        }
        val candidateTitle = stream.matchedTitle
            ?: return Result(false, 0.0, 0.0, null, null, "provider returned no matched metadata")
        if (hasVersionMismatch(wantedTitle, candidateTitle)) {
            return Result(false, 0.0, ratio(wantedTitle, candidateTitle), null, null, "version mismatch")
        }

        val titleScore = ratio(wantedTitle, candidateTitle)
        val durationScore = durationScore(wantedDurationMs, stream.matchedDurationMs)

        val wantedArtist = wantedArtists.joinToString(", ").takeIf { it.isNotBlank() }
        val candidateArtist = stream.matchedArtist?.takeIf { it.isNotBlank() }
        val artistScore =
            if (wantedArtist != null && candidateArtist != null) artistRatio(wantedArtist, candidateArtist) else null

        if (artistScore != null && artistScore < MIN_ARTIST) {
            return Result(false, 0.0, titleScore, artistScore, durationScore, "artist mismatch")
        }
        if (durationScore == 0.0) {
            return Result(false, 0.0, titleScore, artistScore, durationScore, "duration differs by more than 6s")
        }

        if (artistScore == null) {
            val accepted = titleScore >= TITLE_ONLY_THRESHOLD
            val score = titleScore * 0.8 + (durationScore ?: 0.5) * 0.2
            return Result(accepted, score, titleScore, null, durationScore, if (accepted) "strict title fallback" else "artist metadata unavailable")
        }
        if (titleScore < MIN_TITLE_WITH_METADATA) {
            return Result(false, 0.0, titleScore, artistScore, durationScore, "title mismatch")
        }

        val albumScore = albumRatio(wantedAlbum, stream.matchedAlbum)
        val score =
            titleScore * 0.45 +
                artistScore * 0.30 +
                (durationScore ?: 0.5) * 0.20 +
                (albumScore ?: 0.5) * 0.05
        return Result(score >= ACCEPT_THRESHOLD, score, titleScore, artistScore, durationScore, if (score >= ACCEPT_THRESHOLD) "metadata match" else "composite score too low")
    }

    private fun durationScore(wantedMs: Long?, candidateMs: Long?): Double? {
        if (wantedMs == null || wantedMs <= 0 || candidateMs == null || candidateMs <= 0) return null
        val difference = abs(wantedMs - candidateMs)
        return when {
            difference > DURATION_HARD_GATE_MS -> 0.0
            difference <= 2_500L -> 1.0
            difference <= 4_500L -> 0.8
            else -> 0.5
        }
    }

    private fun albumRatio(wanted: String?, candidate: String?): Double? {
        if (wanted.isNullOrBlank() || candidate.isNullOrBlank()) return null
        return ratio(wanted, candidate)
    }

    private fun artistRatio(wanted: String, candidate: String): Double {
        val wantedParts = artistParts(wanted)
        val candidateParts = artistParts(candidate.replace(" - Topic", "", ignoreCase = true))
        if (wantedParts.isEmpty() || candidateParts.isEmpty()) return 0.0
        return wantedParts.maxOf { target ->
            candidateParts.maxOf { option ->
                if (target == option) {
                    1.0
                } else {
                    val jw = jaroWinkler(target, option)
                    if (jw >= 0.80) jw else 0.0
                }
            }
        }
    }

    private fun artistParts(value: String): List<String> =
        value
            .split(Regex("""\s*[,;&/]\s*|\s+(?:and|x)\s+""", RegexOption.IGNORE_CASE))
            .map(::normalize)
            .filter { it.isNotBlank() }

    private fun containsTokenRun(haystack: String, needle: String): Boolean {
        val target = normalize(needle)
        val candidate = normalize(haystack)
        if (target.length < 3) return false
        if (candidate == target) return true
        if (candidate.contains(target)) return true

        return splitRawTitleSegments(needle).any { segment ->
            val n = normalize(segment)
            n.length >= 3 && (candidate == n || candidate.contains(n))
        }
    }

    private val versionMarkers =
        listOf(
            "live", "concert", "remix", "rework", "acoustic", "instrumental", "karaoke",
            "cover", "demo", "sped up", "nightcore", "slowed", "extended", "radio edit",
            "clean", "explicit", "film version", "dialogue", "mashup",
            // Slowed/pitched fan versions are very common on lossless catalogs and sound like
            // 0.7-0.9x playback when matched to the original.
            "lofi", "lo fi", "reverb", "flip", "bass boosted", "8d", "chill version",
        )

    // A provider pin identifies where to search. It does not identify a recording.
    // Compare complete fields here. A shared subtitle or featured artist is insufficient.
    private val presentationTag = Regex(
        """(?i)\s*[\[(]?\b(?:official (?:music )?(?:video|audio)|lyric video|visuali[sz]er|lyrics|audio only)\b[\])]?\s*"""
    )
    private val number = Regex("""\p{N}+""")
    private val leadSeparator = Regex("""(?i)\s*[,;]\s*|\s+(?:&|x|feat\.?|ft\.?|featuring)\s+""")
    private val versionWords = versionMarkers + listOf("tribute", "speed up", "reprise", "unplugged", "edit", "remaster", "alternate")

    private fun clean(value: String): String = value
        .replace("&amp;", "&").replace("&#039;", "'").replace("&quot;", "\"")
        .replace(Regex("""(?i)\s*-\s*topic$"""), "").trim()

    // Removing all combining marks also removes vowels from Indic titles.
    private val latinAccents = Regex("""(?<=\p{IsLatin})\p{M}+""")
    private val punctuation = Regex("""[^\p{L}\p{M}\p{N}]+""")
    private val featureCredit = Regex("""\b(?:feat|ft|featuring)\b.*$""")

    private fun recordingText(value: String): String =
        Normalizer.normalize(value.lowercase(), Normalizer.Form.NFD)
            .replace(latinAccents, "")
            .replace(punctuation, " ").trim()

    private fun lead(value: String?): String =
        recordingText(clean(value.orEmpty()).split(leadSeparator, limit = 2).first())

    private fun versions(raw: String): Set<String> {
        val words = " " + clean(raw).lowercase().replace(Regex("""[^\p{L}\p{N}]+"""), " ")
            .replace("remastered", "remaster").replace("lo fi", "lofi") + " "
        return versionWords.filterTo(mutableSetOf()) { " $it " in words }
    }

    // Normalized edit distance avoids giving two different songs a large prefix bonus.
    private fun fullSimilarity(a: String, b: String): Double {
        if (a.isBlank() || b.isBlank()) return 0.0
        if (a == b) return 1.0
        val length = max(a.length, b.length)
        if (length > 512 || abs(a.length - b.length) * 10 > length) return 0.0
        if (number.findAll(a).map { it.value }.toList() != number.findAll(b).map { it.value }.toList()) return 0.0
        val row = IntArray(b.length + 1) { it }
        for (i in a.indices) {
            var diagonal = row[0]
            row[0] = i + 1
            for (j in b.indices) {
                val old = row[j + 1]
                row[j + 1] = minOf(row[j] + 1, old + 1, diagonal + if (a[i] == b[j]) 0 else 1)
                diagonal = old
            }
        }
        return 1.0 - row.last().toDouble() / length
    }

    fun recording(
        wantedTitle: String, wantedArtists: List<String>, wantedAlbum: String?, wantedDurationMs: Long?,
        title: String?, artist: String?, album: String?, durationMs: Long?,
        saavn: Boolean = false,
    ): Result {
        fun reject(reason: String) = Result(false, 0.0, 0.0, null, null, reason)
        if (title.isNullOrBlank() || versions(wantedTitle) != versions(title)) return reject("different version")
        val minimum = if (saavn) 0.95 else 0.90
        fun name(value: String) = recordingText(clean(value).replace(presentationTag, " "))
            .replace(featureCredit, "").trim()
        val titleScore = fullSimilarity(name(wantedTitle), name(title))
        if (titleScore < minimum) return reject("title mismatch")
        val primary = lead(wantedArtists.firstOrNull { it.isNotBlank() })
        val artistScore = fullSimilarity(primary, lead(artist))
        if (primary in setOf("unknown", "unknown artist", "various artists") || artistScore < minimum) {
            return reject("lead artist mismatch")
        }
        val duration = if (wantedDurationMs != null && wantedDurationMs > 0L) {
            if (durationMs == null || durationMs <= 0L) return reject("missing duration")
            val diff = abs(wantedDurationMs - durationMs)
            if (diff > (if (saavn) 3_000L else 5_000L) || diff > wantedDurationMs / 20) {
                return reject("duration mismatch")
            }
            1.0 - diff / wantedDurationMs.toDouble()
        } else null
        val identity = titleScore * 0.6 + artistScore * 0.4
        val score = if (duration == null) identity else identity * 0.8 + duration * 0.2
        val albumMatch = !wantedAlbum.isNullOrBlank() && normalize(wantedAlbum) == normalize(album)
        return Result(true, score, titleScore, artistScore, duration, if (albumMatch) "same album" else "recording match")
    }

    private fun hasVersionMismatch(wanted: String, candidate: String): Boolean {
        val target = " ${normalize(wanted)} "
        val option = " ${normalize(candidate)} "
        return versionMarkers.any { marker ->
            val token = " ${normalize(marker)} "
            (token in target) != (token in option)
        }
    }

    private fun jaroWinkler(a: String, b: String): Double {
        if (a == b) return 1.0
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val distance = max(a.length, b.length) / 2 - 1
        if (distance < 0) return 0.0
        val aMatches = BooleanArray(a.length)
        val bMatches = BooleanArray(b.length)
        var matches = 0
        for (i in a.indices) {
            for (j in max(0, i - distance) until min(i + distance + 1, b.length)) {
                if (bMatches[j] || a[i] != b[j]) continue
                aMatches[i] = true
                bMatches[j] = true
                matches++
                break
            }
        }
        if (matches == 0) return 0.0
        var transpositions = 0
        var j = 0
        for (i in a.indices) {
            if (!aMatches[i]) continue
            while (!bMatches[j]) j++
            if (a[i] != b[j]) transpositions++
            j++
        }
        val jaro =
            (matches.toDouble() / a.length +
                matches.toDouble() / b.length +
                (matches - transpositions / 2.0) / matches) / 3.0
        val prefix = a.zip(b).takeWhile { (left, right) -> left == right }.size.coerceAtMost(4)
        return jaro + prefix * 0.1 * (1.0 - jaro)
    }

}

object AudioSourceConfig {
    /**
     * The resolution chain. Deliberately does NOT list [AudioSourceType.AMAZON].
     *
     * Amazon serves CENC-protected fragmented MP4 and this fork ships no decryption step, so its
     * resolver can only ever return null. Listing it here would put a guaranteed miss in front of
     * every listener's chain — a wasted step on every track, for a source that cannot play. It
     * belongs here the day a resolver exists, and not before; the account, pool and settings
     * plumbing around it is complete and waiting.
     */
    val DEFAULT_ORDER: List<AudioSourceType> =
        listOf(
            AudioSourceType.MONOCHROME,
            AudioSourceType.TIDAL,
            AudioSourceType.QOBUZ,
            AudioSourceType.QOBUZ_BACKUP,
            AudioSourceType.DEEZER,
            AudioSourceType.APPLE,
            AudioSourceType.JIOSAAVN,
            AudioSourceType.YOUTUBE,
        )

    private val ALWAYS_ENABLED = setOf(AudioSourceType.YOUTUBE)

    private fun parseType(name: String): AudioSourceType? =
        runCatching { AudioSourceType.valueOf(name.trim().uppercase()) }.getOrNull()

    fun parseOrder(rawOrder: String?): List<AudioSourceType> {
        val stored =
            rawOrder
                ?.split(',')
                ?.mapNotNull { parseType(it) }
                ?.distinct()
                .orEmpty()
        if (stored.isEmpty()) return DEFAULT_ORDER

        val missing = DEFAULT_ORDER.filterNot { it in stored }
        if (missing.isEmpty()) return stored

        val merged = mutableListOf<AudioSourceType>()
        var inserted = false
        for (source in stored) {
            if (!inserted && source == AudioSourceType.YOUTUBE) {
                merged.addAll(missing)
                inserted = true
            }
            merged.add(source)
        }

        if (!inserted) merged.addAll(missing)
        return merged
    }

    fun isEnabled(
        source: AudioSourceType,
        enabledSet: Set<String>?,
        default: Boolean,
    ): Boolean {
        if (source in ALWAYS_ENABLED) return true
        val set = enabledSet ?: return default
        return set.any { parseType(it) == source }
    }

    fun resolutionChain(
        rawOrder: String?,
        enabledSet: Set<String>?,
        defaults: Map<AudioSourceType, Boolean>,
    ): List<AudioSourceType> =
        parseOrder(rawOrder).filter { source ->
            isEnabled(source, enabledSet, defaults[source] ?: false)
        }
}

object SongSourceOverride {
    fun parse(raw: String?): Map<String, AudioSourceType> {
        if (raw.isNullOrBlank()) return emptyMap()
        val out = LinkedHashMap<String, AudioSourceType>()
        raw.split(';').forEach { entry ->
            val idx = entry.indexOf('=')
            if (idx <= 0) return@forEach
            val id = entry.substring(0, idx).trim()
            val source =
                runCatching { AudioSourceType.valueOf(entry.substring(idx + 1).trim().uppercase()) }
                    .getOrNull()
            if (id.isNotEmpty() && source != null) out[id] = source
        }
        return out
    }

    fun serialize(map: Map<String, AudioSourceType>): String =
        map.entries.joinToString(";") { "${it.key}=${it.value.name}" }

    fun get(
        raw: String?,
        songId: String,
    ): AudioSourceType? = parse(raw)[songId]

    fun withOverride(
        raw: String?,
        songId: String,
        source: AudioSourceType?,
    ): String {
        val map = LinkedHashMap(parse(raw))
        if (source == null) map.remove(songId) else map[songId] = source
        return serialize(map)
    }
}

object SongSourceQobuzTrackId {
    fun parse(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        val out = LinkedHashMap<String, String>()
        raw.split(';').forEach { entry ->
            val idx = entry.indexOf('=')
            if (idx <= 0) return@forEach
            val id = entry.substring(0, idx).trim()
            val trackId = entry.substring(idx + 1).trim()
            if (id.isNotEmpty() && trackId.isNotEmpty()) out[id] = trackId
        }
        return out
    }

    fun serialize(map: Map<String, String>): String =
        map.entries.joinToString(";") { "${it.key}=${it.value}" }

    fun get(
        raw: String?,
        songId: String,
    ): String? = parse(raw)[songId]

    fun withOverride(
        raw: String?,
        songId: String,
        trackId: String?,
    ): String {
        val map = LinkedHashMap(parse(raw))
        if (trackId == null) map.remove(songId) else map[songId] = trackId
        return serialize(map)
    }
}

object SongSourceQobuzBackupVideoId {
    fun parse(raw: String?): Map<String, String> = SongSourceQobuzTrackId.parse(raw)

    fun serialize(map: Map<String, String>): String = SongSourceQobuzTrackId.serialize(map)

    fun get(
        raw: String?,
        songId: String,
    ): String? = SongSourceQobuzTrackId.get(raw, songId)

    fun withOverride(
        raw: String?,
        songId: String,
        videoId: String?,
    ): String = SongSourceQobuzTrackId.withOverride(raw, songId, videoId)
}
