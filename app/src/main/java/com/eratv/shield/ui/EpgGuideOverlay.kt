package com.eratv.shield.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import com.eratv.shield.ui.components.BroadcastTab
import com.eratv.shield.ui.components.NetworkLogo
import com.eratv.shield.ui.theme.EraTvColors
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun EpgGuideOverlay(
    state: EraTvUiState,
    onSelectEra: (Era) -> Unit,
    onSelectGenre: (Genre) -> Unit,
    onTuneChannel: (VirtualChannel) -> Unit,
    onRememberFocus: (EpgFocusZone, String?) -> Unit,
    onOpenSettings: () -> Unit,
    onCloseGuide: () -> Unit
) {
    var focusedChannel by remember(state.selectedEra, state.selectedGenre) {
        mutableStateOf(
            state.visibleChannels.firstOrNull { it.id == state.lastEpgFocusChannelId }
                ?: state.visibleChannels.firstOrNull { it.id == state.currentChannel.id }
                ?: state.visibleChannels.firstOrNull()
        )
    }

    var currentZone by remember { mutableStateOf(state.lastEpgFocusZone) }
    val channelListState = rememberLazyListState()

    val eraFocusRequesters = remember { Era.entries.associateWith { FocusRequester() } }
    val genreFocusRequesters = remember { Genre.entries.associateWith { FocusRequester() } }
    val channelFocusRequesters = remember(state.visibleChannels) {
        state.visibleChannels.associate { it.id to FocusRequester() }
    }

    // Restore cursor to the user's last focused channel/row whenever the Guide opens.
    LaunchedEffect(Unit) {
        val targetChannelId = state.lastEpgFocusChannelId ?: state.currentChannel.id
        val targetIndex = state.visibleChannels.indexOfFirst { it.id == targetChannelId }.coerceAtLeast(0)

        when (state.lastEpgFocusZone) {
            EpgFocusZone.CHANNEL_LIST -> {
                if (state.visibleChannels.isNotEmpty()) {
                    channelListState.scrollToItem(targetIndex)
                    delay(40L)
                    val requester = channelFocusRequesters[state.visibleChannels[targetIndex].id]
                    runCatching { requester?.requestFocus() }
                }
            }
            EpgFocusZone.GENRE_ROW -> {
                delay(40L)
                runCatching { genreFocusRequesters[state.selectedGenre]?.requestFocus() }
            }
            EpgFocusZone.ERA_ROW -> {
                delay(40L)
                runCatching { eraFocusRequesters[state.selectedEra]?.requestFocus() }
            }
        }
    }

    // Hierarchical Back navigation: Channel -> Genre row -> Year (Era) row -> Close Guide.
    BackHandler(enabled = true) {
        when (currentZone) {
            EpgFocusZone.CHANNEL_LIST -> {
                currentZone = EpgFocusZone.GENRE_ROW
                onRememberFocus(EpgFocusZone.GENRE_ROW, null)
                runCatching { genreFocusRequesters[state.selectedGenre]?.requestFocus() }
            }
            EpgFocusZone.GENRE_ROW -> {
                currentZone = EpgFocusZone.ERA_ROW
                onRememberFocus(EpgFocusZone.ERA_ROW, null)
                runCatching { eraFocusRequesters[state.selectedEra]?.requestFocus() }
            }
            EpgFocusZone.ERA_ROW -> {
                onCloseGuide()
            }
        }
    }

    val previewSchedule = focusedChannel?.let { state.schedulesByChannelId[it.id] }
    val previewSlot = previewSchedule?.nowPlaying(state.nowMs)
    val timeFormatter = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(EraTvColors.Background)
    ) {
        // Full-bleed cinematic backdrop for the focused show (top half)
        val heroImage = previewSlot?.program?.backdropUrl ?: previewSlot?.program?.posterUrl
        if (heroImage != null) {
            AsyncImage(
                model = heroImage,
                contentDescription = previewSlot?.program?.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(320.dp)
                    .align(Alignment.TopCenter)
            )
            // Cinema gradient scrim fading seamlessly into obsidian
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xBB06070A),
                                Color(0x8806070A),
                                Color(0xEE06070A),
                                EraTvColors.Background
                            )
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xE606070A),
                                Color(0x9906070A),
                                Color(0x3306070A)
                            )
                        )
                    )
            )
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // Minimalist Top Bar: Wordmark · Era Tabs · Clock & Settings
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 40.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "ERATV",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 3.sp
                    )
                    Spacer(modifier = Modifier.width(24.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Era.entries.forEach { era ->
                            BroadcastTab(
                                label = era.shortLabel,
                                selected = era == state.selectedEra,
                                accentColor = Color(era.accentHex),
                                onClick = { onSelectEra(era) },
                                onFocused = {
                                    currentZone = EpgFocusZone.ERA_ROW
                                    onRememberFocus(EpgFocusZone.ERA_ROW, null)
                                },
                                modifier = Modifier.focusRequester(eraFocusRequesters.getValue(era))
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BroadcastTab(
                        label = "Settings",
                        selected = false,
                        accentColor = EraTvColors.Secondary,
                        onClick = onOpenSettings,
                        onFocused = {
                            currentZone = EpgFocusZone.ERA_ROW
                            onRememberFocus(EpgFocusZone.ERA_ROW, null)
                        }
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = timeFormatter.format(Date(state.nowMs)),
                        color = EraTvColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.5.sp
                    )
                }
            }

            // Editorial Hero Info Area (borderless, floating directly over backdrop)
            HeroProgramDetails(
                channel = focusedChannel,
                slot = previewSlot,
                nowMs = state.nowMs,
                hasAddon = state.settings.hasStremioAddon,
                timeFormatter = timeFormatter,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .padding(horizontal = 40.dp)
            )

            // Genre Filter Bar with hairline divider
            HorizontalDivider(color = EraTvColors.Hairline, thickness = 1.dp)
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                contentPadding = PaddingValues(end = 16.dp)
            ) {
                items(Genre.entries) { genre ->
                    BroadcastTab(
                        label = genre.label,
                        selected = genre == state.selectedGenre,
                        accentColor = Color(state.selectedEra.accentHex),
                        onClick = { onSelectGenre(genre) },
                        onFocused = {
                            currentZone = EpgFocusZone.GENRE_ROW
                            onRememberFocus(EpgFocusZone.GENRE_ROW, null)
                        },
                        modifier = Modifier.focusRequester(genreFocusRequesters.getValue(genre))
                    )
                }
            }
            HorizontalDivider(color = EraTvColors.Hairline, thickness = 1.dp)

            // Architectural Edge-to-Edge Broadcast EPG Grid
            LazyColumn(
                state = channelListState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 24.dp)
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
                        isCurrentlyTuned = state.hasActiveStream && channel.id == state.currentChannel.id,
                        isLoading = isLoading,
                        slots = slots,
                        nowMs = state.nowMs,
                        timeFormatter = timeFormatter,
                        onFocused = {
                            focusedChannel = channel
                            currentZone = EpgFocusZone.CHANNEL_LIST
                            onRememberFocus(EpgFocusZone.CHANNEL_LIST, channel.id)
                        },
                        onClick = { onTuneChannel(channel) },
                        modifier = channelFocusRequesters[channel.id]?.let {
                            Modifier.focusRequester(it)
                        } ?: Modifier
                    )
                    HorizontalDivider(color = EraTvColors.Hairline, thickness = 1.dp)
                }
            }
        }
    }
}

@Composable
private fun HeroProgramDetails(
    channel: VirtualChannel?,
    slot: ScheduledProgram?,
    nowMs: Long,
    hasAddon: Boolean,
    timeFormatter: SimpleDateFormat,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (channel != null) {
                NetworkLogo(channel = channel, height = 20.dp, maxWidth = 64.dp)
                Text(
                    text = "${channel.number}  ·  ${channel.name.uppercase()}",
                    color = Color(channel.accentHex),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp
                )
            }
            if (slot != null) {
                Text(
                    text = "${timeFormatter.format(Date(slot.startTimeMs))} – ${timeFormatter.format(Date(slot.endTimeMs))}",
                    color = EraTvColors.TextSecondary,
                    fontSize = 12.sp
                )
            }
            if (!hasAddon) {
                Text(
                    text = "·  Configure TorBox in Settings to stream",
                    color = EraTvColors.WarningAmber,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = slot?.program?.title ?: channel?.name ?: "Select a channel",
            color = EraTvColors.TextPrimary,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = slot?.program?.let {
                if (it.overview.isNotBlank()) "${it.displaySubtitle}   —   ${it.overview}" else it.displaySubtitle
            } ?: channel?.description.orEmpty(),
            color = EraTvColors.TextSecondary,
            fontSize = 13.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(0.75f)
        )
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
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val accent = Color(channel.accentHex)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(68.dp)
            .background(
                when {
                    isFocused -> Color(0x22FFFFFF)
                    isCurrentlyTuned -> Color(0x0DFFFFFF)
                    else -> Color.Transparent
                }
            )
            .onFocusChanged {
                isFocused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .focusable()
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left Focus / Active Accent Bar (3dp razor edge, zero rounded box)
        Box(
            modifier = Modifier
                .width(4.dp)
                .fillMaxHeight()
                .background(
                    when {
                        isFocused -> accent
                        isCurrentlyTuned -> accent.copy(alpha = 0.5f)
                        else -> Color.Transparent
                    }
                )
        )

        // Channel Column: Number + Real Network Logo + Channel Name
        Row(
            modifier = Modifier
                .width(248.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${channel.number}",
                color = if (isFocused) Color.White else EraTvColors.TextMuted,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(34.dp)
            )
            NetworkLogo(
                channel = channel,
                height = 20.dp,
                maxWidth = 54.dp,
                alpha = if (isFocused || isCurrentlyTuned) 1f else 0.85f
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = channel.name,
                    color = if (isFocused) Color.White else EraTvColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = if (isFocused || isCurrentlyTuned) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isCurrentlyTuned) {
                    Text(
                        text = "ON AIR",
                        color = EraTvColors.LiveRed,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                }
            }
        }

        // Hairline vertical divider between channel list and schedule
        Box(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(EraTvColors.Hairline)
        )

        // Timeline Slots (clean flat columns separated by vertical hairlines)
        if (isLoading && slots.isEmpty()) {
            Text(
                text = "Loading ${channel.era.displayName} schedule…",
                color = EraTvColors.TextMuted,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
        } else if (slots.isEmpty()) {
            Text(
                text = "Schedule unavailable",
                color = EraTvColors.TextMuted,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
        } else {
            Row(modifier = Modifier.weight(1f).fillMaxHeight()) {
                slots.forEachIndexed { idx, slot ->
                    val isLive = idx == 0
                    val weight = if (isLive) 1.5f else 1f
                    Box(
                        modifier = Modifier
                            .weight(weight)
                            .fillMaxHeight()
                            .background(
                                if (isLive && !isFocused) Color(0x09FFFFFF) else Color.Transparent
                            )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = slot.program.title,
                                color = if (isLive || isFocused) EraTvColors.TextPrimary else EraTvColors.TextSecondary,
                                fontSize = 13.sp,
                                fontWeight = if (isLive) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (isLive) {
                                    slot.program.displaySubtitle
                                } else {
                                    "${timeFormatter.format(Date(slot.startTimeMs))}  ·  ${slot.program.displaySubtitle}"
                                },
                                color = EraTvColors.TextMuted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Subtle 2dp live progress line along the bottom edge of the live slot
                        if (isLive) {
                            val progress = slot.progressFraction(nowMs)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.dp)
                                    .align(Alignment.BottomStart)
                                    .background(Color(0x18FFFFFF))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(progress)
                                        .fillMaxHeight()
                                        .background(accent)
                                )
                            }
                        }

                        // Vertical hairline between slots
                        if (idx < slots.lastIndex) {
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .fillMaxHeight()
                                    .align(Alignment.CenterEnd)
                                    .background(EraTvColors.Hairline)
                            )
                        }
                    }
                }
            }
        }
    }
}
