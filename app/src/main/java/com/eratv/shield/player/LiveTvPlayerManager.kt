package com.eratv.shield.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.eratv.shield.data.stremio.ResolvedStream
import com.eratv.shield.model.AnimeAudioPreference
import com.eratv.shield.model.ScheduledProgram
import com.eratv.shield.model.SubtitlePreference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import java.util.Locale

sealed interface PlaybackStatus {
    data object Idle : PlaybackStatus
    data class Buffering(val streamLabel: String) : PlaybackStatus
    data class Playing(val stream: ResolvedStream) : PlaybackStatus
    data class Error(val message: String) : PlaybackStatus
}

data class TrackOption(
    val id: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val languageCode: String?,
    val isSelected: Boolean
)

data class StreamSourceInfo(
    val currentIndex: Int = 0,
    val totalCount: Int = 0,
    val currentLabel: String = ""
) {
    val hasAlternates: Boolean
        get() = totalCount > 1

    val displayBadge: String
        get() = if (totalCount > 0) "${currentIndex + 1}/$totalCount" else ""
}

data class PlayerTracksState(
    val audioTracks: List<TrackOption> = emptyList(),
    val subtitleTracks: List<TrackOption> = emptyList(),
    val subtitlesDisabled: Boolean = false
) {
    val activeAudioLabel: String
        get() = audioTracks.firstOrNull { it.isSelected }?.label ?: "Default"

    val activeSubtitleLabel: String
        get() = if (subtitlesDisabled) {
            "Off"
        } else {
            subtitleTracks.firstOrNull { it.isSelected }?.label ?: "Off"
        }
}

/**
 * Manages Media3 ExoPlayer for simulated live TV playback:
 * - Deterministically seeks to (nowMs - slot.startTimeMs) so playback lands at the exact live point.
 * - Automatically falls back across ranked TorBox/Stremio streams on playback errors.
 * - Exposes live audio & subtitle tracks and supports instant switching without restarting playback.
 * - Signals [onProgramEnded] when a show finishes so the channel seamlessly advances to the next slot.
 */
@OptIn(UnstableApi::class)
class LiveTvPlayerManager(
    context: Context,
    httpClient: OkHttpClient,
    private val onProgramEnded: () -> Unit
) {
    private val okHttpDataSourceFactory = OkHttpDataSource.Factory(httpClient)
        .setUserAgent("EraTV/1.0 (NVIDIA Shield TV)")

    val exoPlayer: ExoPlayer = ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(okHttpDataSourceFactory))
        .build()

    private val _status = MutableStateFlow<PlaybackStatus>(PlaybackStatus.Idle)
    val status: StateFlow<PlaybackStatus> = _status.asStateFlow()

    private val _tracksState = MutableStateFlow(PlayerTracksState())
    val tracksState: StateFlow<PlayerTracksState> = _tracksState.asStateFlow()

    private val _streamSourceInfo = MutableStateFlow(StreamSourceInfo())
    val streamSourceInfo: StateFlow<StreamSourceInfo> = _streamSourceInfo.asStateFlow()

    private val _isPaused = MutableStateFlow(false)
    val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()

    private var activeSlot: ScheduledProgram? = null
    private var activeStreams: List<ResolvedStream> = emptyList()
    private var currentStreamIndex: Int = 0

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    val label = activeStreams.getOrNull(currentStreamIndex)?.label ?: "Stream"
                    _status.value = PlaybackStatus.Buffering(label)
                }
                Player.STATE_READY -> {
                    val stream = activeStreams.getOrNull(currentStreamIndex)
                    if (stream != null) {
                        _status.value = PlaybackStatus.Playing(stream)
                    }
                    refreshTracks(exoPlayer.currentTracks)
                }
                Player.STATE_ENDED -> {
                    val slot = activeSlot
                    val mediaDurationMs = exoPlayer.duration
                    // If a stream is under 2 minutes for a >5-minute show (e.g. TorBox's 10s green
                    // "torrent is downloading" placeholder video), skip to the next source instead
                    // of treating it as the end of the episode.
                    val isPlaceholderVideo = slot != null &&
                        slot.durationMs > 5 * 60_000L &&
                        mediaDurationMs in 1L until 120_000L

                    if (isPlaceholderVideo) {
                        val nextIdx = currentStreamIndex + 1
                        if (nextIdx < activeStreams.size) {
                            currentStreamIndex = nextIdx
                            startStreamAtLivePosition(slot!!, activeStreams[nextIdx])
                        } else {
                            _status.value = PlaybackStatus.Error(
                                "Stream is not cached on TorBox yet. Try Next Source or another channel."
                            )
                        }
                    } else {
                        onProgramEnded()
                    }
                }
                Player.STATE_IDLE -> Unit
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            refreshTracks(tracks)
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            _isPaused.value = !playWhenReady
        }

        override fun onPlayerError(error: PlaybackException) {
            val nextIdx = currentStreamIndex + 1
            val slot = activeSlot
            if (slot != null && nextIdx < activeStreams.size) {
                currentStreamIndex = nextIdx
                startStreamAtLivePosition(slot, activeStreams[nextIdx])
            } else {
                _status.value = PlaybackStatus.Error(
                    error.localizedMessage ?: "Playback failed on all available streams"
                )
            }
        }
    }

    init {
        exoPlayer.addListener(playerListener)
    }

    fun applyLanguagePreferences(
        isAnime: Boolean,
        animeAudioPreference: AnimeAudioPreference,
        subtitlePreference: SubtitlePreference
    ) {
        val builder = exoPlayer.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)

        val preferJapanese = isAnime && animeAudioPreference == AnimeAudioPreference.JAPANESE_SUB
        if (preferJapanese) {
            builder.setPreferredAudioLanguages("ja", "jpn", "en", "eng")
        } else {
            builder.setPreferredAudioLanguages("en", "eng")
        }

        when (subtitlePreference) {
            SubtitlePreference.OFF -> {
                builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            }
            SubtitlePreference.ALWAYS_ON -> {
                builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                builder.setPreferredTextLanguages("en", "eng")
            }
            SubtitlePreference.AUTO -> {
                if (preferJapanese) {
                    builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    builder.setPreferredTextLanguages("en", "eng")
                } else {
                    builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                }
            }
        }

        exoPlayer.trackSelectionParameters = builder.build()
        refreshTracks(exoPlayer.currentTracks)
    }

    fun selectAudioTrack(option: TrackOption) {
        val groups = exoPlayer.currentTracks.groups
        val group = groups.getOrNull(option.groupIndex) ?: return
        if (group.type != C.TRACK_TYPE_AUDIO) return

        val override = TrackSelectionOverride(group.mediaTrackGroup, listOf(option.trackIndex))
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .addOverride(override)
            .build()
        refreshTracks(exoPlayer.currentTracks)
    }

    fun selectSubtitleTrack(option: TrackOption?) {
        val builder = exoPlayer.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)

        if (option == null) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            val group = exoPlayer.currentTracks.groups.getOrNull(option.groupIndex)
            if (group != null && group.type == C.TRACK_TYPE_TEXT) {
                builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                builder.addOverride(
                    TrackSelectionOverride(group.mediaTrackGroup, listOf(option.trackIndex))
                )
            }
        }

        exoPlayer.trackSelectionParameters = builder.build()
        refreshTracks(exoPlayer.currentTracks)
    }

    fun playScheduledProgram(
        slot: ScheduledProgram,
        streams: List<ResolvedStream>,
        isAnime: Boolean,
        animeAudioPreference: AnimeAudioPreference,
        subtitlePreference: SubtitlePreference
    ) {
        activeSlot = slot
        activeStreams = streams
        currentStreamIndex = 0

        applyLanguagePreferences(isAnime, animeAudioPreference, subtitlePreference)

        if (streams.isEmpty()) {
            exoPlayer.stop()
            _streamSourceInfo.value = StreamSourceInfo()
            _isPaused.value = false
            _status.value = PlaybackStatus.Error("No playable TorBox streams found for ${slot.program.title}")
            return
        }

        startStreamAtLivePosition(slot, streams[0])
    }

    fun switchToNextStream(): Boolean {
        val slot = activeSlot ?: return false
        if (activeStreams.size <= 1) return false
        currentStreamIndex = (currentStreamIndex + 1) % activeStreams.size
        startStreamAtLivePosition(slot, activeStreams[currentStreamIndex])
        return true
    }

    fun togglePlayPause(): Boolean {
        if (activeSlot == null) return false
        val newPlayWhenReady = !exoPlayer.playWhenReady
        exoPlayer.playWhenReady = newPlayWhenReady
        _isPaused.value = !newPlayWhenReady
        return !newPlayWhenReady
    }

    fun setPaused(paused: Boolean) {
        if (activeSlot == null) return
        exoPlayer.playWhenReady = !paused
        _isPaused.value = paused
    }

    fun pauseForBackground() {
        exoPlayer.playWhenReady = false
    }

    fun jumpToLive() {
        val slot = activeSlot ?: return
        val liveSeekMs = slot.seekPositionMs(System.currentTimeMillis())
        exoPlayer.seekTo(liveSeekMs)
        exoPlayer.playWhenReady = true
        _isPaused.value = false
    }

    fun isBehindLive(nowMs: Long): Boolean {
        val slot = activeSlot ?: return false
        if (_isPaused.value) return true
        val livePos = slot.seekPositionMs(nowMs)
        val currentPos = exoPlayer.currentPosition
        return kotlin.math.abs(livePos - currentPos) > 12_000L
    }

    private fun startStreamAtLivePosition(slot: ScheduledProgram, stream: ResolvedStream) {
        _status.value = PlaybackStatus.Buffering(stream.label)
        _streamSourceInfo.value = StreamSourceInfo(
            currentIndex = currentStreamIndex,
            totalCount = activeStreams.size,
            currentLabel = stream.label
        )
        _isPaused.value = false

        if (stream.requestHeaders.isNotEmpty()) {
            okHttpDataSourceFactory.setDefaultRequestProperties(stream.requestHeaders)
        } else {
            okHttpDataSourceFactory.setDefaultRequestProperties(emptyMap())
        }

        val liveSeekMs = slot.seekPositionMs(System.currentTimeMillis())

        val mediaItem = MediaItem.fromUri(stream.url)
        exoPlayer.setMediaItem(mediaItem, liveSeekMs)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    private fun refreshTracks(tracks: Tracks) {
        val audio = mutableListOf<TrackOption>()
        val subs = mutableListOf<TrackOption>()
        val subsDisabled = C.TRACK_TYPE_TEXT in exoPlayer.trackSelectionParameters.disabledTrackTypes

        tracks.groups.forEachIndexed { groupIdx, group ->
            when (group.type) {
                C.TRACK_TYPE_AUDIO -> {
                    for (trackIdx in 0 until group.length) {
                        if (!group.isTrackSupported(trackIdx)) continue
                        val fmt = group.getTrackFormat(trackIdx)
                        audio += TrackOption(
                            id = "a:$groupIdx:$trackIdx",
                            groupIndex = groupIdx,
                            trackIndex = trackIdx,
                            label = formatTrackLabel(fmt.language, fmt.label, fmt.channelCount, audio.size + 1),
                            languageCode = fmt.language,
                            isSelected = group.isTrackSelected(trackIdx)
                        )
                    }
                }
                C.TRACK_TYPE_TEXT -> {
                    for (trackIdx in 0 until group.length) {
                        if (!group.isTrackSupported(trackIdx)) continue
                        val fmt = group.getTrackFormat(trackIdx)
                        subs += TrackOption(
                            id = "s:$groupIdx:$trackIdx",
                            groupIndex = groupIdx,
                            trackIndex = trackIdx,
                            label = formatTrackLabel(fmt.language, fmt.label, -1, subs.size + 1),
                            languageCode = fmt.language,
                            isSelected = !subsDisabled && group.isTrackSelected(trackIdx)
                        )
                    }
                }
            }
        }

        _tracksState.value = PlayerTracksState(
            audioTracks = audio,
            subtitleTracks = subs,
            subtitlesDisabled = subsDisabled || subs.none { it.isSelected }
        )
    }

    private fun formatTrackLabel(
        languageCode: String?,
        rawLabel: String?,
        channelCount: Int,
        fallbackIndex: Int
    ): String {
        val langName = languageCode
            ?.takeIf { it.isNotBlank() && !it.equals("und", ignoreCase = true) }
            ?.let { code ->
                Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH)
                    .takeIf { it.isNotBlank() && !it.equals(code, ignoreCase = true) }
                    ?: code.uppercase(Locale.ENGLISH)
            }

        val cleanLabel = rawLabel?.trim()?.takeIf { it.isNotBlank() }
        val base = when {
            langName != null && cleanLabel != null && !cleanLabel.equals(langName, ignoreCase = true) ->
                "$langName ($cleanLabel)"
            langName != null -> langName
            cleanLabel != null -> cleanLabel
            else -> "Track $fallbackIndex"
        }

        return when (channelCount) {
            6 -> "$base · 5.1"
            8 -> "$base · 7.1"
            2 -> "$base · 2.0"
            else -> base
        }
    }

    fun stop(clearSources: Boolean = true) {
        exoPlayer.stop()
        _status.value = PlaybackStatus.Idle
        _tracksState.value = PlayerTracksState()
        if (clearSources) {
            _streamSourceInfo.value = StreamSourceInfo()
        }
        _isPaused.value = false
    }

    fun release() {
        exoPlayer.removeListener(playerListener)
        exoPlayer.release()
    }
}
