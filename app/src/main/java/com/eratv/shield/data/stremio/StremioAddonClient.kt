package com.eratv.shield.data.stremio

import com.eratv.shield.model.AnimeAudioPreference
import com.eratv.shield.model.MediaProgram
import com.eratv.shield.model.PreferredQuality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

sealed interface AddonTestResult {
    data class Success(val name: String, val version: String, val description: String) : AddonTestResult
    data class Failure(val message: String) : AddonTestResult
}

/**
 * Stremio Addon Protocol HTTP client for resolving playable TorBox/debrid streams.
 *
 * Works with any Stremio addon URL configured with TorBox:
 * - Official TorBox Stremio Addon (https://stremio.torbox.app/...)
 * - Torrentio / Comet / MediaFusion configured with a TorBox API key
 */
class StremioAddonClient(
    private val httpClient: OkHttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true }
) {
    fun normalizeBaseUrl(rawUrl: String): String {
        var cleaned = rawUrl.trim()
        if (cleaned.startsWith("stremio://", ignoreCase = true)) {
            cleaned = "https://" + cleaned.removePrefix("stremio://")
        }
        if (cleaned.endsWith("/manifest.json", ignoreCase = true)) {
            cleaned = cleaned.dropLast("/manifest.json".length)
        }
        return cleaned.trimEnd('/')
    }

    suspend fun testAddon(rawAddonUrl: String): AddonTestResult = withContext(Dispatchers.IO) {
        val baseUrl = normalizeBaseUrl(rawAddonUrl)
        if (!baseUrl.startsWith("http://") && !baseUrl.startsWith("https://")) {
            return@withContext AddonTestResult.Failure("URL must start with https:// or stremio://")
        }

        val manifestUrl = "$baseUrl/manifest.json"
        val request = Request.Builder()
            .url(manifestUrl)
            .header("Accept", "application/json")
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@use AddonTestResult.Failure("HTTP ${resp.code} from addon manifest")
                }
                val body = resp.body?.string().orEmpty()
                val manifest = json.decodeFromString<StremioManifestDto>(body)
                AddonTestResult.Success(
                    name = manifest.name.ifBlank { "Stremio Addon" },
                    version = manifest.version.ifBlank { "1.0" },
                    description = manifest.description
                )
            }
        }.getOrElse { err ->
            AddonTestResult.Failure(err.message ?: "Unable to reach addon")
        }
    }

    suspend fun resolveStreams(
        rawAddonUrl: String,
        program: MediaProgram,
        preferredQuality: PreferredQuality,
        isAnime: Boolean = false,
        animeAudioPreference: AnimeAudioPreference = AnimeAudioPreference.JAPANESE_SUB
    ): List<ResolvedStream> = withContext(Dispatchers.IO) {
        val baseUrl = normalizeBaseUrl(rawAddonUrl)
        if (baseUrl.isBlank()) return@withContext emptyList()

        val streamUrl = "$baseUrl/stream/${program.stremioType}/${program.stremioVideoId}.json"
        val request = Request.Builder()
            .url(streamUrl)
            .header("Accept", "application/json")
            .build()

        val response = runCatching {
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                json.decodeFromString<StremioStreamsResponse>(body)
            }
        }.getOrNull() ?: return@withContext emptyList()

        val rawStreams = response.streams.map { dto ->
            RawStremioStream(
                url = dto.url,
                name = dto.name.orEmpty(),
                title = dto.title.orEmpty(),
                description = dto.description.orEmpty(),
                requestHeaders = dto.behaviorHints?.proxyHeaders?.request.orEmpty(),
                notWebReady = dto.behaviorHints?.notWebReady ?: false
            )
        }

        StreamSelector.rankStreams(
            rawStreams = rawStreams,
            preferredQuality = preferredQuality,
            isAnime = isAnime,
            animeAudioPreference = animeAudioPreference
        )
    }
}

@Serializable
private data class StremioManifestDto(
    val id: String = "",
    val name: String = "",
    val version: String = "",
    val description: String = ""
)

@Serializable
private data class StremioStreamsResponse(
    val streams: List<StremioStreamDto> = emptyList()
)

@Serializable
private data class StremioStreamDto(
    val url: String? = null,
    val name: String? = null,
    val title: String? = null,
    val description: String? = null,
    val behaviorHints: StremioBehaviorHints? = null
)

@Serializable
private data class StremioBehaviorHints(
    val notWebReady: Boolean? = null,
    val proxyHeaders: StremioProxyHeaders? = null
)

@Serializable
private data class StremioProxyHeaders(
    val request: Map<String, String>? = null
)
