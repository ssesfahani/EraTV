package com.eratv.shield.model

enum class PreferredQuality(val id: String, val label: String, val targetHeight: Int) {
    AUTO("auto", "Auto (Best Cached)", 2160),
    UHD_4K("4k", "4K UHD", 2160),
    FHD_1080("1080p", "1080p Full HD", 1080),
    HD_720("720p", "720p HD", 720);

    companion object {
        fun fromId(id: String?): PreferredQuality = entries.firstOrNull { it.id == id } ?: FHD_1080
    }
}

enum class AnimeAudioPreference(val id: String, val label: String) {
    ENGLISH_DUB("en_dub", "English Dub"),
    JAPANESE_SUB("ja_sub", "Japanese + Eng Subs");

    companion object {
        fun fromId(id: String?): AnimeAudioPreference =
            entries.firstOrNull { it.id == id } ?: JAPANESE_SUB
    }
}

enum class SubtitlePreference(val id: String, val label: String) {
    AUTO("auto", "Auto (Non-English)"),
    ALWAYS_ON("on", "Always On (Eng)"),
    OFF("off", "Off");

    companion object {
        fun fromId(id: String?): SubtitlePreference =
            entries.firstOrNull { it.id == id } ?: AUTO
    }
}

data class AppSettings(
    val stremioAddonUrl: String = "",
    val tmdbApiKey: String = "",
    val preferredQuality: PreferredQuality = PreferredQuality.FHD_1080,
    val animeAudioPreference: AnimeAudioPreference = AnimeAudioPreference.JAPANESE_SUB,
    val subtitlePreference: SubtitlePreference = SubtitlePreference.AUTO,
    val showChannelWatermark: Boolean = true,
    val selectedEra: Era = Era.NINETIES,
    val selectedGenre: Genre = Genre.ALL,
    val lastChannelId: String = "1990s_comedy"
) {
    val hasStremioAddon: Boolean
        get() = stremioAddonUrl.isNotBlank()

    val hasTmdbKey: Boolean
        get() = tmdbApiKey.isNotBlank()
}
