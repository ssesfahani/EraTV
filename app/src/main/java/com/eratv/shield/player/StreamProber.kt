package com.eratv.shield.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.MetadataRetriever
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.TrackGroupArray
import com.eratv.shield.data.stremio.ResolvedStream
import com.eratv.shield.model.AnimeAudioPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class StreamProbeResult(
    val stream: ResolvedStream,
    val resolvedUrl: String,
    val contentLengthBytes: Long?,
    val audioLanguages: Set<String>,
    val subtitleLanguages: Set<String>,
    val hasVideoTrack: Boolean,
    val isPlaceholder: Boolean,
    val probeSucceeded: Boolean
)

/**
 * Probes explicitly cached TorBox streams sequentially with early exit:
 * - Only probes streams marked cached (`TB+` / `⚡`) so uncached downloads are never triggered.
 * - Probes one stream at a time (up to [MAX_SEQUENTIAL_PROBES]) and stops immediately on the
 *   first verified language match — resulting in zero extra TorBox calls on ~90% of shows.
 * - Reuses the resolved CDN URL from the probe so ExoPlayer doesn't re-resolve it on TorBox.
 */
@OptIn(UnstableApi::class)
class StreamProber(
    private val httpClient: OkHttpClient
) {
    companion object {
        private const val MAX_SEQUENTIAL_PROBES = 4
        private const val PROBE_TIMEOUT_MS = 2_800L
        private const val MIN_REAL_VIDEO_BYTES = 8_000_000L // 8 MB (placeholder videos are ~1-3 MB)
    }

    private val probeCache = ConcurrentHashMap<String, List<ResolvedStream>>()

    suspend fun probeAndRank(
        cacheKey: String,
        candidates: List<ResolvedStream>,
        expectedDurationMs: Long,
        isAnime: Boolean,
        animeAudioPreference: AnimeAudioPreference
    ): List<ResolvedStream> {
        if (candidates.size <= 1) return candidates
        probeCache[cacheKey]?.let { return it }

        val probedResults = mutableListOf<Pair<Int, StreamProbeResult>>()
        val probedOriginals = HashSet<String>()

        var probesDone = 0
        var earlyWinner: StreamProbeResult? = null

        withContext(Dispatchers.IO) {
            for ((idx, stream) in candidates.withIndex()) {
                if (probesDone >= MAX_SEQUENTIAL_PROBES) break
                // Only probe explicitly cached TorBox streams to avoid triggering downloads.
                if (!stream.isCached) continue

                probesDone++
                probedOriginals += stream.url
                val result = probeSingleStream(stream, expectedDurationMs)
                val score = scoreProbeResult(result, idx, isAnime, animeAudioPreference)
                probedResults += score to result

                if (isGoodEnoughMatch(result, isAnime, animeAudioPreference)) {
                    earlyWinner = result
                    break
                }
            }
        }

        val unprobed = candidates.filterNot { it.url in probedOriginals }

        val finalOrder: List<ResolvedStream> = if (earlyWinner != null) {
            val winner = earlyWinner!!
            val winnerStream = decorateStream(winner)
            val otherProbed = probedResults
                .filter { it.second.stream.url != winner.stream.url }
                .sortedByDescending { it.first }
                .map { decorateStream(it.second) }
            // Winner first, then unprobed candidates (so Next Source still works), then rejected probed ones last
            listOf(winnerStream) + unprobed + otherProbed
        } else {
            val goodProbed = probedResults
                .filter { it.first > -1_000 }
                .sortedByDescending { it.first }
                .map { decorateStream(it.second) }
            val badProbed = probedResults
                .filter { it.first <= -1_000 }
                .sortedByDescending { it.first }
                .map { decorateStream(it.second) }
            goodProbed + unprobed + badProbed
        }

        probeCache[cacheKey] = finalOrder
        return finalOrder
    }

    private fun isGoodEnoughMatch(
        result: StreamProbeResult,
        isAnime: Boolean,
        animeAudioPreference: AnimeAudioPreference
    ): Boolean {
        if (result.isPlaceholder || !result.hasVideoTrack || !result.probeSucceeded) return false
        val hasEnAudio = "en" in result.audioLanguages
        val hasJaAudio = "ja" in result.audioLanguages
        val hasEnSub = "en" in result.subtitleLanguages
        val untaggedAudio = result.audioLanguages.isEmpty()

        return if (isAnime) {
            when (animeAudioPreference) {
                AnimeAudioPreference.JAPANESE_SUB ->
                    (hasJaAudio && hasEnSub) || (hasJaAudio && hasEnAudio) || hasEnAudio
                AnimeAudioPreference.ENGLISH_DUB ->
                    hasEnAudio
            }
        } else {
            hasEnAudio || untaggedAudio
        }
    }

    private fun decorateStream(result: StreamProbeResult): ResolvedStream {
        val tag = buildProbedTag(result)
        val newLabel = if (tag != null) "${result.stream.label} · $tag" else result.stream.label
        // Reuse the resolved CDN URL when probing succeeded so TorBox isn't hit a second time.
        val bestUrl = if (result.probeSucceeded && !result.isPlaceholder) {
            result.resolvedUrl
        } else {
            result.stream.url
        }
        return result.stream.copy(url = bestUrl, label = newLabel)
    }

    private suspend fun probeSingleStream(
        stream: ResolvedStream,
        expectedDurationMs: Long
    ): StreamProbeResult = withTimeoutOrNull(PROBE_TIMEOUT_MS) {
        // 1. Fast HTTP HEAD check for redirects + Content-Length placeholder detection
        val headReqBuilder = Request.Builder()
            .url(stream.url)
            .head()
            .header("User-Agent", "EraTV/1.0 (NVIDIA Shield TV)")
        stream.requestHeaders.forEach { (k, v) -> headReqBuilder.header(k, v) }

        var finalUrl = stream.url
        var contentLength: Long? = null

        runCatching {
            httpClient.newCall(headReqBuilder.build()).execute().use { resp ->
                if (resp.isSuccessful) {
                    finalUrl = resp.request.url.toString()
                    val len = resp.header("Content-Length")?.toLongOrNull()
                    if (len != null && len > 0L) {
                        contentLength = len
                    }
                }
            }
        }

        val isTinyPlaceholder = expectedDurationMs > 5 * 60_000L &&
            contentLength != null &&
            contentLength!! < MIN_REAL_VIDEO_BYTES

        if (isTinyPlaceholder) {
            return@withTimeoutOrNull StreamProbeResult(
                stream = stream,
                resolvedUrl = finalUrl,
                contentLengthBytes = contentLength,
                audioLanguages = emptySet(),
                subtitleLanguages = emptySet(),
                hasVideoTrack = false,
                isPlaceholder = true,
                probeSucceeded = true
            )
        }

        // 2. Media3 container header inspection (reads only header bytes via HTTP Range requests)
        val dsFactory = OkHttpDataSource.Factory(httpClient)
            .setUserAgent("EraTV/1.0 (NVIDIA Shield TV)")
        if (stream.requestHeaders.isNotEmpty()) {
            dsFactory.setDefaultRequestProperties(stream.requestHeaders)
        }
        val mediaSourceFactory = DefaultMediaSourceFactory(dsFactory)

        val trackGroups: TrackGroupArray? = runCatching {
            val future = MetadataRetriever.retrieveMetadata(
                mediaSourceFactory,
                MediaItem.fromUri(finalUrl)
            )
            future.get(2_200L, TimeUnit.MILLISECONDS)
        }.getOrNull()

        if (trackGroups == null) {
            return@withTimeoutOrNull StreamProbeResult(
                stream = stream,
                resolvedUrl = finalUrl,
                contentLengthBytes = contentLength,
                audioLanguages = emptySet(),
                subtitleLanguages = emptySet(),
                hasVideoTrack = true,
                isPlaceholder = false,
                probeSucceeded = false
            )
        }

        val audioLangs = mutableSetOf<String>()
        val subLangs = mutableSetOf<String>()
        var hasVideo = false

        for (i in 0 until trackGroups.length) {
            val group = trackGroups[i]
            when (group.type) {
                C.TRACK_TYPE_VIDEO -> hasVideo = true
                C.TRACK_TYPE_AUDIO -> {
                    for (t in 0 until group.length) {
                        normalizeLang(group.getFormat(t).language)?.let { audioLangs += it }
                    }
                }
                C.TRACK_TYPE_TEXT -> {
                    for (t in 0 until group.length) {
                        normalizeLang(group.getFormat(t).language)?.let { subLangs += it }
                    }
                }
            }
        }

        StreamProbeResult(
            stream = stream,
            resolvedUrl = finalUrl,
            contentLengthBytes = contentLength,
            audioLanguages = audioLangs,
            subtitleLanguages = subLangs,
            hasVideoTrack = hasVideo,
            isPlaceholder = false,
            probeSucceeded = true
        )
    } ?: StreamProbeResult(
        stream = stream,
        resolvedUrl = stream.url,
        contentLengthBytes = null,
        audioLanguages = emptySet(),
        subtitleLanguages = emptySet(),
        hasVideoTrack = true,
        isPlaceholder = false,
        probeSucceeded = false
    )

    private fun scoreProbeResult(
        result: StreamProbeResult,
        originalRank: Int,
        isAnime: Boolean,
        animeAudioPreference: AnimeAudioPreference
    ): Int {
        var score = (MAX_SEQUENTIAL_PROBES - originalRank).coerceAtLeast(0) * 15

        if (result.isPlaceholder) return -5_000
        if (!result.probeSucceeded) return score - 100
        if (!result.hasVideoTrack) return -4_000

        val hasEnAudio = "en" in result.audioLanguages
        val hasJaAudio = "ja" in result.audioLanguages
        val hasEnSub = "en" in result.subtitleLanguages
        val hasExplicitAudioLangs = result.audioLanguages.isNotEmpty()

        if (isAnime) {
            when (animeAudioPreference) {
                AnimeAudioPreference.JAPANESE_SUB -> {
                    when {
                        hasJaAudio && hasEnSub -> score += 1_400
                        hasJaAudio && hasEnAudio -> score += 1_250
                        hasEnAudio -> score += 800
                        hasJaAudio -> score += 450
                        !hasExplicitAudioLangs && hasEnSub -> score += 500
                        !hasExplicitAudioLangs -> score += 150
                        else -> score -= 1_600
                    }
                }
                AnimeAudioPreference.ENGLISH_DUB -> {
                    when {
                        hasEnAudio -> score += 1_400
                        hasJaAudio && hasEnSub -> score += 700
                        !hasExplicitAudioLangs -> score += 200
                        else -> score -= 1_600
                    }
                }
            }
        } else {
            when {
                hasEnAudio -> score += 1_400
                !hasExplicitAudioLangs -> score += 350
                else -> score -= 1_600
            }
        }

        return score
    }

    private fun normalizeLang(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val code = raw.trim().lowercase(Locale.ENGLISH)
        if (code == "und" || code == "unknown" || code == "zxx") return null
        return when {
            code == "en" || code == "eng" || code.startsWith("en-") -> "en"
            code == "ja" || code == "jpn" || code == "jap" || code.startsWith("ja-") -> "ja"
            code == "fr" || code == "fre" || code == "fra" || code.startsWith("fr-") -> "fr"
            code == "es" || code == "spa" || code.startsWith("es-") -> "es"
            code == "it" || code == "ita" || code.startsWith("it-") -> "it"
            code == "de" || code == "ger" || code == "deu" || code.startsWith("de-") -> "de"
            code == "ru" || code == "rus" || code.startsWith("ru-") -> "ru"
            code == "pt" || code == "por" || code.startsWith("pt-") -> "pt"
            else -> code.take(2)
        }
    }

    private fun buildProbedTag(result: StreamProbeResult): String? {
        if (!result.probeSucceeded || result.isPlaceholder) return null
        val audio = result.audioLanguages.sorted().joinToString("/") { it.uppercase(Locale.ENGLISH) }
        val hasEnSub = "en" in result.subtitleLanguages
        return when {
            audio.isNotBlank() && hasEnSub -> "$audio + EN Sub"
            audio.isNotBlank() -> audio
            hasEnSub -> "EN Sub"
            else -> null
        }
    }
}
