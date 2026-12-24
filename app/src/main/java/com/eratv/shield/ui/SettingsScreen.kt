package com.eratv.shield.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eratv.shield.data.stremio.AddonTestResult
import com.eratv.shield.model.AnimeAudioPreference
import com.eratv.shield.model.PreferredQuality
import com.eratv.shield.model.SubtitlePreference
import com.eratv.shield.ui.components.BroadcastActionButton
import com.eratv.shield.ui.theme.EraTvColors

@Composable
fun SettingsScreen(
    state: EraTvUiState,
    onSave: (
        stremioUrl: String,
        tmdbKey: String,
        quality: PreferredQuality,
        animeAudio: AnimeAudioPreference,
        subtitles: SubtitlePreference,
        watermark: Boolean
    ) -> Unit,
    onTestAddon: (String) -> Unit,
    onClearCache: () -> Unit,
    onBack: () -> Unit
) {
    var stremioUrl by remember(state.settings.stremioAddonUrl) {
        mutableStateOf(state.settings.stremioAddonUrl)
    }
    var tmdbKey by remember(state.settings.tmdbApiKey) {
        mutableStateOf(state.settings.tmdbApiKey)
    }
    var quality by remember(state.settings.preferredQuality) {
        mutableStateOf(state.settings.preferredQuality)
    }
    var animeAudio by remember(state.settings.animeAudioPreference) {
        mutableStateOf(state.settings.animeAudioPreference)
    }
    var subtitles by remember(state.settings.subtitlePreference) {
        mutableStateOf(state.settings.subtitlePreference)
    }
    var showWatermark by remember(state.settings.showChannelWatermark) {
        mutableStateOf(state.settings.showChannelWatermark)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(EraTvColors.Background)
            .padding(horizontal = 56.dp, vertical = 32.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "SETTINGS",
                        color = EraTvColors.TextPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Stremio + TorBox stream source, TMDB metadata, and playback defaults.",
                        color = EraTvColors.TextSecondary,
                        fontSize = 13.sp
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BroadcastActionButton(
                        label = "Save & Apply",
                        selected = true,
                        accentColor = EraTvColors.SuccessGreen,
                        onClick = { onSave(stremioUrl, tmdbKey, quality, animeAudio, subtitles, showWatermark) }
                    )
                    BroadcastActionButton(
                        label = "Back",
                        onClick = onBack
                    )
                }
            }

            HorizontalDivider(color = EraTvColors.Hairline)

            // Section 1: Stremio + TorBox Addon
            SettingsSection(
                label = "STREMIO + TORBOX ADDON URL",
                description = "Torrentio, Comet, or AIOStreams manifest URL configured with your TorBox API key."
            ) {
                OutlinedTextField(
                    value = stremioUrl,
                    onValueChange = { stremioUrl = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RectangleShape,
                    placeholder = {
                        Text(
                            text = "https://torrentio.strem.fun/torbox=<key>/manifest.json",
                            color = EraTvColors.TextMuted
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = EraTvColors.TextPrimary,
                        unfocusedTextColor = EraTvColors.TextPrimary,
                        focusedBorderColor = EraTvColors.Secondary,
                        unfocusedBorderColor = EraTvColors.Border
                    )
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    BroadcastActionButton(
                        label = if (state.isTestingAddon) "Testing…" else "Test Connection",
                        onClick = { onTestAddon(stremioUrl) }
                    )
                    when (val test = state.addonTestResult) {
                        is AddonTestResult.Success -> Text(
                            text = "Connected  ·  ${test.name} v${test.version}",
                            color = EraTvColors.SuccessGreen,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        is AddonTestResult.Failure -> Text(
                            text = "Error: ${test.message}",
                            color = EraTvColors.LiveRed,
                            fontSize = 13.sp
                        )
                        null -> Unit
                    }
                }
            }

            HorizontalDivider(color = EraTvColors.Hairline)

            // Section 2: TMDB API Key
            SettingsSection(
                label = "TMDB API KEY (OPTIONAL)",
                description = "Powers real TV networks (Nickelodeon, Cartoon Network, HBO, Adult Swim) and exact episode runtimes. Falls back to Cinemeta if blank."
            ) {
                OutlinedTextField(
                    value = tmdbKey,
                    onValueChange = { tmdbKey = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RectangleShape,
                    placeholder = {
                        Text(
                            text = "Paste TMDB v3 API key or v4 Bearer token",
                            color = EraTvColors.TextMuted
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = EraTvColors.TextPrimary,
                        unfocusedTextColor = EraTvColors.TextPrimary,
                        focusedBorderColor = EraTvColors.Secondary,
                        unfocusedBorderColor = EraTvColors.Border
                    )
                )
            }

            HorizontalDivider(color = EraTvColors.Hairline)

            // Section 3: Playback & Language Preferences
            SettingsSection(
                label = "PLAYBACK & LANGUAGE",
                description = "Defaults for TorBox quality, anime audio tracks, and subtitles (also switchable live via OK → Audio & Subs)."
            ) {
                Text("Stream Quality", color = EraTvColors.TextMuted, fontSize = 12.sp)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PreferredQuality.entries.forEach { q ->
                        BroadcastActionButton(
                            label = q.label,
                            selected = q == quality,
                            accentColor = EraTvColors.Secondary,
                            onClick = { quality = q }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text("Anime Audio Default", color = EraTvColors.TextMuted, fontSize = 12.sp)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AnimeAudioPreference.entries.forEach { pref ->
                        BroadcastActionButton(
                            label = pref.label,
                            selected = pref == animeAudio,
                            accentColor = Color(0xFFEC4899),
                            onClick = { animeAudio = pref }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text("Default Subtitles", color = EraTvColors.TextMuted, fontSize = 12.sp)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SubtitlePreference.entries.forEach { pref ->
                        BroadcastActionButton(
                            label = pref.label,
                            selected = pref == subtitles,
                            accentColor = EraTvColors.WarningAmber,
                            onClick = { subtitles = pref }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BroadcastActionButton(
                        label = if (showWatermark) "Network Logo Bug: ON" else "Network Logo Bug: OFF",
                        selected = showWatermark,
                        accentColor = EraTvColors.Secondary,
                        onClick = { showWatermark = !showWatermark }
                    )
                    BroadcastActionButton(
                        label = "Clear Catalog Cache",
                        onClick = onClearCache
                    )
                    state.cacheClearedMessage?.let { msg ->
                        Text(
                            text = msg,
                            color = EraTvColors.WarningAmber,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSection(
    label: String,
    description: String,
    content: @Composable () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            color = EraTvColors.Secondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.4.sp
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = description,
            color = EraTvColors.TextSecondary,
            fontSize = 13.sp
        )
        Spacer(modifier = Modifier.height(12.dp))
        content()
    }
}
