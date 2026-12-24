package com.eratv.shield.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eratv.shield.data.stremio.AddonTestResult
import com.eratv.shield.model.AnimeAudioPreference
import com.eratv.shield.model.PreferredQuality
import com.eratv.shield.model.SubtitlePreference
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
            .background(Color(0xF5090B10))
            .padding(horizontal = 48.dp, vertical = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "EraTV Settings",
                        color = EraTvColors.TextPrimary,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Connect your Stremio + TorBox addon and optional TMDB metadata key.",
                        color = EraTvColors.TextSecondary,
                        fontSize = 14.sp
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvFilterChip(
                        label = "Save & Apply",
                        selected = true,
                        accentColor = EraTvColors.SuccessGreen,
                        onClick = { onSave(stremioUrl, tmdbKey, quality, animeAudio, subtitles, showWatermark) }
                    )
                    TvFilterChip(
                        label = "Back",
                        selected = false,
                        accentColor = EraTvColors.Border,
                        onClick = onBack
                    )
                }
            }

            // Stremio + TorBox Addon URL
            SettingsCard(
                title = "Stremio + TorBox Addon URL",
                subtitle = "Paste your TorBox official Stremio addon URL (https://stremio.torbox.app/...) or a Torrentio/Comet URL configured with your TorBox API key. Both manifest.json and base URLs are accepted."
            ) {
                OutlinedTextField(
                    value = stremioUrl,
                    onValueChange = { stremioUrl = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = "https://stremio.torbox.app/<your-token>/manifest.json",
                            color = EraTvColors.TextSecondary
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
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TvFilterChip(
                        label = if (state.isTestingAddon) "Testing..." else "Test Addon Connection",
                        selected = false,
                        accentColor = EraTvColors.Secondary,
                        onClick = { onTestAddon(stremioUrl) }
                    )

                    when (val test = state.addonTestResult) {
                        is AddonTestResult.Success -> Text(
                            text = "Connected: ${test.name} v${test.version}",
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

            // TMDB API Key
            SettingsCard(
                title = "TMDB API Key or Read Access Token (Optional)",
                subtitle = "Enables full 1970s–2020s decade discovery, anime filtering, and exact episode runtimes. Leave blank to use Stremio's built-in Cinemeta catalog automatically."
            ) {
                OutlinedTextField(
                    value = tmdbKey,
                    onValueChange = { tmdbKey = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = "Paste TMDB v3 API Key or v4 Bearer Token",
                            color = EraTvColors.TextSecondary
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = EraTvColors.TextPrimary,
                        unfocusedTextColor = EraTvColors.TextPrimary,
                        focusedBorderColor = EraTvColors.Primary,
                        unfocusedBorderColor = EraTvColors.Border
                    )
                )
            }

            // Quality & Playback Preferences
            SettingsCard(
                title = "Playback & Display Preferences",
                subtitle = "Choose your preferred stream resolution for TorBox instant streams and retro TV overlay options."
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PreferredQuality.entries.forEach { q ->
                        TvFilterChip(
                            label = q.label,
                            selected = q == quality,
                            accentColor = EraTvColors.Secondary,
                            onClick = { quality = q }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "Anime Audio Default (You can also switch live anytime via OK → Audio & Subs)",
                    color = EraTvColors.TextSecondary,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AnimeAudioPreference.entries.forEach { pref ->
                        TvFilterChip(
                            label = pref.label,
                            selected = pref == animeAudio,
                            accentColor = Color(0xFFEC4899),
                            onClick = { animeAudio = pref }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "Default Subtitles",
                    color = EraTvColors.TextSecondary,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SubtitlePreference.entries.forEach { pref ->
                        TvFilterChip(
                            label = pref.label,
                            selected = pref == subtitles,
                            accentColor = EraTvColors.WarningAmber,
                            onClick = { subtitles = pref }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TvFilterChip(
                        label = if (showWatermark) "Channel Watermark: ON" else "Channel Watermark: OFF",
                        selected = showWatermark,
                        accentColor = EraTvColors.Primary,
                        onClick = { showWatermark = !showWatermark }
                    )

                    TvFilterChip(
                        label = "Clear Catalog Cache",
                        selected = false,
                        accentColor = EraTvColors.WarningAmber,
                        onClick = onClearCache
                    )

                    state.cacheClearedMessage?.let { msg ->
                        Text(
                            text = msg,
                            color = EraTvColors.WarningAmber,
                            fontSize = 13.sp
                        )
                    }
                }
            }

            // Shield TV Tip
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF131B2C))
                    .border(1.dp, EraTvColors.Border, RoundedCornerShape(12.dp))
                    .padding(14.dp)
            ) {
                Text(
                    text = "Shield TV Tip: To paste long Stremio/TorBox URLs without typing on the remote, use the NVIDIA Shield TV mobile app keyboard or run: adb shell input text \"<url>\"",
                    color = EraTvColors.TextSecondary,
                    fontSize = 13.sp
                )
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(EraTvColors.Surface)
            .border(1.dp, EraTvColors.Border, RoundedCornerShape(14.dp))
            .padding(18.dp)
    ) {
        Text(
            text = title,
            color = EraTvColors.TextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtitle,
            color = EraTvColors.TextSecondary,
            fontSize = 13.sp
        )
        Spacer(modifier = Modifier.height(12.dp))
        content()
    }
}
