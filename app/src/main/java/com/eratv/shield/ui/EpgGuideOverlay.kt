package com.eratv.shield.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.eratv.shield.model.Era
import com.eratv.shield.model.Genre
import com.eratv.shield.model.ScheduledProgram
import com.eratv.shield.model.VirtualChannel
import com.eratv.shield.ui.theme.EraTvColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun EpgGuideOverlay(
    state: EraTvUiState,
    onSelectEra: (Era) -> Unit,
    onSelectGenre: (Genre) -> Unit,
    onTuneChannel: (VirtualChannel) -> Unit,
    onOpenSettings: () -> Unit,
    onCloseGuide: () -> Unit
) {
    var focusedChannel by remember(state.selectedEra, state.selectedGenre) {
        mutableStateOf(
            state.visibleChannels.firstOrNull { it.id == state.currentChannel.id }
                ?: state.visibleChannels.firstOrNull()
        )
    }

    val previewSchedule = focusedChannel?.let { state.schedulesByChannelId[it.id] }
    val previewSlot = previewSchedule?.nowPlaying(state.nowMs)
    val timeFormatter = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xEE090B10),
                        Color(0xF50B0F19),
                        Color(0xFA090B10)
                    )
                )
            )
            .padding(horizontal = 36.dp, vertical = 24.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Bar: Branding, Era selector pills, Clock & Settings
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "ERATV",
                        color = EraTvColors.Secondary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.sp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = state.selectedEra.tagline,
                        color = EraTvColors.TextSecondary,
                        fontSize = 13.sp
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Era.entries.forEach { era ->
                        TvFilterChip(
                            label = era.shortLabel,
                            selected = era == state.selectedEra,
                            accentColor = Color(era.accentHex),
                            onClick = { onSelectEra(era) }
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    TvFilterChip(
                        label = "Settings",
                        selected = false,
                        accentColor = EraTvColors.Primary,
                        onClick = onOpenSettings
                    )

                    TvFilterChip(
                        label = "Watch",
                        selected = false,
                        accentColor = EraTvColors.SuccessGreen,
                        onClick = onCloseGuide
                    )

                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = timeFormatter.format(Date(state.nowMs)),
                        color = EraTvColors.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Genre Filter Row
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(end = 16.dp)
            ) {
                items(Genre.entries) { genre ->
                    TvFilterChip(
                        label = genre.label,
                        selected = genre == state.selectedGenre,
                        accentColor = Color(state.selectedEra.accentHex),
                        onClick = { onSelectGenre(genre) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Highlighted Channel / Program Preview Header
            EpgPreviewBanner(
                channel = focusedChannel,
                slot = previewSlot,
                nowMs = state.nowMs,
                hasAddon = state.settings.hasStremioAddon,
                timeFormatter = timeFormatter
            )

            Spacer(modifier = Modifier.height(16.dp))

            // EPG Grid: Channels + Live & Upcoming Timeline
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(state.visibleChannels, key = { it.id }) { channel ->
                    val schedule = state.schedulesByChannelId[channel.id]
                    val isLoading = channel.id in state.loadingChannelIds
                    val slots = remember(schedule, state.nowMs / 60_000L) {
                        schedule?.window(
                            windowStartMs = state.nowMs,
                            windowEndMs = state.nowMs + 4 * 60 * 60 * 1_000L
                        ).orEmpty().take(5)
                    }

                    EpgChannelRow(
                        channel = channel,
                        isCurrentlyTuned = channel.id == state.currentChannel.id,
                        isLoading = isLoading,
                        slots = slots,
                        nowMs = state.nowMs,
                        timeFormatter = timeFormatter,
                        onFocused = { focusedChannel = channel },
                        onClick = { onTuneChannel(channel) }
                    )
                }
            }
        }
    }
}

@Composable
private fun EpgPreviewBanner(
    channel: VirtualChannel?,
    slot: ScheduledProgram?,
    nowMs: Long,
    hasAddon: Boolean,
    timeFormatter: SimpleDateFormat
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(112.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(EraTvColors.Surface)
            .border(1.dp, EraTvColors.Border, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val imageUrl = slot?.program?.backdropUrl ?: slot?.program?.posterUrl
        if (imageUrl != null) {
            AsyncImage(
                model = imageUrl,
                contentDescription = slot?.program?.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(150.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(10.dp))
            )
            Spacer(modifier = Modifier.width(16.dp))
        }

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (channel != null) {
                    Text(
                        text = "CH ${channel.number} · ${channel.name}",
                        color = Color(channel.accentHex),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                }
                if (slot != null) {
                    Text(
                        text = "${timeFormatter.format(Date(slot.startTimeMs))} – ${timeFormatter.format(Date(slot.endTimeMs))}",
                        color = EraTvColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = slot?.program?.title ?: channel?.name ?: "Select a channel",
                color = EraTvColors.TextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = slot?.program?.let { "${it.displaySubtitle}  —  ${it.overview}" }
                    ?: channel?.description.orEmpty(),
                color = EraTvColors.TextSecondary,
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (!hasAddon) {
            Spacer(modifier = Modifier.width(16.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0x33F59E0B))
                    .border(1.dp, EraTvColors.WarningAmber, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Add Stremio/TorBox\nURL in Settings to play",
                    color = EraTvColors.WarningAmber,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun EpgChannelRow(
    channel: VirtualChannel,
    isCurrentlyTuned: Boolean,
    isLoading: Boolean,
    slots: List<ScheduledProgram>,
    nowMs: Long,
    timeFormatter: SimpleDateFormat,
    onFocused: () -> Unit,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val accent = Color(channel.accentHex)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(74.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                when {
                    isFocused -> Color(0xFF232D44)
                    isCurrentlyTuned -> Color(0xFF172034)
                    else -> EraTvColors.Surface
                }
            )
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) accent else EraTvColors.Border,
                shape = RoundedCornerShape(12.dp)
            )
            .onFocusChanged {
                isFocused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .focusable()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left Channel Badge
        Box(
            modifier = Modifier
                .width(5.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(4.dp))
                .background(accent)
        )
        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.width(195.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${channel.number}",
                    color = accent,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = channel.callSign,
                    color = EraTvColors.TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                if (isCurrentlyTuned) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "LIVE",
                        color = EraTvColors.LiveRed,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
            Text(
                text = channel.name,
                color = EraTvColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        // Timeline Slots
        if (isLoading && slots.isEmpty()) {
            Text(
                text = "Loading ${channel.era.displayName} schedule…",
                color = EraTvColors.TextSecondary,
                fontSize = 13.sp
            )
        } else if (slots.isEmpty()) {
            Text(
                text = "No schedule loaded yet",
                color = EraTvColors.TextSecondary,
                fontSize = 13.sp
            )
        } else {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                slots.forEachIndexed { idx, slot ->
                    val isLive = idx == 0
                    val weight = if (isLive) 1.45f else 1f
                    Column(
                        modifier = Modifier
                            .weight(weight)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isLive) Color(0xFF1F2B42) else Color(0xFF111622))
                            .border(
                                width = 1.dp,
                                color = if (isLive) accent.copy(alpha = 0.65f) else Color(0xFF222A3B),
                                shape = RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = slot.program.title,
                                color = EraTvColors.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = if (isLive) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isLive) {
                                    slot.program.displaySubtitle
                                } else {
                                    "${timeFormatter.format(Date(slot.startTimeMs))} · ${slot.program.displaySubtitle}"
                                },
                                color = EraTvColors.TextSecondary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (isLive) {
                            LinearProgressIndicator(
                                progress = { slot.progressFraction(nowMs) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                                color = accent,
                                trackColor = Color(0xFF0E1420)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TvFilterChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(
                when {
                    selected -> accentColor
                    isFocused -> Color(0xFF27324A)
                    else -> EraTvColors.SurfaceElevated
                }
            )
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = when {
                    isFocused -> Color.White
                    selected -> accentColor
                    else -> EraTvColors.Border
                },
                shape = RoundedCornerShape(20.dp)
            )
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) Color(0xFF090B10) else EraTvColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = if (selected || isFocused) FontWeight.Bold else FontWeight.Medium
        )
    }
}
