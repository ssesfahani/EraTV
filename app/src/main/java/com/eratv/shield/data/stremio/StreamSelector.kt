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
 *
 * Key Torrentio/Stremio conventions handled:
 * - Clean native English releases (RARBG, 1337x, YTS, EZTV) typically have NO language flag emoji.
 * - Foreign trackers (Rutracker, Rutor, Torrent9, ilCorSaRoNeRo, etc.) often list 🇬🇧 alongside
 *   🇷🇺/🇫🇷/🇮🇹/🇪🇸 while placing foreign dubs as default audio tracks, so they are heavily penalized.
 * - Anime channels boost Dual Audio (🇬🇧/🇯🇵) so you can toggle Japanese/English live in-player.
 */
object StreamSelector {

    private val cachedMarkers = listOf("tb+", "⚡", "instant", "cached", "your media", "[tb+]")
    private val uncachedMarkers = listOf("tb download", "uncached", "⏳", "download only", "queued")

    private val dualAudioMarkers = listOf("dual audio", "dual-audio", "dualaudio")
    private val englishMarkers = listOf("🇬🇧", "🇺🇸", "english", " eng ", "[eng]", "(eng)", "eng dub", "english dub")
    private val japaneseMarkers = listOf("🇯🇵", "japanese", " jpn ", " jap ", "subbed", "eng sub")

    private val foreignTrackers = listOf(
        "rutracker", "rutor", "kinozal", "nnmclub", "torrent9", "yggtorrent",
        "ilcorsaronero", "mejortorrent", "comando", "bludv", "wolfmax4k", "cinecalidad"
    )

    private val otherForeignMarkers = listOf(
        "🇫🇷", "french", "truefrench", "vff", "vfq", "vf2", "vostfr", " vf ",
        "🇪🇸", "🇲🇽", "spanish", "castellano", "latino", "español", " esp ", " spa ", " lat ", "vose", "sub esp",
        "🇮🇹", "italian", " ita ", "sub ita",
        "🇩🇪", "german", "deutsch", " ger ",
        "🇷🇺", "🇺🇦", "russian", " mvo", " dvo", " avo",
        "🇵🇹", "🇧🇷", "portuguese", "dublado", "pt-br", "ptbr",
        "🇵🇱", "polish", "lektor",
        "🇹🇷", "turkish",
        "🇮🇳", "hindi",
        "🇸🇦", "arabic",
        "🇨🇳", "mandarin",
        "🇰🇷", "korean"
    )

    private val cyrillicRegex = Regex("""[\u0400-\u04FF]""")
    private val sizeGbRegex = Regex("""(\d+(?:\.\d+)?)\s*gb""", RegexOption.IGNORE_CASE)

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
                val rawCombined = " ${stream.name} ${stream.title} ${stream.description} "
                val combined = rawCombined.lowercase()
                val height = detectResolutionHeight(combined)
                val cached = isCachedStream(combined)
                val uncached = isUncachedStream(combined)
                val isDual = dualAudioMarkers.any { combined.contains(it) }
                val hasEnglishTag = isDual || englishMarkers.any { combined.contains(it) }
                val hasJapaneseTag = isDual || japaneseMarkers.any { combined.contains(it) }
                val hasForeignTracker = foreignTrackers.any { combined.contains(it) }
                val hasCyrillic = cyrillicRegex.containsMatchIn(rawCombined)
                val hasOtherForeign = otherForeignMarkers.any { combined.contains(it) }
                val sizeGb = parseSizeGb(combined)

                val score = computeScore(
                    height = height,
                    isCached = cached,
                    isUncached = uncached,
                    isAnime = isAnime,
                    animeAudioPreference = animeAudioPreference,
                    isDual = isDual,
                    hasEnglishTag = hasEnglishTag,
                    hasJapaneseTag = hasJapaneseTag,
                    hasForeignTracker = hasForeignTracker,
                    hasCyrillic = hasCyrillic,
                    hasOtherForeign = hasOtherForeign,
                    sizeGb = sizeGb,
                    notWebReady = stream.notWebReady,
                    preferred = preferredQuality
                )

                val resolved = ResolvedStream(
                    url = stream.url!!.trim(),
                    label = buildDisplayLabel(stream),
                    qualityLabel = heightToLabel(height),
                    isCached = cached && !uncached,
                    requestHeaders = stream.requestHeaders
                )
                Triple(score, uncached, resolved)
            }
            .let { scored ->
                // Drop uncached "[TB download]" placeholder streams whenever any non-uncached stream exists
                // so Next Source never hits TorBox's 10-second green "downloading" video.
                val playable = scored.filterNot { it.second }
                if (playable.isNotEmpty()) playable else scored
            }
            .sortedByDescending { it.first }
            .map { it.third }
    }

    internal fun detectResolutionHeight(text: String): Int = when {
        text.contains("4320p") || text.contains("8k") -> 4320
        text.contains("2160p") || text.contains("4k") || text.contains("uhd") -> 2160
        text.contains("1080p") || text.contains("fhd") -> 1080
        text.contains("720p") -> 720
        text.contains("480p") || text.contains("dvd") -> 480
        else -> 720
    }

    private fun parseSizeGb(lowerText: String): Double? =
        sizeGbRegex.find(lowerText)?.groupValues?.get(1)?.toDoubleOrNull()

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
        hasEnglishTag: Boolean,
        hasJapaneseTag: Boolean,
        hasForeignTracker: Boolean,
        hasCyrillic: Boolean,
        hasOtherForeign: Boolean,
        sizeGb: Double?,
        notWebReady: Boolean,
        preferred: PreferredQuality
    ): Int {
        var score = 0
        if (isCached) score += 500
        if (isUncached) score -= 400
        if (notWebReady) score -= 50

        // Penalize foreign-language trackers & Cyrillic titles even if they also mention English,
        // because they almost always default to Russian/French/Italian/Spanish dubs as Track 1.
        if (hasForeignTracker || hasCyrillic) {
            score -= 1200
        }

        // Penalize massive >35 GB remuxes & 8K AI upscales so live TV channel surfing stays fast.
        if (sizeGb != null && sizeGb > 35.0) {
            score -= 150
        }
        if (height >= 4320) {
            score -= 200
        }

        if (isAnime) {
            if (hasOtherForeign && !hasEnglishTag) {
                score -= 1200
            } else if (hasOtherForeign) {
                score -= 300
            }

            if (isDual) score += 450
            when (animeAudioPreference) {
                AnimeAudioPreference.JAPANESE_SUB -> {
                    if (hasJapaneseTag) score += 320
                    if (hasEnglishTag && !isDual) score += 120
                }
                AnimeAudioPreference.ENGLISH_DUB -> {
                    if (hasEnglishTag) score += 350
                    if (hasJapaneseTag && !hasEnglishTag) score -= 150
                }
            }
        } else {
            val isCleanNativeEnglish = !hasOtherForeign && !hasForeignTracker && !hasCyrillic && !hasJapaneseTag
            if (isCleanNativeEnglish) {
                // Standard English releases (RARBG, 1337x, YTS, EZTV) carry no foreign flags.
                score += 600
            } else if (hasOtherForeign && !hasEnglishTag) {
                score -= 1400
            } else if (hasOtherForeign) {
                // Multi-language pack with foreign dubs (e.g. EN/FR/ES/DE or RU/EN): usable fallback,
                // but always ranked well below clean native English releases.
                score -= 350
            }
            if (hasJapaneseTag && !hasEnglishTag) {
                score -= 900
            }
        }

        score += when (preferred) {
            PreferredQuality.AUTO -> when (height) {
                2160 -> 140
                1080 -> 160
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

    private fun heightToLabel(height: Int): String = when {
        height >= 4320 -> "8K"
        height == 2160 -> "4K"
        height == 1080 -> "1080p"
        height == 720 -> "720p"
        else -> "SD"
    }

    private fun buildDisplayLabel(stream: RawStremioStream): String {
        val primary = stream.name.ifBlank { stream.title }.lineSequence().firstOrNull().orEmpty().trim()
        return primary.ifBlank { "TorBox Stream" }
    }
}
