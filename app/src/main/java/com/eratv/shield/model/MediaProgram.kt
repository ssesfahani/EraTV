package com.eratv.shield.model

import kotlinx.serialization.Serializable

@Serializable
enum class MediaType {
    MOVIE,
    SERIES_EPISODE
}

@Serializable
data class MediaProgram(
    val id: String, // Canonical key: "movie:tt0110912" or "series:tt0098904:4:11"
    val imdbId: String,
    val mediaType: MediaType,
    val title: String,
    val episodeTitle: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val year: Int,
    val durationMs: Long,
    val overview: String = "",
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val genreLabels: List<String> = emptyList()
) {
    val stremioType: String
        get() = if (mediaType == MediaType.MOVIE) "movie" else "series"

    val stremioVideoId: String
        get() = if (mediaType == MediaType.SERIES_EPISODE && season != null && episode != null) {
            "$imdbId:$season:$episode"
        } else {
            imdbId
        }

    val displaySubtitle: String
        get() = when {
            mediaType == MediaType.SERIES_EPISODE && season != null && episode != null -> {
                val code = "S%02dE%02d".format(season, episode)
                if (!episodeTitle.isNullOrBlank()) "$code · $episodeTitle" else code
            }
            else -> "$year · Feature Film"
        }
}

data class ScheduledProgram(
    val channelId: String,
    val program: MediaProgram,
    val startTimeMs: Long,
    val endTimeMs: Long
) {
    val durationMs: Long
        get() = (endTimeMs - startTimeMs).coerceAtLeast(1L)

    fun seekPositionMs(nowMs: Long): Long =
        (nowMs - startTimeMs).coerceIn(0L, (durationMs - 1_000L).coerceAtLeast(0L))

    fun progressFraction(nowMs: Long): Float =
        ((nowMs - startTimeMs).toDouble() / durationMs.toDouble()).toFloat().coerceIn(0f, 1f)

    fun remainingMs(nowMs: Long): Long = (endTimeMs - nowMs).coerceAtLeast(0L)
}
