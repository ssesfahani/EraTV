package com.eratv.shield.ui

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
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
import com.eratv.shield.model.VirtualChannel
import com.eratv.shield.player.PlaybackStatus
import com.eratv.shield.player.PlayerTracksState
import com.eratv.shield.player.TrackOption
import com.eratv.shield.ui.components.BroadcastActionButton
import com.eratv.shield.ui.components.DrawerOptionRow
import com.eratv.shield.ui.components.NetworkLogo
import com.eratv.shield.ui.theme.EraTvColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LiveTvScreen(viewModel: EraTvViewModel) {
    val state by viewModel.uiState.collectAsState()

    // Back button never exits the app — only the Shield TV Home button exits.
    // EPG_GUIDE handles its own hierarchical Back (Channel -> Genre -> Era -> Close).
    BackHandler(enabled = state.overlayMode != OverlayMode.EPG_GUIDE) {
        when (state.overlayMode) {
            OverlayMode.SETTINGS -> viewModel.setOverlayMode(OverlayMode.EPG_GUIDE)
            OverlayMode.CHANNEL_OSD -> viewModel.setOverlayMode(OverlayMode.NONE)
            OverlayMode.TRACK_PICKER -> viewModel.setOverlayMode(OverlayMode.NONE)
            OverlayMode.NONE -> viewModel.setOverlayMode(OverlayMode.EPG_GUIDE)
            OverlayMode.EPG_GUIDE -> Unit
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

        // Authentic Broadcast TV Corner Bug (translucent real network logo, zero box/border)
        if (state.hasActiveStream && state.settings.showChannelWatermark && state.overlayMode == OverlayMode.NONE) {
            BroadcastCornerBug(
                channel = state.currentChannel,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(horizontal = 36.dp, vertical = 28.dp)
            )
        }

        // Minimalist Paused Indicator when OSD is hidden
        if (state.hasActiveStream && state.isPaused && state.overlayMode == OverlayMode.NONE) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(horizontal = 36.dp, vertical = 28.dp)
                    .background(Color(0xB306070A))
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "PAUSED  ·  PRESS OK FOR CONTROLS",
                    color = EraTvColors.WarningAmber,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp
                )
            }
        }

        // Center Status Overlay when Tuning / Buffering / Intermission / Missing Addon / Error
        if (state.overlayMode == OverlayMode.NONE || state.overlayMode == OverlayMode.CHANNEL_OSD) {
            TuningStatusOverlay(
                state = state,
                onOpenGuide = { viewModel.setOverlayMode(OverlayMode.EPG_GUIDE) },
                onOpenSettings = { viewModel.setOverlayMode(OverlayMode.SETTINGS) },
                onRetry = { viewModel.retryCurrentChannel() },
                onNextSource = { viewModel.switchToNextStream() },
                onNextChannel = { viewModel.channelUp() },
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // Broadcast Lower-Third Channel Info OSD
        if (state.overlayMode == OverlayMode.CHANNEL_OSD) {
            ChannelInfoOsd(
                state = state,
                onOpenGuide = { viewModel.setOverlayMode(OverlayMode.EPG_GUIDE) },
                onTogglePlayPause = { viewModel.togglePlayPause() },
                onJumpToLive = { viewModel.jumpToLive() },
                onNextSource = { viewModel.switchToNextStream() },
                onOpenTrackPicker = { viewModel.setOverlayMode(OverlayMode.TRACK_PICKER) },
                onNextChannel = { viewModel.channelUp() },
                onOpenSettings = { viewModel.setOverlayMode(OverlayMode.SETTINGS) },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        // Right-Hand Slide-Over Glass Drawer for Audio & Subtitles
        if (state.overlayMode == OverlayMode.TRACK_PICKER) {
            TrackPickerDrawer(
                tracksState = state.tracksState,
                onSelectAudio = viewModel::selectAudioTrack,
                onSelectSubtitle = viewModel::selectSubtitleTrack,
                onClose = { viewModel.setOverlayMode(OverlayMode.NONE) }
            )
        }

        // Classic Broadcast EPG TV Guide Overlay
        if (state.overlayMode == OverlayMode.EPG_GUIDE) {
            EpgGuideOverlay(
                state = state,
                onSelectEra = viewModel::selectEra,
                onSelectGenre = viewModel::selectGenre,
                onTuneChannel = { viewModel.tuneToChannel(it, showOsd = true) },
                onRememberFocus = viewModel::rememberEpgFocus,
                onOpenSettings = { viewModel.setOverlayMode(OverlayMode.SETTINGS) },
                onCloseGuide = { viewModel.closeGuideIfStreamActive() }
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
private fun BroadcastCornerBug(
    channel: VirtualChannel,
    modifier: Modifier = Modifier
) {
    NetworkLogo(
        channel = channel,
        height = 28.dp,
        maxWidth = 96.dp,
        forceMonochromeWhite = true,
        alpha = 0.52f,
        modifier = modifier
    )
}

@Composable
private fun TuningStatusOverlay(
    state: EraTvUiState,
    onOpenGuide: () -> Unit,
    onOpenSettings: () -> Unit,
    onRetry: () -> Unit,
    onNextSource: () -> Unit,
    onNextChannel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = Color(state.currentChannel.accentHex)

    when (val tuning = state.tuningState) {
        TuningState.Idle -> Unit
        is TuningState.Intermission -> {
            val remainingSec = ((tuning.startsAtMs - state.nowMs) / 1_000L).coerceAtLeast(0L)
            val mins = remainingSec / 60L
            val secs = remainingSec % 60L
            val countdown = "%d:%02d".format(mins, secs)

            Column(
                modifier = modifier
                    .background(Color(0xEB06070A))
                    .padding(horizontal = 44.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                NetworkLogo(channel = state.currentChannel, height = 28.dp, maxWidth = 96.dp)
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "UP NEXT IN $countdown",
                    color = accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = tuning.nextSlot?.program?.title ?: state.currentChannel.name,
                    color = EraTvColors.TextPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                tuning.nextSlot?.program?.displaySubtitle?.let { subtitle ->
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = subtitle,
                        color = EraTvColors.TextSecondary,
                        fontSize = 13.sp
                    )
                }
                Spacer(modifier = Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (state.streamSourceInfo.hasAlternates) {
                        BroadcastActionButton(
                            label = "Next Source (${state.streamSourceInfo.displayBadge})",
                            selected = false,
                            accentColor = EraTvColors.WarningAmber,
                            onClick = onNextSource
                        )
                    }
                    BroadcastActionButton(
                        label = "TV Guide",
                        selected = true,
                        accentColor = EraTvColors.Secondary,
                        onClick = onOpenGuide
                    )
                    BroadcastActionButton(
                        label = "Next Channel",
                        onClick = onNextChannel
                    )
                }
            }
        }
        is TuningState.LoadingCatalog -> {
            MinimalTuningIndicator(
                channel = state.currentChannel,
                accent = accent,
                headline = "TUNING ${state.currentChannel.name.uppercase()}",
                detail = "Loading ${state.currentChannel.era.displayName} schedule…",
                showSpinner = true,
                modifier = modifier
            )
        }
        is TuningState.ResolvingStream -> {
            MinimalTuningIndicator(
                channel = state.currentChannel,
                accent = accent,
                headline = tuning.programTitle,
                detail = "Probing TorBox sources for best audio & subs…",
                showSpinner = true,
                modifier = modifier
            )
        }
        is TuningState.MissingAddonUrl -> {
            Column(
                modifier = modifier
                    .background(Color(0xE606070A))
                    .padding(horizontal = 36.dp, vertical = 28.dp),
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
                    text = "Your deterministic ${state.currentChannel.era.displayName} lineup is ready.",
                    color = EraTvColors.TextSecondary,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(18.dp))
                BroadcastActionButton(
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
                    .background(Color(0xEB06070A))
                    .padding(horizontal = 36.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Signal Unavailable  ·  CH ${state.currentChannel.number}",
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
                Spacer(modifier = Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (state.streamSourceInfo.hasAlternates) {
                        BroadcastActionButton(
                            label = "Next Source (${state.streamSourceInfo.displayBadge})",
                            selected = true,
                            accentColor = EraTvColors.WarningAmber,
                            onClick = onNextSource
                        )
                    }
                    BroadcastActionButton(
                        label = "Retry",
                        selected = !state.streamSourceInfo.hasAlternates,
                        accentColor = EraTvColors.Secondary,
                        onClick = onRetry
                    )
                    BroadcastActionButton(
                        label = "Next Channel",
                        onClick = onNextChannel
                    )
                    BroadcastActionButton(
                        label = "Settings",
                        onClick = onOpenSettings
                    )
                }
            }
        }
        TuningState.Ready -> {
            when (val playback = state.playbackStatus) {
                is PlaybackStatus.Buffering -> {
                    MinimalTuningIndicator(
                        channel = state.currentChannel,
                        accent = accent,
                        headline = state.nowPlaying?.program?.title ?: state.currentChannel.name,
                        detail = "Buffering  ·  ${playback.streamLabel}",
                        showSpinner = true,
                        modifier = modifier
                    )
                }
                is PlaybackStatus.Error -> {
                    Column(
                        modifier = modifier
                            .background(Color(0xEB06070A))
                            .padding(horizontal = 36.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Stream Error  ·  CH ${state.currentChannel.number}",
                            color = EraTvColors.TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = playback.message,
                            color = EraTvColors.TextSecondary,
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (state.streamSourceInfo.hasAlternates) {
                                BroadcastActionButton(
                                    label = "Next Source (${state.streamSourceInfo.displayBadge})",
                                    selected = true,
                                    accentColor = EraTvColors.WarningAmber,
                                    onClick = onNextSource
                                )
                            }
                            BroadcastActionButton(
                                label = "TV Guide",
                                selected = !state.streamSourceInfo.hasAlternates,
                                accentColor = EraTvColors.Secondary,
                                onClick = onOpenGuide
                            )
                            BroadcastActionButton(
                                label = "Next Channel",
                                onClick = onNextChannel
                            )
                        }
                    }
                }
                else -> Unit
            }
        }
    }
}

@Composable
private fun MinimalTuningIndicator(
    channel: VirtualChannel,
    accent: Color,
    headline: String,
    detail: String,
    showSpinner: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .background(Color(0xD906070A))
            .padding(horizontal = 28.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showSpinner) {
            CircularProgressIndicator(
                color = accent,
                strokeWidth = 2.dp,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(18.dp))
        }
        NetworkLogo(channel = channel, height = 22.dp, maxWidth = 64.dp)
        Spacer(modifier = Modifier.width(16.dp))
        Column {
            Text(
                text = headline,
                color = EraTvColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = detail,
                color = EraTvColors.TextSecondary,
                fontSize = 12.sp
            )
        }
    }
}

/**
 * Broadcast-grade lower-third overlay — borderless cinema gradient scrim rising from the bottom.
 */
@Composable
private fun ChannelInfoOsd(
    state: EraTvUiState,
    onOpenGuide: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onJumpToLive: () -> Unit,
    onNextSource: () -> Unit,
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
    val playPauseFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching {
            if (state.isPaused) {
                playPauseFocusRequester.requestFocus()
            } else {
                guideFocusRequester.requestFocus()
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color(0xB306070A),
                        Color(0xF206070A)
                    )
                )
            )
            .padding(start = 48.dp, end = 48.dp, top = 56.dp, bottom = 32.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top Row: Network Logo + Channel Info + Action Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    NetworkLogo(channel = channel, height = 24.dp, maxWidth = 76.dp)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val statusColor = if (state.isPaused || state.isBehindLive) {
                            EraTvColors.WarningAmber
                        } else {
                            EraTvColors.LiveRed
                        }
                        val statusWord = when {
                            state.isPaused -> "PAUSED"
                            state.isBehindLive -> "BEHIND LIVE"
                            else -> "LIVE"
                        }
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Text(
                            text = "$statusWord  ·  CH ${channel.number}  ·  ${channel.name.uppercase()}",
                            color = EraTvColors.TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BroadcastActionButton(
                        label = "Guide",
                        selected = true,
                        accentColor = EraTvColors.Secondary,
                        onClick = onOpenGuide,
                        modifier = Modifier.focusRequester(guideFocusRequester)
                    )
                    if (state.streamSourceInfo.hasAlternates) {
                        BroadcastActionButton(
                            label = "Next Source (${state.streamSourceInfo.displayBadge})",
                            onClick = onNextSource
                        )
                    }
                    BroadcastActionButton(
                        label = "Audio & Subs",
                        onClick = onOpenTrackPicker
                    )
                    BroadcastActionButton(
                        label = "Next Ch",
                        onClick = onNextChannel
                    )
                    BroadcastActionButton(
                        label = "Settings",
                        onClick = onOpenSettings
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (slot != null) {
                Text(
                    text = slot.program.title,
                    color = EraTvColors.TextPrimary,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = slot.program.displaySubtitle,
                        color = EraTvColors.TextSecondary,
                        fontSize = 14.sp
                    )
                    val remainingMin = (slot.remainingMs(state.nowMs) / 60_000L).coerceAtLeast(0L)
                    Text(
                        text = "${timeFmt.format(Date(slot.startTimeMs))} – ${timeFmt.format(Date(slot.endTimeMs))}  ·  ${remainingMin}m left",
                        color = EraTvColors.TextSecondary,
                        fontSize = 13.sp
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Inline Transport & Seek Bar Row: Circular Play/Pause · Progress Bar · Jump to Live
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CircularPlayPauseButton(
                        isPaused = state.isPaused,
                        onClick = onTogglePlayPause,
                        modifier = Modifier.focusRequester(playPauseFocusRequester)
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(3.dp)
                            .background(Color(0x2EFFFFFF))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(slot.progressFraction(state.nowMs))
                                .fillMaxHeight()
                                .background(accent)
                        )
                    }

                    if (state.isPaused || state.isBehindLive) {
                        BroadcastActionButton(
                            label = "● Jump to Live",
                            selected = true,
                            accentColor = EraTvColors.LiveRed,
                            onClick = onJumpToLive
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = nextSlot?.let {
                            "UP NEXT  ${timeFmt.format(Date(it.startTimeMs))}  ·  ${it.program.title}"
                        }.orEmpty(),
                        color = EraTvColors.TextMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(
                        text = "Audio: ${state.tracksState.activeAudioLabel}   ·   Subs: ${state.tracksState.activeSubtitleLabel}",
                        color = EraTvColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

/**
 * Circular Play/Pause transport button docked alongside the seek bar.
 */
@Composable
private fun CircularPlayPauseButton(
    isPaused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(
                when {
                    isFocused -> Color.White
                    isPaused -> EraTvColors.WarningAmber.copy(alpha = 0.25f)
                    else -> Color(0x22FFFFFF)
                }
            )
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
            contentDescription = if (isPaused) "Play" else "Pause",
            tint = when {
                isFocused -> Color(0xFF06070A)
                isPaused -> EraTvColors.WarningAmber
                else -> Color.White
            },
            modifier = Modifier.size(22.dp)
        )
    }
}

/**
 * Right-hand slide-over glass drawer for instant Audio & Subtitle switching.
 */
@Composable
private fun TrackPickerDrawer(
    tracksState: PlayerTracksState,
    onSelectAudio: (TrackOption) -> Unit,
    onSelectSubtitle: (TrackOption?) -> Unit,
    onClose: () -> Unit
) {
    val closeFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { closeFocus.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x66000000))
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(380.dp)
                .background(Color(0xF20B0D13))
        ) {
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(EraTvColors.Hairline)
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 28.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "AUDIO & SUBTITLES",
                        color = EraTvColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp
                    )
                    BroadcastActionButton(
                        label = "Done",
                        selected = true,
                        accentColor = EraTvColors.Secondary,
                        onClick = onClose,
                        modifier = Modifier.focusRequester(closeFocus)
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))
                HorizontalDivider(color = EraTvColors.Hairline)
                Spacer(modifier = Modifier.height(16.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    item(key = "hdr_audio") {
                        Text(
                            text = "AUDIO",
                            color = EraTvColors.TextMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    }
                    if (tracksState.audioTracks.isEmpty()) {
                        item(key = "empty_audio") {
                            Text(
                                text = "Default stream audio",
                                color = EraTvColors.TextSecondary,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                    } else {
                        items(tracksState.audioTracks, key = { it.id }) { track ->
                            DrawerOptionRow(
                                label = track.label,
                                selected = track.isSelected,
                                accentColor = EraTvColors.Secondary,
                                onClick = { onSelectAudio(track) }
                            )
                        }
                    }

                    item(key = "div_subs") {
                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = EraTvColors.Hairline)
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "SUBTITLES",
                            color = EraTvColors.TextMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    }

                    item(key = "sub_off") {
                        DrawerOptionRow(
                            label = "Off",
                            selected = tracksState.subtitlesDisabled,
                            accentColor = EraTvColors.WarningAmber,
                            onClick = { onSelectSubtitle(null) }
                        )
                    }

                    if (tracksState.subtitleTracks.isEmpty()) {
                        item(key = "empty_subs") {
                            Text(
                                text = "No embedded subtitles in this stream",
                                color = EraTvColors.TextMuted,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                    } else {
                        items(tracksState.subtitleTracks, key = { it.id }) { track ->
                            DrawerOptionRow(
                                label = track.label,
                                selected = !tracksState.subtitlesDisabled && track.isSelected,
                                accentColor = EraTvColors.WarningAmber,
                                onClick = { onSelectSubtitle(track) }
                            )
                        }
                    }
                }
            }
        }
    }
}
