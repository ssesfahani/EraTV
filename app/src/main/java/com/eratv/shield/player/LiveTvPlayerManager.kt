package com.eratv.shield.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.eratv.shield.data.stremio.ResolvedStream
import com.eratv.shield.model.ScheduledProgram
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient

sealed interface PlaybackStatus {
    data object Idle : PlaybackStatus
    data class Buffering(val streamLabel: String) : PlaybackStatus
    data class Playing(val stream: ResolvedStream) : PlaybackStatus
    data class Error(val message: String) : PlaybackStatus
}

/**
 * Manages Media3 ExoPlayer for simulated live TV playback:
 * - Deterministically seeks to (nowMs - slot.startTimeMs) so playback lands at the exact live point.
 * - Automatically falls back across ranked TorBox/Stremio streams on playback errors.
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
                }
                Player.STATE_ENDED -> {
                    onProgramEnded()
                }
                Player.STATE_IDLE -> Unit
            }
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
        // Always prefer English audio tracks on multi-audio / dual-audio files (e.g. anime MKVs).
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setPreferredAudioLanguages("en", "eng")
            .setPreferredTextLanguages("en", "eng")
            .build()
        exoPlayer.addListener(playerListener)
    }

    fun playScheduledProgram(slot: ScheduledProgram, streams: List<ResolvedStream>) {
        activeSlot = slot
        activeStreams = streams
        currentStreamIndex = 0

        if (streams.isEmpty()) {
            exoPlayer.stop()
            _status.value = PlaybackStatus.Error("No playable TorBox streams found for ${slot.program.title}")
            return
        }

        startStreamAtLivePosition(slot, streams[0])
    }

    private fun startStreamAtLivePosition(slot: ScheduledProgram, stream: ResolvedStream) {
        _status.value = PlaybackStatus.Buffering(stream.label)

        if (stream.requestHeaders.isNotEmpty()) {
            okHttpDataSourceFactory.setDefaultRequestProperties(stream.requestHeaders)
        } else {
            okHttpDataSourceFactory.setDefaultRequestProperties(emptyMap())
        }

        // Recompute live seek offset right before starting so resolution latency is accounted for.
        val liveSeekMs = slot.seekPositionMs(System.currentTimeMillis())

        val mediaItem = MediaItem.fromUri(stream.url)
        exoPlayer.setMediaItem(mediaItem, liveSeekMs)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    fun stop() {
        exoPlayer.stop()
        _status.value = PlaybackStatus.Idle
    }

    fun release() {
        exoPlayer.removeListener(playerListener)
        exoPlayer.release()
    }
}
