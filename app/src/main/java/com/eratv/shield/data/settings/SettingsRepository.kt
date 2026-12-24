package com.eratv.shield.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.eratv.shield.model.AnimeAudioPreference
import com.eratv.shield.model.AppSettings
import com.eratv.shield.model.Era
import com.eratv.shield.model.Genre
import com.eratv.shield.model.PreferredQuality
import com.eratv.shield.model.SubtitlePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "eratv_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val STREMIO_ADDON_URL = stringPreferencesKey("stremio_addon_url")
        val TMDB_API_KEY = stringPreferencesKey("tmdb_api_key")
        val PREFERRED_QUALITY = stringPreferencesKey("preferred_quality")
        val ANIME_AUDIO_PREF = stringPreferencesKey("anime_audio_pref")
        val SUBTITLE_PREF = stringPreferencesKey("subtitle_pref")
        val SHOW_WATERMARK = booleanPreferencesKey("show_watermark")
        val SELECTED_ERA = stringPreferencesKey("selected_era")
        val SELECTED_GENRE = stringPreferencesKey("selected_genre")
        val LAST_CHANNEL_ID = stringPreferencesKey("last_channel_id")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            stremioAddonUrl = prefs[Keys.STREMIO_ADDON_URL].orEmpty().trim(),
            tmdbApiKey = prefs[Keys.TMDB_API_KEY].orEmpty().trim(),
            preferredQuality = PreferredQuality.fromId(prefs[Keys.PREFERRED_QUALITY]),
            animeAudioPreference = AnimeAudioPreference.fromId(prefs[Keys.ANIME_AUDIO_PREF]),
            subtitlePreference = SubtitlePreference.fromId(prefs[Keys.SUBTITLE_PREF]),
            showChannelWatermark = prefs[Keys.SHOW_WATERMARK] ?: true,
            selectedEra = Era.fromId(prefs[Keys.SELECTED_ERA]),
            selectedGenre = Genre.fromId(prefs[Keys.SELECTED_GENRE]),
            lastChannelId = prefs[Keys.LAST_CHANNEL_ID] ?: "1990s_comedy"
        )
    }

    suspend fun updateStremioAddonUrl(url: String) {
        context.settingsDataStore.edit { it[Keys.STREMIO_ADDON_URL] = url.trim() }
    }

    suspend fun updateTmdbApiKey(key: String) {
        context.settingsDataStore.edit { it[Keys.TMDB_API_KEY] = key.trim() }
    }

    suspend fun updatePreferredQuality(quality: PreferredQuality) {
        context.settingsDataStore.edit { it[Keys.PREFERRED_QUALITY] = quality.id }
    }

    suspend fun updateAnimeAudioPreference(pref: AnimeAudioPreference) {
        context.settingsDataStore.edit { it[Keys.ANIME_AUDIO_PREF] = pref.id }
    }

    suspend fun updateSubtitlePreference(pref: SubtitlePreference) {
        context.settingsDataStore.edit { it[Keys.SUBTITLE_PREF] = pref.id }
    }

    suspend fun updateShowWatermark(show: Boolean) {
        context.settingsDataStore.edit { it[Keys.SHOW_WATERMARK] = show }
    }

    suspend fun updateSelectedEra(era: Era) {
        context.settingsDataStore.edit { it[Keys.SELECTED_ERA] = era.id }
    }

    suspend fun updateSelectedGenre(genre: Genre) {
        context.settingsDataStore.edit { it[Keys.SELECTED_GENRE] = genre.id }
    }

    suspend fun updateLastChannelId(channelId: String) {
        context.settingsDataStore.edit { it[Keys.LAST_CHANNEL_ID] = channelId }
    }
}
