package com.eratv.shield.ui

import android.app.Activity
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import com.eratv.shield.player.PlaybackStatus
import com.eratv.shield.player.PlayerTracksState
import com.eratv.shield.player.TrackOption
import com.eratv.shield.ui.theme.EraTvColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LiveTvScreen(viewModel: EraTvViewModel) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var lastBackPressMs by remember { mutableLongStateOf(0L) }

    BackHandler(enabled = true) {
        when (state.overlayMode) {
            OverlayMode.SETTINGS -> viewModel.setOverlayMode(OverlayMode.EPG_GUIDE)
            OverlayMode.CHANNEL_OSD -> viewModel.setOverlayMode(OverlayMode.NONE)
            OverlayMode.TRACK_PICKER -> viewModel.setOverlayMode(OverlayMode.NONE)
            OverlayMode.NONE -> viewModel.setOverlayMode(OverlayMode.EPG_GUIDE)
            OverlayMode.EPG_GUIDE -> {
                val now = System.currentTimeMillis()
                if (now - lastBackPressMs < 2_500L) {
                    (context as? Activity)?.finish()
                } else {
                    lastBackPressMs = now
                    Toast.makeText(context, "Press Back again to exit EraTV", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val nativeCode = keyEvent.nativeKeyEvent.keyCode

                if (state.overlayMode == OverlayMode.NONE) {
                    when (nativeCode) {
                        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP -> {
                            viewModel.channelUp()
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                            viewModel.channelDown()
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                            viewModel.setOverlayMode(OverlayMode.CHANNEL_OSD)
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_LEFT,
                        KeyEvent.KEYCODE_DPAD_RIGHT,
                        KeyEvent.KEYCODE_GUIDE,
                        KeyEvent.KEYCODE_MENU -> {
                            viewModel.setOverlayMode(OverlayMode.EPG_GUIDE)
                            true
                        }
                        else -> false
                    }
                } else if (state.overlayMode == OverlayMode.CHANNEL_OSD) {
                    when (nativeCode) {
                        KeyEvent.KEYCODE_CHANNEL_UP -> {
                            viewModel.channelUp()
                            true
                        }
                        KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                            viewModel.channelDown()
                            true
                        }
                        KeyEvent.KEYCODE_GUIDE, KeyEvent.KEYCODE_MENU -> {
                            viewModel.setOverlayMode(OverlayMode.EPG_GUIDE)
                            true
                        }
                        else -> false
                    }
                } else {
                    false
                }
            }
    ) {
        // Full-Screen Media3 ExoPlayer Surface
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = viewModel.playerManager.exoPlayer
                    useController = false
                    keepScreenOn = true
                    isFocusable = false
                    isFocusableInTouchMode = false
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Subtle Retro Channel Bug Watermark (top-right)
        if (state.settings.showChannelWatermark && state.overlayMode == OverlayMode.NONE) {
            ChannelWatermark(
                channelNumber = state.currentChannel.number,
                callSign = state.currentChannel.callSign,
                accentColor = Color(state.currentChannel.accentHex),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(28.dp)
            )
        }

        // Center Status Overlay when Tuning / Buffering / Missing Addon / Error
        if (state.overlayMode == OverlayMode.NONE || state.overlayMode == OverlayMode.CHANNEL_OSD) {
            TuningStatusCenterOverlay(
                state = state,
                onOpenSettings = { viewModel.setOverlayMode(OverlayMode.SETTINGS) },
                onRetry = { viewModel.retryCurrentChannel() },
                onNextChannel = { viewModel.channelUp() },
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // Bottom Channel Surfing Info OSD
        if (state.overlayMode == OverlayMode.CHANNEL_OSD) {
            ChannelInfoOsd(
                state = state,
                onOpenGuide = { viewModel.setOverlayMode(OverlayMode.EPG_GUIDE) },
                onOpenTrackPicker = { viewModel.setOverlayMode(OverlayMode.TRACK_PICKER) },
                onNextChannel = { viewModel.channelUp() },
                onOpenSettings = { viewModel.setOverlayMode(OverlayMode.SETTINGS) },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        // Audio & Subtitle Track Picker Overlay
        if (state.overlayMode == OverlayMode.TRACK_PICKER) {
            TrackPickerOverlay(
                tracksState = state.tracksState,
                onSelectAudio = viewModel::selectAudioTrack,
                onSelectSubtitle = viewModel::selectSubtitleTrack,
                onClose = { viewModel.setOverlayMode(OverlayMode.NONE) }
            )
        }

        // Classic EPG TV Guide Overlay
        if (state.overlayMode == OverlayMode.EPG_GUIDE) {
            EpgGuideOverlay(
                state = state,
                onSelectEra = viewModel::selectEra,
                onSelectGenre = viewModel::selectGenre,
                onTuneChannel = { viewModel.tuneToChannel(it, showOsd = true) },
                onOpenSettings = { viewModel.setOverlayMode(OverlayMode.SETTINGS) },
                onCloseGuide = { viewModel.setOverlayMode(OverlayMode.NONE) }
            )
        }

        // Settings Screen
        if (state.overlayMode == OverlayMode.SETTINGS) {
            SettingsScreen(
                state = state,
                onSave = viewModel::saveSettings,
                onTestAddon = viewModel::testAddonConnection,
                onClearCache = viewModel::clearCatalogCache,
                onBack = { viewModel.setOverlayMode(OverlayMode.EPG_GUIDE) }
            )
        }
    }
}

@Composable
private fun ChannelWatermark(
    channelNumber: Int,
    callSign: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0x66090B10))
            .border(1.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$channelNumber",
            color = accentColor.copy(alpha = 0.85f),
            fontSize = 14.sp,
            fontWeight = FontWeight.Black
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = callSign,
            color = Color.White.copy(alpha = 0.72f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
        )
    }
}

@Composable
private fun TuningStatusCenterOverlay(
    state: EraTvUiState,
    onOpenSettings: () -> Unit,
    onRetry: () -> Unit,
    onNextChannel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = Color(state.currentChannel.accentHex)

    when (val tuning = state.tuningState) {
        is TuningState.LoadingCatalog -> {
            StatusPill(
                accent = accent,
                title = "TUNING CH ${state.currentChannel.number} · ${state.currentChannel.name}",
                subtitle = "Loading ${state.currentChannel.era.displayName} broadcast schedule…",
                showSpinner = true,
                modifier = modifier
            )
        }
        is TuningState.ResolvingStream -> {
            StatusPill(
                accent = accent,
                title = "TUNING ${tuning.programTitle}",
                subtitle = "Fetching cached TorBox stream & syncing live timestamp…",
                showSpinner = true,
                modifier = modifier
            )
        }
        is TuningState.MissingAddonUrl -> {
            Column(
                modifier = modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xEE121722))
                    .border(1.dp, EraTvColors.WarningAmber, RoundedCornerShape(16.dp))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Connect Stremio + TorBox to Start Streaming",
                    color = EraTvColors.TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Your deterministic ${state.currentChannel.era.displayName} TV schedule is ready. Add your TorBox Stremio addon URL in Settings.",
                    color = EraTvColors.TextSecondary,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(16.dp))
                TvFilterChip(
                    label = "Open Settings",
                    selected = true,
                    accentColor = EraTvColors.Secondary,
                    onClick = onOpenSettings
                )
            }
        }
        is TuningState.Error -> {
            Column(
                modifier = modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xEE121722))
                    .border(1.dp, EraTvColors.LiveRed, RoundedCornerShape(16.dp))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Signal Interrupted — CH ${state.currentChannel.number}",
                    color = EraTvColors.TextPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = tuning.message,
                    color = EraTvColors.TextSecondary,
                    fontSize = 13.sp
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvFilterChip(
                        label = "Retry",
                        selected = true,
                        accentColor = EraTvColors.Secondary,
                        onClick = onRetry
                    )
                    TvFilterChip(
                        label = "Next Channel",
                        selected = false,
                        accentColor = EraTvColors.Primary,
                        onClick = onNextChannel
                    )
                    TvFilterChip(
                        label = "Settings",
                        selected = false,
                        accentColor = EraTvColors.Border,
                        onClick = onOpenSettings
                    )
                }
            }
        }
        TuningState.Ready -> {
            when (val playback = state.playbackStatus) {
                is PlaybackStatus.Buffering -> {
                    StatusPill(
                        accent = accent,
                        title = "SYNCING LIVE FEED",
                        subtitle = playback.streamLabel,
                        showSpinner = true,
                        modifier = modifier
                    )
                }
                is PlaybackStatus.Error -> {
                    StatusPill(
                        accent = EraTvColors.LiveRed,
                        title = "STREAM ERROR",
                        subtitle = playback.message,
                        showSpinner = false,
                        modifier = modifier
                    )
                }
                else -> Unit
            }
        }
    }
}

@Composable
private fun StatusPill(
    accent: Color,
    title: String,
    subtitle: String,
    showSpinner: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xE60D121D))
            .border(1.dp, accent, RoundedCornerShape(14.dp))
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showSpinner) {
            CircularProgressIndicator(
                color = accent,
                strokeWidth = 3.dp,
                modifier = Modifier
                    .width(24.dp)
                    .height(24.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
        }
        Column {
            Text(
                text = title,
                color = EraTvColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                color = EraTvColors.TextSecondary,
                fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun ChannelInfoOsd(
    state: EraTvUiState,
    onOpenGuide: () -> Unit,
    onOpenTrackPicker: () -> Unit,
    onNextChannel: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val channel = state.currentChannel
    val accent = Color(channel.accentHex)
    val slot = state.nowPlaying
    val nextSlot = state.upNext.firstOrNull()
    val timeFmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val guideFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { guideFocusRequester.requestFocus() }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color(0xF0090B10))
                )
            )
            .padding(horizontal = 40.dp, vertical = 26.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xE8121722))
                .border(1.dp, EraTvColors.Border, RoundedCornerShape(16.dp))
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(accent)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "CH ${channel.number} · ${channel.callSign}",
                            color = Color(0xFF090B10),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = channel.name,
                        color = EraTvColors.TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = channel.era.displayName,
                        color = EraTvColors.TextSecondary,
                        fontSize = 13.sp
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TvFilterChip(
                        label = "TV Guide",
                        selected = true,
                        accentColor = EraTvColors.Secondary,
                        onClick = onOpenGuide,
                        modifier = Modifier.focusRequester(guideFocusRequester)
                    )
                    TvFilterChip(
                        label = "Audio & Subs",
                        selected = false,
                        accentColor = EraTvColors.WarningAmber,
                        onClick = onOpenTrackPicker
                    )
                    TvFilterChip(
                        label = "Next Ch",
                        selected = false,
                        accentColor = EraTvColors.Primary,
                        onClick = onNextChannel
                    )
                    TvFilterChip(
                        label = "Settings",
                        selected = false,
                        accentColor = EraTvColors.Border,
                        onClick = onOpenSettings
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (slot != null) {
                Text(
                    text = slot.program.title,
                    color = EraTvColors.TextPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = slot.program.displaySubtitle,
                        color = EraTvColors.TextSecondary,
                        fontSize = 14.sp
                    )
                    val remainingMin = (slot.remainingMs(state.nowMs) / 60_000L).coerceAtLeast(0L)
                    Text(
                        text = "${timeFmt.format(Date(slot.startTimeMs))} – ${timeFmt.format(Date(slot.endTimeMs))} · ${remainingMin}m left",
                        color = EraTvColors.TextSecondary,
                        fontSize = 13.sp
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                LinearProgressIndicator(
                    progress = { slot.progressFraction(state.nowMs) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = accent,
                    trackColor = Color(0xFF1F2937)
                )

                if (nextSlot != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "UP NEXT at ${timeFmt.format(Date(nextSlot.startTimeMs))}: ${nextSlot.program.title} (${nextSlot.program.displaySubtitle})",
                            color = EraTvColors.TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Audio: ${state.tracksState.activeAudioLabel} · Subs: ${state.tracksState.activeSubtitleLabel}",
                            color = EraTvColors.Secondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            } else {
                Text(
                    text = "Press TV Guide (Left/Menu) to browse channels, or Up/Down to flip channels.",
                    color = EraTvColors.TextSecondary,
                    fontSize = 14.sp
                )
            }
        }
    }
}

@Composable
private fun TrackPickerOverlay(
    tracksState: PlayerTracksState,
    onSelectAudio: (TrackOption) -> Unit,
    onSelectSubtitle: (TrackOption?) -> Unit,
    onClose: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { firstFocus.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xCC090B10)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(680.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(EraTvColors.Surface)
                .border(1.dp, EraTvColors.Border, RoundedCornerShape(18.dp))
                .padding(24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Audio & Subtitles",
                        color = EraTvColors.TextPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Changes apply live without restarting playback.",
                        color = EraTvColors.TextSecondary,
                        fontSize = 13.sp
                    )
                }
                TvFilterChip(
                    label = "Done",
                    selected = true,
                    accentColor = EraTvColors.Secondary,
                    onClick = onClose,
                    modifier = Modifier.focusRequester(firstFocus)
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // Audio Column
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AUDIO TRACK",
                        color = EraTvColors.Secondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    if (tracksState.audioTracks.isEmpty()) {
                        Text(
                            text = "No alternate audio tracks in this stream.",
                            color = EraTvColors.TextSecondary,
                            fontSize = 13.sp
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 280.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(tracksState.audioTracks, key = { it.id }) { track ->
                                TvFilterChip(
                                    label = if (track.isSelected) "✓ ${track.label}" else track.label,
                                    selected = track.isSelected,
                                    accentColor = EraTvColors.Secondary,
                                    onClick = { onSelectAudio(track) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                // Subtitles Column
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "SUBTITLES",
                        color = EraTvColors.WarningAmber,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item(key = "sub_off") {
                            TvFilterChip(
                                label = if (tracksState.subtitlesDisabled) "✓ Off" else "Off",
                                selected = tracksState.subtitlesDisabled,
                                accentColor = EraTvColors.WarningAmber,
                                onClick = { onSelectSubtitle(null) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (tracksState.subtitleTracks.isEmpty()) {
                            item(key = "sub_none") {
                                Text(
                                    text = "No embedded subtitles found in this stream.",
                                    color = EraTvColors.TextSecondary,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            }
                        } else {
                            items(tracksState.subtitleTracks, key = { it.id }) { track ->
                                val active = !tracksState.subtitlesDisabled && track.isSelected
                                TvFilterChip(
                                    label = if (active) "✓ ${track.label}" else track.label,
                                    selected = active,
                                    accentColor = EraTvColors.WarningAmber,
                                    onClick = { onSelectSubtitle(track) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
