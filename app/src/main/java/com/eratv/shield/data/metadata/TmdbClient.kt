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
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

class TmdbClient(
    private val httpClient: OkHttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true }
) {
    companion object {
        private const val BASE_URL = "https://api.themoviedb.org/3"
        private const val IMAGE_POSTER_BASE = "https://image.tmdb.org/t/p/w500"
        private const val IMAGE_BACKDROP_BASE = "https://image.tmdb.org/t/p/w1280"
        private const val DEFAULT_EPISODE_MIN = 24
        private const val DEFAULT_DRAMA_EPISODE_MIN = 44
        private const val DEFAULT_MOVIE_MIN = 105
    }

    suspend fun fetchProgramsForChannel(
        channel: VirtualChannel,
        apiKeyOrToken: String
    ): List<MediaProgram> = withContext(Dispatchers.IO) {
        val semaphore = Semaphore(6)
        val programs = mutableListOf<MediaProgram>()

        when (channel.mediaFormat) {
            ChannelMediaFormat.TV_ONLY -> {
                programs += fetchTvEpisodes(channel, apiKeyOrToken, maxShows = 8, maxSeasonsPerShow = 2, semaphore = semaphore)
            }
            ChannelMediaFormat.MOVIES_ONLY -> {
                programs += fetchMovies(channel, apiKeyOrToken, maxMovies = 20, semaphore = semaphore)
            }
            ChannelMediaFormat.MIXED -> {
                coroutineScope {
                    val tvDeferred = async {
                        fetchTvEpisodes(channel, apiKeyOrToken, maxShows = 5, maxSeasonsPerShow = 2, semaphore = semaphore)
                    }
                    val movieDeferred = async {
                        fetchMovies(channel, apiKeyOrToken, maxMovies = 10, semaphore = semaphore)
                    }
                    programs += tvDeferred.await()
                    programs += movieDeferred.await()
                }
            }
        }

        programs
    }

    private suspend fun fetchTvEpisodes(
        channel: VirtualChannel,
        apiKeyOrToken: String,
        maxShows: Int,
        maxSeasonsPerShow: Int,
        semaphore: Semaphore
    ): List<MediaProgram> = coroutineScope {
        val hasNetworks = channel.tmdbNetworkIds.isNotEmpty()
        var discovered = discoverTv(
            channel = channel,
            apiKeyOrToken = apiKeyOrToken,
            useNetworks = hasNetworks,
            minVotes = if (hasNetworks) 15 else 30
        ).take(maxShows)

        // Fallback to decade + genre discovery if a network had sparse TMDB entries for an older decade.
        if (discovered.size < 2 && hasNetworks) {
            discovered = discoverTv(
                channel = channel,
                apiKeyOrToken = apiKeyOrToken,
                useNetworks = false,
                minVotes = 25
            ).take(maxShows)
        }

        discovered.map { show ->
            async {
                semaphore.withPermit {
                    expandTvShow(show.id, channel.primaryGenre, apiKeyOrToken, maxSeasonsPerShow)
                }
            }
        }.awaitAll().flatten()
    }

    private fun discoverTv(
        channel: VirtualChannel,
        apiKeyOrToken: String,
        useNetworks: Boolean,
        minVotes: Int
    ): List<TmdbTvSummary> {
        val urlBuilder = "$BASE_URL/discover/tv".toHttpUrl().newBuilder()
            .addQueryParameter("first_air_date.gte", "${channel.era.startYear}-01-01")
            .addQueryParameter("first_air_date.lte", "${channel.era.endYear}-12-31")
            .addQueryParameter("sort_by", "vote_count.desc")
            .addQueryParameter("vote_count.gte", minVotes.toString())
            .addQueryParameter("include_adult", "false")
            .addQueryParameter("page", "1")

        if (useNetworks && channel.tmdbNetworkIds.isNotEmpty()) {
            urlBuilder.addQueryParameter(
                "with_networks",
                channel.tmdbNetworkIds.joinToString("|")
            )
            channel.tmdbTvGenreOverride?.takeIf { it.isNotEmpty() }?.let { genres ->
                urlBuilder.addQueryParameter("with_genres", genres.joinToString("|"))
            }
        } else {
            val genres = channel.tmdbTvGenreOverride ?: channel.primaryGenre.tmdbTvGenreIds
            if (genres.isNotEmpty()) {
                urlBuilder.addQueryParameter("with_genres", genres.joinToString("|"))
            }
        }

        channel.primaryGenre.originalLanguage?.let { lang ->
            urlBuilder.addQueryParameter("with_original_language", lang)
        }

        return getJson<TmdbDiscoverTvResponse>(urlBuilder.build().toString(), apiKeyOrToken)
            ?.results
            .orEmpty()
    }

    private fun expandTvShow(
        tmdbShowId: Int,
        primaryGenre: Genre,
        apiKeyOrToken: String,
        maxSeasons: Int
    ): List<MediaProgram> {
        val detailsUrl = "$BASE_URL/tv/$tmdbShowId?append_to_response=external_ids"
        val details = getJson<TmdbTvDetail>(detailsUrl, apiKeyOrToken) ?: return emptyList()
        val imdbId = details.externalIds?.imdbId?.takeIf { it.startsWith("tt") } ?: return emptyList()

        val year = details.firstAirDate?.take(4)?.toIntOrNull() ?: return emptyList()
        val fallbackMin = details.episodeRunTime.firstOrNull()?.takeIf { it in 10..120 }
            ?: if (primaryGenre == Genre.DRAMA || primaryGenre == Genre.SCIFI) DEFAULT_DRAMA_EPISODE_MIN else DEFAULT_EPISODE_MIN

        val validSeasons = details.seasons
            .filter { it.seasonNumber > 0 && it.episodeCount > 0 }
            .sortedBy { it.seasonNumber }
            .take(maxSeasons)

        val genreNames = details.genres.map { it.name }
        val poster = details.posterPath?.let { "$IMAGE_POSTER_BASE$it" }
        val backdrop = details.backdropPath?.let { "$IMAGE_BACKDROP_BASE$it" }

        val episodes = mutableListOf<MediaProgram>()
        for (seasonSummary in validSeasons) {
            val seasonUrl = "$BASE_URL/tv/$tmdbShowId/season/${seasonSummary.seasonNumber}"
            val season = getJson<TmdbSeasonDetail>(seasonUrl, apiKeyOrToken) ?: continue
            for (ep in season.episodes.take(24)) {
                val minutes = ep.runtime?.takeIf { it in 5..180 } ?: fallbackMin
                episodes += MediaProgram(
                    id = "series:$imdbId:${season.seasonNumber}:${ep.episodeNumber}",
                    imdbId = imdbId,
                    mediaType = MediaType.SERIES_EPISODE,
                    title = details.name,
                    episodeTitle = ep.name,
                    season = season.seasonNumber,
                    episode = ep.episodeNumber,
                    year = year,
                    durationMs = minutes * 60_000L,
                    overview = ep.overview.ifBlank { details.overview },
                    posterUrl = poster,
                    backdropUrl = backdrop,
                    genreLabels = genreNames
                )
            }
        }
        return episodes
    }

    private suspend fun fetchMovies(
        channel: VirtualChannel,
        apiKeyOrToken: String,
        maxMovies: Int,
        semaphore: Semaphore
    ): List<MediaProgram> = coroutineScope {
        val urlBuilder = "$BASE_URL/discover/movie".toHttpUrl().newBuilder()
            .addQueryParameter("primary_release_date.gte", "${channel.era.startYear}-01-01")
            .addQueryParameter("primary_release_date.lte", "${channel.era.endYear}-12-31")
            .addQueryParameter("sort_by", "vote_count.desc")
            .addQueryParameter("vote_count.gte", "100")
            .addQueryParameter("include_adult", "false")
            .addQueryParameter("page", "1")

        val movieGenres = channel.tmdbMovieGenreOverride ?: channel.primaryGenre.tmdbMovieGenreIds
        if (movieGenres.isNotEmpty()) {
            urlBuilder.addQueryParameter(
                "with_genres",
                movieGenres.joinToString("|")
            )
        }
        channel.primaryGenre.originalLanguage?.let { lang ->
            urlBuilder.addQueryParameter("with_original_language", lang)
        }

        val discovered = getJson<TmdbDiscoverMovieResponse>(urlBuilder.build().toString(), apiKeyOrToken)
            ?.results
            .orEmpty()
            .take(maxMovies)

        discovered.map { movie ->
            async {
                semaphore.withPermit {
                    fetchMovieDetail(movie.id, apiKeyOrToken)
                }
            }
        }.awaitAll().filterNotNull()
    }

    private fun fetchMovieDetail(tmdbMovieId: Int, apiKeyOrToken: String): MediaProgram? {
        val detail = getJson<TmdbMovieDetail>("$BASE_URL/movie/$tmdbMovieId", apiKeyOrToken) ?: return null
        val imdbId = detail.imdbId?.takeIf { it.startsWith("tt") } ?: return null
        val year = detail.releaseDate?.take(4)?.toIntOrNull() ?: return null
        val minutes = detail.runtime?.takeIf { it in 40..300 } ?: DEFAULT_MOVIE_MIN

        return MediaProgram(
            id = "movie:$imdbId",
            imdbId = imdbId,
            mediaType = MediaType.MOVIE,
            title = detail.title,
            year = year,
            durationMs = minutes * 60_000L,
            overview = detail.overview,
            posterUrl = detail.posterPath?.let { "$IMAGE_POSTER_BASE$it" },
            backdropUrl = detail.backdropPath?.let { "$IMAGE_BACKDROP_BASE$it" },
            genreLabels = detail.genres.map { it.name }
        )
    }

    private inline fun <reified T> getJson(url: String, apiKeyOrToken: String): T? {
        val trimmed = apiKeyOrToken.trim()
        val isBearer = trimmed.startsWith("eyJ") || trimmed.length > 45
        val finalUrl = if (isBearer) {
            url
        } else {
            url.toHttpUrl().newBuilder().addQueryParameter("api_key", trimmed).build().toString()
        }

        val reqBuilder = Request.Builder()
            .url(finalUrl)
            .header("Accept", "application/json")
        if (isBearer) {
            reqBuilder.header("Authorization", "Bearer $trimmed")
        }

        return runCatching {
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                json.decodeFromString<T>(body)
            }
        }.getOrNull()
    }
}

@Serializable
private data class TmdbDiscoverTvResponse(
    val results: List<TmdbTvSummary> = emptyList()
)

@Serializable
private data class TmdbTvSummary(
    val id: Int,
    val name: String = ""
)

@Serializable
private data class TmdbTvDetail(
    val id: Int,
    val name: String,
    val overview: String = "",
    @SerialName("first_air_date") val firstAirDate: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    @SerialName("episode_run_time") val episodeRunTime: List<Int> = emptyList(),
    val genres: List<TmdbGenreDto> = emptyList(),
    val seasons: List<TmdbSeasonSummary> = emptyList(),
    @SerialName("external_ids") val externalIds: TmdbExternalIds? = null
)

@Serializable
private data class TmdbSeasonSummary(
    @SerialName("season_number") val seasonNumber: Int = 0,
    @SerialName("episode_count") val episodeCount: Int = 0
)

@Serializable
private data class TmdbSeasonDetail(
    @SerialName("season_number") val seasonNumber: Int = 1,
    val episodes: List<TmdbEpisodeDto> = emptyList()
)

@Serializable
private data class TmdbEpisodeDto(
    @SerialName("episode_number") val episodeNumber: Int = 1,
    val name: String = "",
    val overview: String = "",
    val runtime: Int? = null
)

@Serializable
private data class TmdbExternalIds(
    @SerialName("imdb_id") val imdbId: String? = null
)

@Serializable
private data class TmdbDiscoverMovieResponse(
    val results: List<TmdbMovieSummary> = emptyList()
)

@Serializable
private data class TmdbMovieSummary(
    val id: Int,
    val title: String = ""
)

@Serializable
private data class TmdbMovieDetail(
    val id: Int,
    val title: String,
    val overview: String = "",
    @SerialName("imdb_id") val imdbId: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    val runtime: Int? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    val genres: List<TmdbGenreDto> = emptyList()
)

@Serializable
private data class TmdbGenreDto(
    val id: Int = 0,
    val name: String = ""
)
