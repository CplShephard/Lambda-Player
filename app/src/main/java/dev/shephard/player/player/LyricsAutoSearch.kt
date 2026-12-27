package dev.shephard.player.player

import dev.shephard.player.data.AudioTrack
import kotlin.math.abs

/**
 * How lyrics are chosen automatically when a track starts (or when the lyrics button is first pressed).
 * A lyrics result the user picked manually always wins over every mode.
 */
enum class LyricsAutoSearchMode(val value: String) {
    /** Automatic online search is disabled: saved -> embedded -> .lrc file, as before. */
    OFF("off"),

    /** Embedded lyrics in the file are preferred. Online search runs only when none are embedded. */
    EMBEDDED_FIRST("embedded_first"),

    /** Online candidates are scored and the best match is applied ("En uygun"). */
    BEST_MATCH("best_match"),

    /** The first time lyrics are opened for a track, go straight to the online results screen. */
    ONLINE_FIRST("online_first");

    companion object {
        fun fromValueOrDefault(value: String?): LyricsAutoSearchMode =
            entries.firstOrNull { it.value == value } ?: OFF
    }
}

/** Minimum score a candidate needs before it is applied automatically. */
internal const val MIN_AUTO_LYRICS_SCORE = 5.0

/** Case-, accent-, and punctuation-insensitive key; "Beyoncé" and "Beyonce" compare equal. */
internal fun normalizeForLyricsMatch(text: String): String =
    java.text.Normalizer.normalize(text.lowercase(), java.text.Normalizer.Form.NFD)
        .filter { it.isLetterOrDigit() }

private val trailingBracketedVersionTag = Regex(
    """\s*[\(\[（【「『][^)\]）】」』]*(?:\b(?:live|remaster(?:ed)?|remix|radio\s+edit|single\s+version|album\s+version|acoustic(?:\s+version)?|instrumental(?:\s+version)?|karaoke|clean|explicit|demo|official(?:\s+(?:audio|video|music\s+video|mv))?|music\s+video|extended\s+(?:mix|version))\b|现场|伴奏|纯音乐|官方(?:版|音频|视频|MV)|完整版|翻唱|加速版|慢速版)[^)\]）】」』]*[\)\]）】」』]\s*$""",
    RegexOption.IGNORE_CASE,
)
private val trailingDashVersionTag = Regex(
    """\s*[-–—]\s*(?:\d{4}\s+)?(?:remaster(?:ed)?(?:\s+\d{4})?|live(?:\s+(?:version|at\s+.+))?|radio\s+edit|(?:single|album)\s+version|acoustic(?:\s+version)?|instrumental(?:\s+version)?|karaoke|clean(?:\s+version)?|explicit|demo(?:\s+version)?|remix(?:\s+version)?|extended\s+(?:mix|version)|official\s+(?:audio|video|music\s+video)|music\s+video)\s*$""",
    RegexOption.IGNORE_CASE,
)

/**
 * Removes only known release/version labels, not arbitrary bracketed text or everything after a dash.
 * Collapsing arbitrary title suffixes (for example, "Title - Other Title") caused unrelated songs
 * by the same artist to look like exact matches.
 */
internal fun stripTitleDecorations(title: String): String {
    var cleaned = title.trim()
    while (cleaned.isNotEmpty()) {
        val withoutBracketTag = trailingBracketedVersionTag.replace(cleaned, "").trim()
        val withoutDashTag = trailingDashVersionTag.replace(withoutBracketTag, "").trim()
        if (withoutDashTag == cleaned) break
        cleaned = withoutDashTag
    }
    return cleaned.ifEmpty { title.trim() }
}

private fun usableLyricsName(value: String): String? {
    val normalized = normalizeForLyricsMatch(value.trim())
    return normalized.takeIf {
        it.length >= 2 && it !in setOf(
            "unknown", "unknownartist", "unknowntitle", "unknowntrack", "variousartists", "none", "untitled",
        )
    }
}

/**
 * Scores an online lyrics candidate against the local track.
 *  - Exact normalized title and artist are required before scoring.
 *  - When the local duration is known, a candidate duration within 10 s is also required.
 *  - Duration closeness: within 2 s: +4, 5 s: +2, 10 s: +0.5.
 *  - Synced (timestamped) lyrics: +2; artist match: +3; exact title: +2.
 *
 * Duration, timing quality, and a partial title match alone can never attach another song's lyrics.
 * Returns null when metadata does not match or the candidate does not reach [MIN_AUTO_LYRICS_SCORE].
 */
internal fun scoreLyricsCandidate(candidate: LyricsSearchResult, track: AudioTrack): Double? {
    if (candidate.instrumental || candidate.rawLyrics.isBlank()) return null

    val trackTitle = usableLyricsName(stripTitleDecorations(track.title)) ?: return null
    val candidateTitle = usableLyricsName(stripTitleDecorations(candidate.title)) ?: return null
    if (trackTitle != candidateTitle) return null

    // If the local track has no reliable artist tag, metadata cannot distinguish same-titled songs.
    val trackArtist = usableLyricsName(track.artist) ?: return null
    val candidateArtist = usableLyricsName(candidate.artist) ?: return null
    if (trackArtist != candidateArtist) return null

    var score = 0.0
    if (track.durationMs > 0L) {
        val candidateDuration = candidate.durationSeconds ?: return null
        val diff = abs(candidateDuration - track.durationMs / 1000.0)
        if (diff > 10.0) return null
        score += when {
            diff <= 2.0 -> 4.0
            diff <= 5.0 -> 2.0
            else -> 0.5
        }
    }

    if (!candidate.syncedLyrics.isNullOrBlank()) {
        score += 2.0
        // Prefer actual word-tagged timing when otherwise similarly matched.
        if (Regex("<\\d{1,3}:\\d{2}[.:]\\d{1,3}>").containsMatchIn(candidate.syncedLyrics)) score += 1.5
    }

    score += 3.0 // title and artist metadata have already passed the identity checks above.
    score += 2.0
    return score.takeIf { it >= MIN_AUTO_LYRICS_SCORE }
}

/** Returns the highest-scoring acceptable candidate, or null when none is good enough. */
internal fun pickBestLyricsCandidate(candidates: List<LyricsSearchResult>, track: AudioTrack): LyricsSearchResult? =
    candidates
        .mapNotNull { candidate -> scoreLyricsCandidate(candidate, track)?.let { candidate to it } }
        .maxByOrNull { it.second }
        ?.first
