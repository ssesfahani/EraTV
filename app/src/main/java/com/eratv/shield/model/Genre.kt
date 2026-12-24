package com.eratv.shield.model

import kotlinx.serialization.Serializable

@Serializable
enum class Genre(
    val id: String,
    val label: String,
    val tmdbTvGenreIds: List<Int>,
    val tmdbMovieGenreIds: List<Int>,
    val cinemetaGenre: String?,
    val originalLanguage: String? = null
) {
    ALL(
        id = "all",
        label = "All",
        tmdbTvGenreIds = emptyList(),
        tmdbMovieGenreIds = emptyList(),
        cinemetaGenre = null
    ),
    KIDS(
        id = "kids",
        label = "Kids",
        tmdbTvGenreIds = listOf(10762, 16, 10751), // Kids, Animation, Family
        tmdbMovieGenreIds = listOf(16, 10751),
        cinemetaGenre = "Animation"
    ),
    ANIME(
        id = "anime",
        label = "Anime",
        tmdbTvGenreIds = listOf(16),
        tmdbMovieGenreIds = listOf(16),
        cinemetaGenre = "Animation",
        originalLanguage = "ja"
    ),
    COMEDY(
        id = "comedy",
        label = "Comedy",
        tmdbTvGenreIds = listOf(35),
        tmdbMovieGenreIds = listOf(35),
        cinemetaGenre = "Comedy"
    ),
    DRAMA(
        id = "drama",
        label = "Drama",
        tmdbTvGenreIds = listOf(18, 80), // Drama, Crime
        tmdbMovieGenreIds = listOf(18, 80),
        cinemetaGenre = "Drama"
    ),
    SCIFI(
        id = "scifi",
        label = "Sci-Fi",
        tmdbTvGenreIds = listOf(10765, 9648), // Sci-Fi & Fantasy, Mystery
        tmdbMovieGenreIds = listOf(878, 14), // Sci-Fi, Fantasy
        cinemetaGenre = "Sci-Fi"
    ),
    ACTION(
        id = "action",
        label = "Action",
        tmdbTvGenreIds = listOf(10759), // Action & Adventure
        tmdbMovieGenreIds = listOf(28, 12), // Action, Adventure
        cinemetaGenre = "Action"
    ),
    HORROR(
        id = "horror",
        label = "Horror",
        tmdbTvGenreIds = listOf(9648, 10765),
        tmdbMovieGenreIds = listOf(27, 53), // Horror, Thriller
        cinemetaGenre = "Horror"
    ),
    MOVIES(
        id = "movies",
        label = "Movies",
        tmdbTvGenreIds = emptyList(),
        tmdbMovieGenreIds = emptyList(),
        cinemetaGenre = null
    ),
    DOCUMENTARY(
        id = "documentary",
        label = "Docs",
        tmdbTvGenreIds = listOf(99),
        tmdbMovieGenreIds = listOf(99),
        cinemetaGenre = "Documentary"
    );

    companion object {
        fun fromId(id: String?): Genre = entries.firstOrNull { it.id == id } ?: ALL
    }
}
