package com.eratv.shield.data.stremio

import com.eratv.shield.model.AnimeAudioPreference
import com.eratv.shield.model.PreferredQuality

data class RawStremioStream(
    val url: String?,
    val name: String = "",
    val title: String = "",
    val description: String = "",
    val requestHeaders: Map<String, String> = emptyMap(),
    val notWebReady: Boolean = false
)

data class ResolvedStream(
    val url: String,
    val label: String,
    val qualityLabel: String,
    val isCached: Boolean,
    val requestHeaders: Map<String, String> = emptyMap()
)

/**
 * Filters and ranks streams returned by a Stremio addon configured with TorBox.
 * Prioritizes direct HTTPS cached/instant TorBox streams matching quality & language preferences.
 */
object StreamSelector {

    private val cachedMarkers = listOf("tb+", "⚡", "instant", "cached", "your media", "[tb+]")
    private val uncachedMarkers = listOf("tb download", "uncached", "⏳", "download only", "queued")

    private val dualAudioMarkers = listOf("dual audio", "dual-audio", "dualaudio", "multi-audio", "multi audio")
    private val englishMarkers = listOf("🇬🇧", "🇺🇸", "english", " eng ", "[eng]", "(eng)", "eng dub", "english dub")
    private val japaneseMarkers = listOf("🇯🇵", "japanese", " jpn ", " jap ", "subbed", "eng sub")

    // Non-English dubs we want to avoid unless explicitly Dual Audio / English
    private val otherForeignMarkers = listOf(
        "🇫🇷", "french", "truefrench", "vff", "vfq", "vostfr", " vf ",
        "🇪🇸", "spanish", "castellano", "latino", "español",
        "🇮🇹", "italian", " ita ",
        "🇩🇪", "german", "deutsch",
        "🇷🇺", "russian",
        "🇵🇹", "🇧🇷", "portuguese", "dublado",
        "🇵🇱", "polish", "lektor",
        "🇹🇷", "turkish",
        "🇮🇳", "hindi",
        "🇨🇳", "mandarin",
        "🇰🇷", "korean"
    )

    fun rankStreams(
        rawStreams: List<RawStremioStream>,
        preferredQuality: PreferredQuality,
        isAnime: Boolean = false,
        animeAudioPreference: AnimeAudioPreference = AnimeAudioPreference.JAPANESE_SUB
    ): List<ResolvedStream> {
        return rawStreams
            .filter { stream ->
                val u = stream.url?.trim().orEmpty()
                u.startsWith("http://", ignoreCase = true) || u.startsWith("https://", ignoreCase = true)
            }
            .map { stream ->
                val combined = " ${stream.name} ${stream.title} ${stream.description} ".lowercase()
                val height = detectResolutionHeight(combined)
                val cached = isCachedStream(combined)
                val uncached = isUncachedStream(combined)
                val isDual = dualAudioMarkers.any { combined.contains(it) }
                val hasEnglish = isDual || englishMarkers.any { combined.contains(it) }
                val hasJapanese = isDual || japaneseMarkers.any { combined.contains(it) }
                val hasOtherForeign = otherForeignMarkers.any { combined.contains(it) }

                val score = computeScore(
                    height = height,
                    isCached = cached,
                    isUncached = uncached,
                    isAnime = isAnime,
                    animeAudioPreference = animeAudioPreference,
                    isDual = isDual,
                    hasEnglish = hasEnglish,
                    hasJapanese = hasJapanese,
                    hasOtherForeign = hasOtherForeign,
                    notWebReady = stream.notWebReady,
                    preferred = preferredQuality
                )

                val resolved = ResolvedStream(
                    url = stream.url!!.trim(),
                    label = buildDisplayLabel(stream),
                    qualityLabel = heightToLabel(height),
                    isCached = cached || !uncached,
                    requestHeaders = stream.requestHeaders
                )
                score to resolved
            }
            .sortedByDescending { it.first }
            .map { it.second }
    }

    internal fun detectResolutionHeight(text: String): Int = when {
        text.contains("2160p") || text.contains("4k") || text.contains("uhd") -> 2160
        text.contains("1080p") || text.contains("fhd") -> 1080
        text.contains("720p") -> 720
        text.contains("480p") || text.contains("dvd") -> 480
        else -> 720
    }

    private fun isCachedStream(lowerText: String): Boolean =
        cachedMarkers.any { lowerText.contains(it) }

    private fun isUncachedStream(lowerText: String): Boolean =
        uncachedMarkers.any { lowerText.contains(it) }

    private fun computeScore(
        height: Int,
        isCached: Boolean,
        isUncached: Boolean,
        isAnime: Boolean,
        animeAudioPreference: AnimeAudioPreference,
        isDual: Boolean,
        hasEnglish: Boolean,
        hasJapanese: Boolean,
        hasOtherForeign: Boolean,
        notWebReady: Boolean,
        preferred: PreferredQuality
    ): Int {
        var score = 0
        if (isCached) score += 500
        if (isUncached) score -= 400
        if (notWebReady) score -= 50

        // Always penalize French/Spanish/Italian/etc.-only releases
        if (hasOtherForeign && !hasEnglish) {
            score -= 1200
        }

        if (isAnime) {
            // Dual-audio is ideal for anime because you can switch JP/EN live in-player
            if (isDual) score += 450
            when (animeAudioPreference) {
                AnimeAudioPreference.JAPANESE_SUB -> {
                    if (hasJapanese) score += 320
                    if (hasEnglish && !isDual) score += 120
                }
                AnimeAudioPreference.ENGLISH_DUB -> {
                    if (hasEnglish) score += 350
                    if (hasJapanese && !hasEnglish) score -= 150
                }
            }
        } else {
            if (hasEnglish) score += 350
            if (hasJapanese && !hasEnglish) score -= 900
        }

        score += when (preferred) {
            PreferredQuality.AUTO -> when (height) {
                2160 -> 140
                1080 -> 150
                720 -> 120
                else -> 80
            }
            PreferredQuality.UHD_4K -> when (height) {
                2160 -> 200
                1080 -> 140
                720 -> 90
                else -> 50
            }
            PreferredQuality.FHD_1080 -> when (height) {
                1080 -> 200
                720 -> 130
                2160 -> 110
                else -> 60
            }
            PreferredQuality.HD_720 -> when (height) {
                720 -> 200
                1080 -> 130
                480 -> 90
                else -> 50
            }
        }
        return score
    }

    private fun heightToLabel(height: Int): String = when (height) {
        2160 -> "4K"
        1080 -> "1080p"
        720 -> "720p"
        else -> "SD"
    }

    private fun buildDisplayLabel(stream: RawStremioStream): String {
        val primary = stream.name.ifBlank { stream.title }.lineSequence().firstOrNull().orEmpty().trim()
        return primary.ifBlank { "TorBox Stream" }
    }
}
