package com.unshoo.pixelmusic.data.network.lyrics

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

/**
 * Client for https://lrc.red (public search + TTML lyrics endpoints).
 *
 * Serves word-synced and line-synced TTML when timings exist and honestly treats
 * `lrc:timing="None"` (or degenerate all-00:00.00) documents as plain lyrics so the
 * player never freezes on fake timestamps.
 */
internal object LrcRedClient {
    const val BASE_URL = "https://lrc.red"
    const val PROVIDER_NAME = "lrc.red"
    const val USER_AGENT = "ThePixelMusic (https://github.com/ianshulyadav/ThePixelMusic)"

    private val ISRC_REGEX = Regex("^[A-Z0-9]{12}$")
    private val PAREN_REGEX = Regex("""\([^)]*\)|\[[^]]*]""")
    private val NON_ALNUM_REGEX = Regex("""[^\p{L}\p{N}]+""")
    private val ARTIST_SPLIT_REGEX = Regex("""(?i)\s*(?:,|&|/|\||;|\bfeat\.?\b|\bft\.?\b|\bfeaturing\b|\bx\b)\s*""")
    private val TOPIC_SUFFIX_REGEX = Regex("""(?i)\s*-\s*topic$""")
    private val VERSION_QUALIFIERS = listOf(
        "live", "remix", "acoustic", "instrumental", "karaoke", "slowed", "sped up", "reverb", "cover",
    )

    private val TIMED_P_REGEX = Regex(
        """<p\b[^>]*\bbegin="([^"]+)"[^>]*>(.*?)</p>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val ANY_P_REGEX = Regex(
        """<p\b[^>]*>(.*?)</p>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val SPAN_REGEX = Regex(
        """<span\b([^>]*)>(.*?)</span>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val BEGIN_ATTR_REGEX = Regex("""\bbegin="([^"]+)"""")
    private val ROLE_ATTR_REGEX = Regex("""\bttm:role="([^"]+)"""")
    private val XML_TAG_REGEX = Regex("""<[^>]+>""")
    private val MARKER_REGEX = Regex("""§§TS\(([^)]+)\)§§""")
    private val TIMING_NONE_REGEX = Regex("""\b(?:lrc|itunes):timing\s*=\s*"none"""", RegexOption.IGNORE_CASE)

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
    }

    @Serializable
    data class SearchResponse(
        val hits: List<LrcRedHit> = emptyList(),
    )

    @Serializable
    data class LrcRedHit(
        val isrc: String = "",
        val title: String = "",
        val artist: String = "",
        val album: String = "",
        val year: Int? = null,
        val duration: Double = 0.0,
    )

    data class ParsedLyrics(
        val syncedLrc: String?,
        val plainText: String?,
    ) {
        fun hasLyrics(): Boolean = !syncedLrc.isNullOrBlank() || !plainText.isNullOrBlank()
    }

    data class FetchResult(
        val hit: LrcRedHit,
        val lyrics: ParsedLyrics,
    ) {
        fun toRecord(): LrcLibResponse = LrcRedClient.toRecord(hit, lyrics.syncedLrc, lyrics.plainText)
    }

    fun searchUrl(query: String): String =
        "$BASE_URL/search.json?q=${URLEncoder.encode(query.trim(), "UTF-8")}"

    /** Validates the ISRC strictly so untrusted responses can never escape `/s/`. */
    fun documentUrl(rawIsrc: String): String? {
        val normalized = rawIsrc.trim().uppercase(Locale.ROOT)
        if (!ISRC_REGEX.matches(normalized)) return null
        return "$BASE_URL/s/$normalized.ttml"
    }

    fun parseSearchHits(body: String): List<LrcRedHit> =
        runCatching { json.decodeFromString<SearchResponse>(body).hits }.getOrDefault(emptyList())

    fun selectBestHit(
        hits: List<LrcRedHit>,
        title: String,
        artist: String?,
        durationMs: Long,
    ): LrcRedHit? {
        val targetFull = normalizeTitle(title)
        val targetBase = normalizeTitle(PAREN_REGEX.replace(title, ""))
        if (targetFull.isBlank() && targetBase.isBlank()) return null
        val targetQualifiers = extractQualifiers(title)
        val queryArtists = splitArtists(artist)

        val candidates = hits.mapNotNull { hit ->
            if (documentUrl(hit.isrc) == null) return@mapNotNull null
            val hitFull = normalizeTitle(hit.title)
            val hitBase = normalizeTitle(PAREN_REGEX.replace(hit.title, ""))
            val exactTitle = hitFull == targetFull && hitFull.isNotBlank()
            val baseTitle = hitBase == targetBase && hitBase.isNotBlank()
            if (!exactTitle && !baseTitle) return@mapNotNull null

            val hitQualifiers = extractQualifiers(hit.title)
            if (targetQualifiers != hitQualifiers) return@mapNotNull null

            if (queryArtists.isNotEmpty() && !artistsMatch(queryArtists, splitArtists(hit.artist))) {
                return@mapNotNull null
            }

            val hitDurationMs = (hit.duration * 1000.0).toLong()
            val durationDeltaMs = if (durationMs > 0L && hitDurationMs > 0L) {
                val tolerance = maxOf(4_000L, durationMs * 3 / 100)
                val delta = abs(durationMs - hitDurationMs)
                if (delta > tolerance) return@mapNotNull null
                delta
            } else {
                0L
            }

            Triple(hit, exactTitle, durationDeltaMs)
        }

        return candidates.minWithOrNull(
            compareByDescending<Triple<LrcRedHit, Boolean, Long>> { it.second }
                .thenBy { it.third }
        )?.first
    }

    fun parseTtmlLyrics(ttml: String): ParsedLyrics {
        if (ttml.isBlank()) return ParsedLyrics(null, null)

        val plainLines = extractPlainLines(ttml)
        val plainText = plainLines.takeIf { it.isNotEmpty() }?.joinToString("\n")

        if (TIMING_NONE_REGEX.containsMatchIn(ttml)) {
            return ParsedLyrics(syncedLrc = null, plainText = plainText)
        }

        val timedLines = mutableListOf<Pair<Long, String>>()
        TIMED_P_REGEX.findAll(ttml).forEach { match ->
            val startMs = parseTimeToMs(match.groupValues[1]) ?: return@forEach
            val lineText = convertTimedInner(match.groupValues[2])
            if (lineText.isBlank()) return@forEach
            timedLines += startMs to "[${formatTimestamp(startMs.toInt())}]$lineText"
        }

        if (timedLines.isEmpty()) {
            return ParsedLyrics(syncedLrc = null, plainText = plainText)
        }

        // Guard against degenerate documents where every line is pinned at 00:00.00.
        val distinctTimes = timedLines.mapTo(HashSet()) { it.first }
        if (timedLines.size >= 2 && distinctTimes.size == 1 && distinctTimes.first() == 0L) {
            return ParsedLyrics(syncedLrc = null, plainText = plainText)
        }

        val syncedLrc = timedLines.sortedBy { it.first }.joinToString("\n") { it.second }
        return ParsedLyrics(syncedLrc = syncedLrc, plainText = plainText)
    }

    fun toRecord(hit: LrcRedHit, syncedLrc: String?, plainText: String?): LrcLibResponse {
        val stableId = -((hit.isrc.trim().uppercase(Locale.ROOT).hashCode() and 0x7FFFFFFF).coerceAtLeast(1))
        return LrcLibResponse(
            id = stableId,
            name = hit.title,
            artistName = hit.artist,
            albumName = hit.album,
            duration = hit.duration,
            plainLyrics = plainText,
            syncedLyrics = syncedLrc,
        )
    }

    fun fetch(
        client: OkHttpClient,
        query: String,
        title: String,
        artist: String?,
        durationMs: Long,
    ): FetchResult? {
        if (query.isBlank() || title.isBlank()) return null
        val searchBody = executeGet(client, searchUrl(query)) ?: return null
        val hits = parseSearchHits(searchBody)
        val best = selectBestHit(hits, title, artist, durationMs) ?: return null
        val ttmlUrl = documentUrl(best.isrc) ?: return null
        val ttml = executeGet(client, ttmlUrl) ?: return null
        val parsed = parseTtmlLyrics(ttml)
        if (!parsed.hasLyrics()) return null
        return FetchResult(best, parsed)
    }

    private fun executeGet(client: OkHttpClient, url: String): String? {
        val request = Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", USER_AGENT)
            .build()
        return client.newCall(request).execute().use { response ->
            if (response.isSuccessful) response.body.string() else null
        }
    }

    private fun convertTimedInner(rawInner: String): String {
        val replaced = SPAN_REGEX.replace(rawInner) { spanMatch ->
            val attrs = spanMatch.groupValues[1]
            val role = ROLE_ATTR_REGEX.find(attrs)?.groupValues?.getOrNull(1)?.lowercase(Locale.ROOT)
            if (role == "x-roman") return@replace ""
            val wordStartMs = BEGIN_ATTR_REGEX.find(attrs)?.groupValues?.getOrNull(1)?.let(::parseTimeToMs)
            val text = decodeXmlEntities(spanMatch.groupValues[2])
            if (wordStartMs == null) text else "§§TS(${formatTimestamp(wordStartMs.toInt())})§§$text"
        }
        val stripped = decodeXmlEntities(XML_TAG_REGEX.replace(replaced, ""))
        return MARKER_REGEX.replace(stripped, "<$1>").trim()
    }

    private fun extractPlainLines(ttml: String): List<String> = buildList {
        ANY_P_REGEX.findAll(ttml).forEach { match ->
            val withoutRoman = SPAN_REGEX.replace(match.groupValues[1]) { spanMatch ->
                val attrs = spanMatch.groupValues[1]
                val role = ROLE_ATTR_REGEX.find(attrs)?.groupValues?.getOrNull(1)?.lowercase(Locale.ROOT)
                if (role == "x-roman") "" else spanMatch.groupValues[2]
            }
            val cleaned = decodeXmlEntities(XML_TAG_REGEX.replace(withoutRoman, "")).trim()
            if (cleaned.isNotEmpty() && cleaned != ".") {
                add(cleaned)
            }
        }
    }

    private fun parseTimeToMs(value: String): Long? {
        val raw = value.trim()
        if (raw.isEmpty()) return null
        if (raw.endsWith("s", ignoreCase = true)) {
            val seconds = raw.dropLast(1).toDoubleOrNull() ?: return null
            return (seconds * 1000.0).toLong()
        }
        val parts = raw.split(":")
        val secondsPart = parts.lastOrNull()?.toDoubleOrNull() ?: return null
        return when (parts.size) {
            3 -> {
                val hours = parts[0].toLongOrNull() ?: return null
                val minutes = parts[1].toLongOrNull() ?: return null
                (hours * 3_600_000L) + (minutes * 60_000L) + (secondsPart * 1000.0).toLong()
            }
            2 -> {
                val minutes = parts[0].toLongOrNull() ?: return null
                (minutes * 60_000L) + (secondsPart * 1000.0).toLong()
            }
            1 -> (secondsPart * 1000.0).toLong()
            else -> null
        }
    }

    private fun formatTimestamp(timeMs: Int): String {
        val safe = timeMs.coerceAtLeast(0)
        val minutes = safe / 60_000
        val seconds = (safe % 60_000) / 1_000
        val hundredths = (safe % 1_000) / 10
        return String.format(Locale.US, "%02d:%02d.%02d", minutes, seconds, hundredths)
    }

    private fun decodeXmlEntities(value: String): String = value
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&#39;", "'")

    private fun normalizeTitle(value: String): String {
        val decomposed = Normalizer.normalize(value, Normalizer.Form.NFKD)
        val stripped = decomposed.replace(Regex("\\p{M}+"), "")
        return NON_ALNUM_REGEX.replace(stripped.lowercase(Locale.ROOT), " ").trim()
    }

    private fun extractQualifiers(title: String): Set<String> {
        val lower = title.lowercase(Locale.ROOT)
        return VERSION_QUALIFIERS.filterTo(HashSet()) { qualifier ->
            Regex("""\b${Regex.escape(qualifier)}\b""").containsMatchIn(lower)
        }
    }

    private fun splitArtists(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return ARTIST_SPLIT_REGEX.split(TOPIC_SUFFIX_REGEX.replace(raw.trim(), ""))
            .map(::normalizeTitle)
            .filter { it.isNotBlank() && it != "unknown" && it != "unknown artist" && it != "various artists" }
            .distinct()
    }

    private fun artistsMatch(queryArtists: List<String>, hitArtists: List<String>): Boolean {
        if (hitArtists.isEmpty()) return false
        return queryArtists.any { q ->
            hitArtists.any { h ->
                q == h || (q.length >= 3 && h.contains(q)) || (h.length >= 3 && q.contains(h))
            }
        }
    }
}
