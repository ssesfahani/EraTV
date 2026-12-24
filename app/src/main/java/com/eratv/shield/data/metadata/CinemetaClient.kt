package com.eratv.shield.data.metadata

import com.eratv.shield.model.ChannelMediaFormat
import com.eratv.shield.model.Genre
import com.eratv.shield.model.MediaProgram
import com.eratv.shield.model.MediaType
import com.eratv.shield.model.VirtualChannel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder

/**
 * Zero-config fallback metadata client powered by Stremio's public Cinemeta service.
 * Provides IMDb IDs, episode lists, posters, and runtimes without requiring an API key.
 */
class CinemetaClient(
    private val httpClient: OkHttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true }
) {
    companion object {
        private const val BASE_URL = "https://v3-cinemeta.strem.io"
        private const val DEFAULT_EPISODE_MIN = 30
        private const val DEFAULT_MOVIE_MIN = 105
    }

    suspend fun fetchProgramsForChannel(channel: VirtualChannel): List<MediaProgram> =
        withContext(Dispatchers.IO) {
            val semaphore = Semaphore(6)
            val programs = mutableListOf<MediaProgram>()

            when (channel.mediaFormat) {
                ChannelMediaFormat.TV_ONLY -> {
                    programs += fetchSeriesForChannel(channel, maxShows = 6, semaphore = semaphore)
                }
                ChannelMediaFormat.MOVIES_ONLY -> {
                    programs += fetchMoviesForChannel(channel, maxMovies = 18, semaphore = semaphore)
                }
                ChannelMediaFormat.MIXED -> {
                    coroutineScope {
                        val tv = async { fetchSeriesForChannel(channel, maxShows = 4, semaphore = semaphore) }
                        val mv = async { fetchMoviesForChannel(channel, maxMovies = 10, semaphore = semaphore) }
                        programs += tv.await()
                        programs += mv.await()
                    }
                }
            }
            programs
        }

    private suspend fun fetchSeriesForChannel(
        channel: VirtualChannel,
        maxShows: Int,
        semaphore: Semaphore
    ): List<MediaProgram> = coroutineScope {
        val genreParam = channel.primaryGenre.cinemetaGenre
        val catalogPath = if (genreParam != null) {
            val encoded = URLEncoder.encode(genreParam, "UTF-8")
            "$BASE_URL/catalog/series/top/genre=$encoded.json"
        } else {
            "$BASE_URL/catalog/series/top.json"
        }

        val metas = getJson<CinemetaCatalogResponse>(catalogPath)?.metas.orEmpty()
        val filtered = metas.filter { meta ->
            val year = parseStartYear(meta.releaseInfo ?: meta.year)
            val matchesEra = year != null && channel.era.containsYear(year)
            val matchesAnime = if (channel.primaryGenre == Genre.ANIME) {
                meta.country?.contains("Japan", ignoreCase = true) == true ||
                    meta.genres.any { it.equals("Animation", ignoreCase = true) }
            } else {
                true
            }
            meta.id.startsWith("tt") && matchesEra && matchesAnime
        }.take(maxShows)

        filtered.map { summary ->
            async {
                semaphore.withPermit {
                    expandSeriesMeta(summary.id)
                }
            }
        }.awaitAll().flatten()
    }

    private fun expandSeriesMeta(imdbId: String): List<MediaProgram> {
        val meta = getJson<CinemetaMetaResponse>("$BASE_URL/meta/series/$imdbId.json")?.meta
            ?: return emptyList()
        val year = parseStartYear(meta.releaseInfo ?: meta.year) ?: 1995
        val epMinutes = parseRuntimeMinutes(meta.runtime) ?: DEFAULT_EPISODE_MIN

        return meta.videos
            .filter { (it.season ?: 0) > 0 && (it.episode ?: 0) > 0 }
            .sortedWith(compareBy<CinemetaVideo> { it.season }.thenBy { it.episode })
            .take(36)
            .map { video ->
                val s = video.season ?: 1
                val e = video.episode ?: 1
                MediaProgram(
                    id = "series:$imdbId:$s:$e",
                    imdbId = imdbId,
                    mediaType = MediaType.SERIES_EPISODE,
                    title = meta.name,
                    episodeTitle = video.name ?: video.title,
                    season = s,
                    episode = e,
                    year = year,
                    durationMs = epMinutes * 60_000L,
                    overview = video.overview?.takeIf { it.isNotBlank() } ?: meta.description.orEmpty(),
                    posterUrl = meta.poster,
                    backdropUrl = meta.background,
                    genreLabels = meta.genres
                )
            }
    }

    private suspend fun fetchMoviesForChannel(
        channel: VirtualChannel,
        maxMovies: Int,
        semaphore: Semaphore
    ): List<MediaProgram> = coroutineScope {
        val genreParam = channel.primaryGenre.cinemetaGenre
        val catalogPath = if (genreParam != null) {
            val encoded = URLEncoder.encode(genreParam, "UTF-8")
            "$BASE_URL/catalog/movie/top/genre=$encoded.json"
        } else {
            "$BASE_URL/catalog/movie/top.json"
        }

        val metas = getJson<CinemetaCatalogResponse>(catalogPath)?.metas.orEmpty()
        val filtered = metas.filter { meta ->
            val year = parseStartYear(meta.releaseInfo ?: meta.year)
            meta.id.startsWith("tt") && year != null && channel.era.containsYear(year)
        }.take(maxMovies)

        filtered.map { summary ->
            async {
                semaphore.withPermit {
                    val detail = getJson<CinemetaMetaResponse>("$BASE_URL/meta/movie/${summary.id}.json")?.meta
                    val year = parseStartYear(detail?.releaseInfo ?: summary.releaseInfo ?: summary.year) ?: channel.era.startYear
                    val minutes = parseRuntimeMinutes(detail?.runtime ?: summary.runtime) ?: DEFAULT_MOVIE_MIN
                    MediaProgram(
                        id = "movie:${summary.id}",
                        imdbId = summary.id,
                        mediaType = MediaType.MOVIE,
                        title = detail?.name ?: summary.name,
                        year = year,
                        durationMs = minutes * 60_000L,
                        overview = detail?.description ?: summary.description.orEmpty(),
                        posterUrl = detail?.poster ?: summary.poster,
                        backdropUrl = detail?.background ?: summary.background,
                        genreLabels = detail?.genres?.ifEmpty { summary.genres } ?: summary.genres
                    )
                }
            }
        }.awaitAll()
    }

    private fun parseStartYear(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val match = Regex("""(19\d{2}|20\d{2})""").find(raw) ?: return null
        return match.groupValues[1].toIntOrNull()
    }

    private fun parseRuntimeMinutes(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val digits = Regex("""(\d+)""").find(raw)?.groupValues?.get(1)?.toIntOrNull()
        return digits?.takeIf { it in 5..300 }
    }

    private inline fun <reified T> getJson(url: String): T? {
        val request = Request.Builder().url(url).header("Accept", "application/json").build()
        return runCatching {
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                json.decodeFromString<T>(body)
            }
        }.getOrNull()
    }
}

@Serializable
private data class CinemetaCatalogResponse(
    val metas: List<CinemetaMeta> = emptyList()
)

@Serializable
private data class CinemetaMetaResponse(
    val meta: CinemetaMeta? = null
)

@Serializable
private data class CinemetaMeta(
    val id: String = "",
    val name: String = "",
    val year: String? = null,
    val releaseInfo: String? = null,
    val runtime: String? = null,
    val description: String? = null,
    val poster: String? = null,
    val background: String? = null,
    val country: String? = null,
    val genres: List<String> = emptyList(),
    val videos: List<CinemetaVideo> = emptyList()
)

@Serializable
private data class CinemetaVideo(
    val id: String = "",
    val name: String? = null,
    val title: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val overview: String? = null
)
