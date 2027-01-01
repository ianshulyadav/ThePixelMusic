package com.unshoo.pixelmusic.data.service.player

import com.unshoo.pixelmusic.data.model.Curve
import com.unshoo.pixelmusic.data.model.TransitionMode
import com.unshoo.pixelmusic.data.model.TransitionSettings
import kotlin.math.sqrt

data class AutoTrackMetadata(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String? = null,
    val trackNumber: Int = 0,
    val durationMs: Long = 0L,
    val isPodcast: Boolean = false,
)

data class TailHeadAnalysis(
    val outgoingTrailingSilenceMs: Long = 0L,
    val outgoingAbruptEnd: Boolean = false,
    val incomingLeadingSilenceMs: Long = 0L,
)

data class AutoCrossfadePlan(
    val effectiveSettings: TransitionSettings,
    val transitionEndOffsetMs: Long,
    val incomingStartPositionMs: Long,
    val reason: String,
)

/**
 * Pure Kotlin planner for [TransitionMode.AUTO]. Combines lightweight metadata heuristics
 * (spoken content, consecutive album tracks, interludes, duration scaling, and genre mood)
 * with optional edge RMS analysis (trailing/leading silence trimming and abrupt-end detection).
 */
object AutoCrossfadePlanner {
    const val DEFAULT_MAX_DURATION_MS = 10_000L
    const val MIN_OVERLAP_DURATION_MS = 1_200L
    const val MIN_TRACK_DURATION_MS = 20_000L
    const val INTERLUDE_DURATION_MS = 1_500L

    const val RMS_WINDOW_MS = 50L
    const val SILENCE_RMS_THRESHOLD = 0.015f
    const val ABRUPT_END_RMS_THRESHOLD = 0.14f
    const val MIN_OUTGOING_TRIM_MS = 450L
    const val MIN_INCOMING_TRIM_MS = 350L
    const val MAX_OUTGOING_TRIM_MS = 8_000L
    const val MAX_INCOMING_TRIM_MS = 6_000L

    private val PLACEHOLDER_ALBUMS = setOf(
        "unknown",
        "unknown album",
        "youtube",
        "youtube music",
        "spotify",
        "single",
        "singles",
        "downloads",
    )

    private val SPOKEN_KEYWORDS = Regex(
        """\b(podcast|audiobook|interview|speech|lecture|talk show|episode|ep\.?\s*\d+)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val INTERLUDE_KEYWORDS = Regex(
        """\b(interlude|intro|outro|skit|prelude|overture)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val AMBIENT_GENRES = Regex(
        """\b(ambient|chill|lo-?fi|classical|orchestral|acoustic|instrumental|electronic|edm|house|trance|techno|downtempo|drone|synthwave|new age|jazz)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val ENERGETIC_GENRES = Regex(
        """\b(hip[\s-]?hop|rap|trap|drill|rock|metal|punk|hardcore|funk|hyperpop|pop|k-?pop|grime|phonk)\b""",
        RegexOption.IGNORE_CASE,
    )

    private enum class MoodBucket { AMBIENT, ENERGETIC, NEUTRAL }

    fun plan(
        outgoing: AutoTrackMetadata,
        incoming: AutoTrackMetadata,
        analysis: TailHeadAnalysis? = null,
        maxDurationMs: Long = DEFAULT_MAX_DURATION_MS,
    ): AutoCrossfadePlan {
        if (isSpokenTrack(outgoing) || isSpokenTrack(incoming)) {
            return noTransition("spoken_content")
        }

        if ((outgoing.durationMs in 1L until MIN_TRACK_DURATION_MS) ||
            (incoming.durationMs in 1L until MIN_TRACK_DURATION_MS)
        ) {
            return noTransition("short_track")
        }

        if (isConsecutiveAlbumTrack(outgoing, incoming)) {
            return noTransition("consecutive_album_track")
        }

        val cappedMax = maxDurationMs.coerceAtLeast(MIN_OVERLAP_DURATION_MS)

        if (INTERLUDE_KEYWORDS.containsMatchIn(outgoing.title) ||
            INTERLUDE_KEYWORDS.containsMatchIn(incoming.title)
        ) {
            val dur = INTERLUDE_DURATION_MS.coerceAtMost(cappedMax)
            return AutoCrossfadePlan(
                effectiveSettings = TransitionSettings(
                    mode = TransitionMode.OVERLAP,
                    durationMs = dur.toInt(),
                    curveIn = Curve.S_CURVE,
                    curveOut = Curve.S_CURVE,
                ),
                transitionEndOffsetMs = 0L,
                incomingStartPositionMs = sanitizeIncomingTrim(analysis, incoming.durationMs),
                reason = "interlude_transition",
            )
        }

        val refDurationMs = when {
            outgoing.durationMs > 0L && incoming.durationMs > 0L -> minOf(outgoing.durationMs, incoming.durationMs)
            outgoing.durationMs > 0L -> outgoing.durationMs
            incoming.durationMs > 0L -> incoming.durationMs
            else -> 210_000L
        }

        var durationMs = when {
            refDurationMs < 90_000L -> 2_000L
            refDurationMs < 180_000L -> 3_500L
            refDurationMs < 300_000L -> 4_500L
            refDurationMs < 420_000L -> 6_500L
            else -> 8_500L
        }

        val outMood = classifyMood(outgoing.genre)
        val inMood = classifyMood(incoming.genre)
        var curveOut = Curve.S_CURVE
        var curveIn = Curve.S_CURVE
        var reason = "duration_scaled"

        when {
            outMood == MoodBucket.AMBIENT && inMood == MoodBucket.AMBIENT -> {
                durationMs += 1_500L
                reason = "ambient_blend"
            }
            outMood == MoodBucket.AMBIENT || inMood == MoodBucket.AMBIENT -> {
                if (outMood == MoodBucket.NEUTRAL || inMood == MoodBucket.NEUTRAL) {
                    durationMs += 1_000L
                    reason = "smooth_ambient_blend"
                } else {
                    reason = "mixed_mood_blend"
                }
            }
            outMood == MoodBucket.ENERGETIC && inMood == MoodBucket.ENERGETIC -> {
                durationMs -= 1_000L
                curveOut = Curve.EXP
                curveIn = Curve.LOG
                reason = "energetic_tight_blend"
            }
        }

        val outgoingTrimMs = sanitizeOutgoingTrim(analysis, outgoing.durationMs)
        val incomingTrimMs = sanitizeIncomingTrim(analysis, incoming.durationMs)

        if (analysis != null) {
            if (analysis.outgoingAbruptEnd) {
                durationMs += 1_500L
                curveOut = Curve.S_CURVE
                reason = "${reason}_abrupt_end"
            } else if (outgoingTrimMs >= 1_000L) {
                durationMs = minOf(durationMs, 3_500L)
                reason = "${reason}_tail_trimmed"
            }
            if (incomingTrimMs > 0L && !reason.contains("trimmed")) {
                reason = "${reason}_head_trimmed"
            }
        }

        val outgoingAvailableMs = if (outgoing.durationMs > 0L) {
            (outgoing.durationMs - outgoingTrimMs).coerceAtLeast(0L)
        } else {
            Long.MAX_VALUE
        }

        if (outgoingAvailableMs < 2_000L) {
            return noTransition("short_after_trim")
        }

        val safeMax = minOf(cappedMax, (outgoingAvailableMs - 200L).coerceAtLeast(MIN_OVERLAP_DURATION_MS))
        val effectiveDurationMs = durationMs.coerceIn(MIN_OVERLAP_DURATION_MS, safeMax)

        return AutoCrossfadePlan(
            effectiveSettings = TransitionSettings(
                mode = TransitionMode.OVERLAP,
                durationMs = effectiveDurationMs.toInt(),
                curveIn = curveIn,
                curveOut = curveOut,
            ),
            transitionEndOffsetMs = outgoingTrimMs,
            incomingStartPositionMs = incomingTrimMs,
            reason = reason,
        )
    }

    /**
     * Computes leading silence duration from sequential [windowRms] samples (each [windowMs] long).
     * Requires 2 consecutive active windows before stopping so a single click/pop doesn't cut early.
     */
    fun computeLeadingSilenceMs(
        windowRms: FloatArray,
        windowMs: Long = RMS_WINDOW_MS,
        threshold: Float = SILENCE_RMS_THRESHOLD,
    ): Long {
        if (windowRms.isEmpty() || windowMs <= 0L) return 0L
        var consecutiveActive = 0
        for (i in windowRms.indices) {
            if (windowRms[i] >= threshold) {
                consecutiveActive++
                if (consecutiveActive >= 2) {
                    val activeStartIndex = (i - 1).coerceAtLeast(0)
                    return (activeStartIndex * windowMs).coerceAtMost(MAX_INCOMING_TRIM_MS)
                }
            } else {
                consecutiveActive = 0
            }
        }
        return 0L
    }

    /**
     * Computes trailing silence duration from the end of [windowRms] samples (each [windowMs] long).
     */
    fun computeTrailingSilenceMs(
        windowRms: FloatArray,
        windowMs: Long = RMS_WINDOW_MS,
        threshold: Float = SILENCE_RMS_THRESHOLD,
    ): Long {
        if (windowRms.isEmpty() || windowMs <= 0L) return 0L
        var silentWindows = 0
        for (i in windowRms.lastIndex downTo 0) {
            if (windowRms[i] < threshold) {
                silentWindows++
            } else {
                break
            }
        }
        // Only trim if there was actual audio before the trailing silence.
        if (silentWindows >= windowRms.size) return 0L
        return (silentWindows * windowMs).coerceAtMost(MAX_OUTGOING_TRIM_MS)
    }

    /**
     * Returns true when the final active energy right before the end of the track stays loud,
     * indicating an abrupt cut rather than a natural fade-out.
     */
    fun isAbruptEnding(
        windowRms: FloatArray,
        windowMs: Long = RMS_WINDOW_MS,
        silenceThreshold: Float = SILENCE_RMS_THRESHOLD,
        abruptThreshold: Float = ABRUPT_END_RMS_THRESHOLD,
    ): Boolean {
        if (windowRms.isEmpty() || windowMs <= 0L) return false
        var endIndex = windowRms.lastIndex
        var trailingSilent = 0
        while (endIndex >= 0 && windowRms[endIndex] < silenceThreshold) {
            trailingSilent++
            endIndex--
        }
        if (endIndex < 0) return false
        // More than 800ms of trailing silence means the track already ended cleanly.
        if (trailingSilent * windowMs > 800L) return false
        val windowCount = (400L / windowMs).toInt().coerceAtLeast(1)
        val startIndex = (endIndex - windowCount + 1).coerceAtLeast(0)
        var sumSq = 0.0
        var count = 0
        for (i in startIndex..endIndex) {
            val v = windowRms[i].toDouble()
            sumSq += v * v
            count++
        }
        if (count == 0) return false
        return sqrt(sumSq / count).toFloat() >= abruptThreshold
    }

    private fun noTransition(reason: String) = AutoCrossfadePlan(
        effectiveSettings = TransitionSettings(
            mode = TransitionMode.NONE,
            durationMs = 0,
            curveIn = Curve.LINEAR,
            curveOut = Curve.LINEAR,
        ),
        transitionEndOffsetMs = 0L,
        incomingStartPositionMs = 0L,
        reason = reason,
    )

    private fun isSpokenTrack(track: AutoTrackMetadata): Boolean {
        if (track.isPodcast) return true
        if (!track.genre.isNullOrBlank() && SPOKEN_KEYWORDS.containsMatchIn(track.genre)) return true
        return SPOKEN_KEYWORDS.containsMatchIn(track.title)
    }

    private fun isConsecutiveAlbumTrack(outgoing: AutoTrackMetadata, incoming: AutoTrackMetadata): Boolean {
        val outAlbum = outgoing.album.trim().lowercase()
        val inAlbum = incoming.album.trim().lowercase()
        if (outAlbum.isBlank() || outAlbum != inAlbum || outAlbum in PLACEHOLDER_ALBUMS) return false
        return outgoing.trackNumber > 0 && incoming.trackNumber == outgoing.trackNumber + 1
    }

    private fun classifyMood(genre: String?): MoodBucket {
        val clean = genre?.trim().orEmpty()
        if (clean.isBlank()) return MoodBucket.NEUTRAL
        return when {
            AMBIENT_GENRES.containsMatchIn(clean) -> MoodBucket.AMBIENT
            ENERGETIC_GENRES.containsMatchIn(clean) -> MoodBucket.ENERGETIC
            else -> MoodBucket.NEUTRAL
        }
    }

    private fun sanitizeOutgoingTrim(analysis: TailHeadAnalysis?, outgoingDurationMs: Long): Long {
        val raw = analysis?.outgoingTrailingSilenceMs ?: return 0L
        if (raw < MIN_OUTGOING_TRIM_MS) return 0L
        val maxForTrack = if (outgoingDurationMs > 0L) {
            minOf(MAX_OUTGOING_TRIM_MS, outgoingDurationMs / 4L)
        } else {
            MAX_OUTGOING_TRIM_MS
        }
        return raw.coerceIn(0L, maxForTrack)
    }

    private fun sanitizeIncomingTrim(analysis: TailHeadAnalysis?, incomingDurationMs: Long): Long {
        val raw = analysis?.incomingLeadingSilenceMs ?: return 0L
        if (raw < MIN_INCOMING_TRIM_MS) return 0L
        val maxForTrack = if (incomingDurationMs > 0L) {
            minOf(MAX_INCOMING_TRIM_MS, incomingDurationMs / 5L)
        } else {
            MAX_INCOMING_TRIM_MS
        }
        return raw.coerceIn(0L, maxForTrack)
    }
}
