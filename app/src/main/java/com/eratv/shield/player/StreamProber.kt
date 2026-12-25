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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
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
 * Probes candidate TorBox/Stremio streams in parallel BEFORE playback using:
 * 1. A fast HTTP HEAD/Range check to catch TorBox's tiny (<8 MB) green "downloading" placeholder videos.
 * 2. Media3's [MetadataRetriever] to read container headers (MKV/MP4) and inspect the actual
 *    audio & subtitle track languages without downloading or decoding the video.
 */
@OptIn(UnstableApi::class)
class StreamProber(
    private val httpClient: OkHttpClient
) {
    companion object {
        private const val MAX_STREAMS_TO_PROBE = 8
        private const val MAX_CONCURRENT_PROBES = 4
        private const val PROBE_TIMEOUT_MS = 3_200L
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

        val toProbe = candidates.take(MAX_STREAMS_TO_PROBE)
        val remaining = candidates.drop(MAX_STREAMS_TO_PROBE)
        val semaphore = Semaphore(MAX_CONCURRENT_PROBES)

        val probed = withContext(Dispatchers.IO) {
            coroutineScope {
                toProbe.mapIndexed { originalIdx, stream ->
                    async {
                        semaphore.withPermit {
                            val result = probeSingleStream(stream, expectedDurationMs)
                            val score = scoreProbeResult(
                                result = result,
                                originalRank = originalIdx,
                                isAnime = isAnime,
                                animeAudioPreference = animeAudioPreference
                            )
                            Triple(score, result, stream)
                        }
                    }
                }.awaitAll()
            }
        }

        val rankedProbed = probed
            .sortedByDescending { it.first }
            .map { (_, result, original) ->
                val tag = buildProbedTag(result)
                if (tag != null) {
                    original.copy(label = "${original.label} · $tag")
                } else {
                    original
                }
            }

        val finalOrder = rankedProbed + remaining
        probeCache[cacheKey] = finalOrder
        return finalOrder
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
            future.get(2_400L, TimeUnit.MILLISECONDS)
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
        // Keep original StreamSelector ranking as a gentle tie-breaker
        var score = (MAX_STREAMS_TO_PROBE - originalRank) * 15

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
                        else -> score -= 1_600 // Explicitly Spanish/French/Italian/Russian only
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
                !hasExplicitAudioLangs -> score += 350 // Many clean English encodes omit track lang tag
                else -> score -= 1_600 // Explicitly non-English audio only (e.g. RU/FR/ES/IT)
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
