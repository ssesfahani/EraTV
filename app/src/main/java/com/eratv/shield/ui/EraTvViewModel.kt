package com.eratv.shield.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eratv.shield.data.metadata.CatalogRepository
import com.eratv.shield.data.metadata.CinemetaClient
import com.eratv.shield.data.metadata.TmdbClient
import com.eratv.shield.data.settings.SettingsRepository
import com.eratv.shield.data.stremio.AddonTestResult
import com.eratv.shield.data.stremio.StremioAddonClient
import com.eratv.shield.model.AnimeAudioPreference
import com.eratv.shield.model.AppSettings
import com.eratv.shield.model.ChannelDirectory
import com.eratv.shield.model.Era
import com.eratv.shield.model.Genre
import com.eratv.shield.model.PreferredQuality
import com.eratv.shield.model.ScheduledProgram
import com.eratv.shield.model.SubtitlePreference
import com.eratv.shield.model.VirtualChannel
import com.eratv.shield.player.LiveTvPlayerManager
import com.eratv.shield.player.PlaybackStatus
import com.eratv.shield.player.PlayerTracksState
import com.eratv.shield.player.StreamProber
import com.eratv.shield.player.StreamSourceInfo
import com.eratv.shield.player.TrackOption
import com.eratv.shield.scheduler.ChannelSchedule
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

enum class EpgFocusZone {
    ERA_ROW,
    GENRE_ROW,
    CHANNEL_LIST
}

enum class OverlayMode {
    NONE,
    CHANNEL_OSD,
    TRACK_PICKER,
    EPG_GUIDE,
    SETTINGS
}

sealed interface TuningState {
    data object Idle : TuningState
    data object LoadingCatalog : TuningState
    data class ResolvingStream(val programTitle: String) : TuningState
    data object Ready : TuningState
    data class Intermission(
        val nextSlot: ScheduledProgram?,
        val startsAtMs: Long
    ) : TuningState
    data object MissingAddonUrl : TuningState
    data class Error(val message: String) : TuningState
}

data class EraTvUiState(
    val settings: AppSettings = AppSettings(),
    val selectedEra: Era = Era.NINETIES,
    val selectedGenre: Genre = Genre.ALL,
    val visibleChannels: List<VirtualChannel> = ChannelDirectory.channelsFor(Era.NINETIES),
    val currentChannel: VirtualChannel = ChannelDirectory.channelsFor(Era.NINETIES).first(),
    val schedulesByChannelId: Map<String, ChannelSchedule> = emptyMap(),
    val loadingChannelIds: Set<String> = emptySet(),
    val nowPlaying: ScheduledProgram? = null,
    val upNext: List<ScheduledProgram> = emptyList(),
    val nowMs: Long = System.currentTimeMillis(),
    val hasActiveStream: Boolean = false,
    val tuningState: TuningState = TuningState.Idle,
    val playbackStatus: PlaybackStatus = PlaybackStatus.Idle,
    val tracksState: PlayerTracksState = PlayerTracksState(),
    val streamSourceInfo: StreamSourceInfo = StreamSourceInfo(),
    val isPaused: Boolean = false,
    val isBehindLive: Boolean = false,
    val overlayMode: OverlayMode = OverlayMode.EPG_GUIDE,
    val lastEpgFocusZone: EpgFocusZone = EpgFocusZone.CHANNEL_LIST,
    val lastEpgFocusChannelId: String? = null,
    val isTestingAddon: Boolean = false,
    val addonTestResult: AddonTestResult? = null,
    val cacheClearedMessage: String? = null
)

class EraTvViewModel(application: Application) : AndroidViewModel(application) {

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val settingsRepository = SettingsRepository(application)
    private val tmdbClient = TmdbClient(httpClient)
    private val cinemetaClient = CinemetaClient(httpClient)
    private val catalogRepository = CatalogRepository(application, tmdbClient, cinemetaClient)
    private val stremioAddonClient = StremioAddonClient(httpClient)
    private val streamProber = StreamProber(httpClient)

    val playerManager = LiveTvPlayerManager(
        context = application,
        httpClient = httpClient,
        onProgramEnded = { advanceCurrentChannel() }
    )

    private val _uiState = MutableStateFlow(EraTvUiState())
    val uiState: StateFlow<EraTvUiState> = _uiState.asStateFlow()

    private var tuneJob: Job? = null
    private var intermissionJob: Job? = null
    private var osdAutoHideJob: Job? = null
    private var wasPlayingBeforeBackground: Boolean = false

    init {
        startClockTicker()
        observePlaybackStatus()
        initializeFromSavedSettings()
    }

    private fun startClockTicker() {
        viewModelScope.launch {
            while (true) {
                val now = System.currentTimeMillis()
                _uiState.update { state ->
                    val schedule = state.schedulesByChannelId[state.currentChannel.id]
                    val currentSlot = schedule?.nowPlaying(now)
                    val nextSlots = schedule?.upNext(now, 4).orEmpty()
                    state.copy(
                        nowMs = now,
                        nowPlaying = currentSlot ?: state.nowPlaying,
                        upNext = if (nextSlots.isNotEmpty()) nextSlots else state.upNext,
                        isBehindLive = if (state.hasActiveStream) playerManager.isBehindLive(now) else false
                    )
                }
                delay(1_000L)
            }
        }
    }

    private fun observePlaybackStatus() {
        viewModelScope.launch {
            playerManager.status.collect { status ->
                _uiState.update { it.copy(playbackStatus = status) }
            }
        }
        viewModelScope.launch {
            playerManager.tracksState.collect { tracks ->
                _uiState.update { it.copy(tracksState = tracks) }
            }
        }
        viewModelScope.launch {
            playerManager.streamSourceInfo.collect { info ->
                _uiState.update { it.copy(streamSourceInfo = info) }
            }
        }
        viewModelScope.launch {
            playerManager.isPaused.collect { paused ->
                _uiState.update { it.copy(isPaused = paused) }
            }
        }
    }

    private fun initializeFromSavedSettings() {
        viewModelScope.launch {
            val saved = settingsRepository.settingsFlow.first()
            val channels = filteredChannels(saved.selectedEra, saved.selectedGenre)
            val initialChannel = channels.firstOrNull { it.id == saved.lastChannelId }
                ?: ChannelDirectory.findById(saved.lastChannelId)?.takeIf { it.era == saved.selectedEra }
                ?: channels.first()

            _uiState.update {
                it.copy(
                    settings = saved,
                    selectedEra = saved.selectedEra,
                    selectedGenre = saved.selectedGenre,
                    visibleChannels = channels,
                    currentChannel = initialChannel,
                    hasActiveStream = false,
                    tuningState = TuningState.Idle,
                    overlayMode = OverlayMode.EPG_GUIDE,
                    lastEpgFocusZone = EpgFocusZone.CHANNEL_LIST,
                    lastEpgFocusChannelId = initialChannel.id
                )
            }

            // Load schedules for the Guide without auto-playing any stream on startup.
            prefetchEraSchedules(saved.selectedEra, saved.tmdbApiKey)
        }
    }

    fun selectEra(era: Era) {
        val genre = _uiState.value.selectedGenre
        val channels = filteredChannels(era, genre)
        _uiState.update {
            it.copy(
                selectedEra = era,
                visibleChannels = channels
            )
        }
        viewModelScope.launch {
            settingsRepository.updateSelectedEra(era)
            prefetchEraSchedules(era, _uiState.value.settings.tmdbApiKey)
        }
    }

    fun selectGenre(genre: Genre) {
        val era = _uiState.value.selectedEra
        val channels = filteredChannels(era, genre)
        _uiState.update {
            it.copy(
                selectedGenre = genre,
                visibleChannels = channels
            )
        }
        viewModelScope.launch {
            settingsRepository.updateSelectedGenre(genre)
        }
    }

    fun tuneToChannel(
        channel: VirtualChannel,
        showOsd: Boolean = true,
        forceReload: Boolean = false,
        preserveOverlay: Boolean = false
    ) {
        val currentState = _uiState.value
        val alreadyPlayingSameChannel = !forceReload &&
            currentState.hasActiveStream &&
            channel.id == currentState.currentChannel.id &&
            currentState.tuningState == TuningState.Ready &&
            (currentState.playbackStatus is PlaybackStatus.Playing ||
                currentState.playbackStatus is PlaybackStatus.Buffering)

        if (alreadyPlayingSameChannel) {
            osdAutoHideJob?.cancel()
            _uiState.update {
                it.copy(
                    overlayMode = OverlayMode.NONE,
                    lastEpgFocusZone = EpgFocusZone.CHANNEL_LIST,
                    lastEpgFocusChannelId = channel.id
                )
            }
            return
        }

        tuneJob?.cancel()
        intermissionJob?.cancel()
        val settings = currentState.settings

        val nextOverlay = if (preserveOverlay &&
            (currentState.overlayMode == OverlayMode.EPG_GUIDE ||
                currentState.overlayMode == OverlayMode.SETTINGS)
        ) {
            currentState.overlayMode
        } else if (showOsd) {
            OverlayMode.CHANNEL_OSD
        } else {
            OverlayMode.NONE
        }

        _uiState.update {
            it.copy(
                currentChannel = channel,
                hasActiveStream = true,
                tuningState = TuningState.LoadingCatalog,
                overlayMode = nextOverlay,
                lastEpgFocusZone = EpgFocusZone.CHANNEL_LIST,
                lastEpgFocusChannelId = channel.id
            )
        }

        if (nextOverlay == OverlayMode.CHANNEL_OSD) {
            scheduleOsdAutoHide()
        }

        tuneJob = viewModelScope.launch {
            settingsRepository.updateLastChannelId(channel.id)

            val schedule = loadChannelSchedule(channel, settings.tmdbApiKey)
            if (schedule.isEmpty) {
                playerManager.stop()
                _uiState.update {
                    it.copy(
                        nowPlaying = null,
                        upNext = emptyList(),
                        tuningState = TuningState.Error(
                            "No shows or movies found for ${channel.name}. Check your network or add a TMDB API key in Settings."
                        )
                    )
                }
                return@launch
            }

            val now = System.currentTimeMillis()
            val slot = schedule.nowPlaying(now)
            val next = schedule.upNext(now, 4)

            _uiState.update {
                it.copy(
                    nowPlaying = slot,
                    upNext = next
                )
            }

            if (slot == null) {
                _uiState.update { it.copy(tuningState = TuningState.Error("Schedule empty")) }
                return@launch
            }

            if (!settings.hasStremioAddon) {
                playerManager.stop()
                _uiState.update { it.copy(tuningState = TuningState.MissingAddonUrl) }
                return@launch
            }

            _uiState.update { it.copy(tuningState = TuningState.ResolvingStream(slot.program.title)) }

            val isAnime = channel.primaryGenre == Genre.ANIME
            val candidateStreams = stremioAddonClient.resolveStreams(
                rawAddonUrl = settings.stremioAddonUrl,
                program = slot.program,
                preferredQuality = settings.preferredQuality,
                isAnime = isAnime,
                animeAudioPreference = settings.animeAudioPreference
            )

            if (candidateStreams.isEmpty()) {
                playerManager.stop()
                _uiState.update {
                    it.copy(
                        tuningState = TuningState.Error(
                            "No cached TorBox streams returned for ${slot.program.title} (${slot.program.stremioVideoId})."
                        )
                    )
                }
                return@launch
            }

            // Probe top candidates in parallel to verify real audio/subtitle tracks & skip placeholders.
            val probeCacheKey = "${slot.program.stremioVideoId}:$isAnime:${settings.animeAudioPreference.id}"
            val streams = streamProber.probeAndRank(
                cacheKey = probeCacheKey,
                candidates = candidateStreams,
                expectedDurationMs = slot.durationMs,
                isAnime = isAnime,
                animeAudioPreference = settings.animeAudioPreference
            )

            _uiState.update { it.copy(tuningState = TuningState.Ready) }
            playerManager.playScheduledProgram(
                slot = slot,
                streams = streams,
                isAnime = isAnime,
                animeAudioPreference = settings.animeAudioPreference,
                subtitlePreference = settings.subtitlePreference
            )
        }
    }

    fun channelUp() {
        val list = _uiState.value.visibleChannels
        if (list.isEmpty()) return
        val idx = list.indexOfFirst { it.id == _uiState.value.currentChannel.id }
        val next = if (idx == -1) list.first() else list[(idx + 1) % list.size]
        tuneToChannel(next, showOsd = true)
    }

    fun channelDown() {
        val list = _uiState.value.visibleChannels
        if (list.isEmpty()) return
        val idx = list.indexOfFirst { it.id == _uiState.value.currentChannel.id }
        val prev = if (idx == -1) list.first() else list[(idx - 1 + list.size) % list.size]
        tuneToChannel(prev, showOsd = true)
    }

    fun retryCurrentChannel() {
        tuneToChannel(_uiState.value.currentChannel, showOsd = true, forceReload = true)
    }

    fun setOverlayMode(mode: OverlayMode) {
        osdAutoHideJob?.cancel()
        _uiState.update { it.copy(overlayMode = mode, cacheClearedMessage = null) }
        if (mode == OverlayMode.CHANNEL_OSD) {
            scheduleOsdAutoHide()
        } else if (mode == OverlayMode.EPG_GUIDE) {
            prefetchEraSchedules(_uiState.value.selectedEra, _uiState.value.settings.tmdbApiKey)
        }
    }

    fun rememberEpgFocus(zone: EpgFocusZone, channelId: String? = null) {
        _uiState.update {
            it.copy(
                lastEpgFocusZone = zone,
                lastEpgFocusChannelId = channelId ?: it.lastEpgFocusChannelId
            )
        }
    }

    fun closeGuideIfStreamActive() {
        if (_uiState.value.hasActiveStream) {
            setOverlayMode(OverlayMode.NONE)
        }
    }

    fun switchToNextStream() {
        intermissionJob?.cancel()
        if (playerManager.switchToNextStream()) {
            _uiState.update { it.copy(tuningState = TuningState.Ready) }
            if (_uiState.value.overlayMode == OverlayMode.CHANNEL_OSD) {
                scheduleOsdAutoHide()
            }
        }
    }

    fun togglePlayPause() {
        if (!_uiState.value.hasActiveStream) return
        val nowPaused = playerManager.togglePlayPause()
        _uiState.update {
            it.copy(
                isPaused = nowPaused,
                isBehindLive = if (nowPaused) true else playerManager.isBehindLive(System.currentTimeMillis()),
                overlayMode = OverlayMode.CHANNEL_OSD
            )
        }
        if (nowPaused) {
            osdAutoHideJob?.cancel()
        } else {
            scheduleOsdAutoHide()
        }
    }

    fun onAppBackgrounded() {
        val state = _uiState.value
        wasPlayingBeforeBackground = state.hasActiveStream && !state.isPaused
        playerManager.pauseForBackground()
    }

    fun onAppForegrounded() {
        if (wasPlayingBeforeBackground && _uiState.value.hasActiveStream) {
            wasPlayingBeforeBackground = false
            jumpToLive()
        }
    }

    fun jumpToLive() {
        if (!_uiState.value.hasActiveStream) return
        val now = System.currentTimeMillis()
        val schedule = _uiState.value.schedulesByChannelId[_uiState.value.currentChannel.id]
        val liveSlot = schedule?.nowPlaying(now)
        val playingSlot = _uiState.value.nowPlaying

        // If the show ended while paused and a different program is now airing live, tune to the new program.
        if (liveSlot != null && playingSlot != null && liveSlot.program.id != playingSlot.program.id) {
            tuneToChannel(_uiState.value.currentChannel, showOsd = true, forceReload = true)
            return
        }

        playerManager.jumpToLive()
        _uiState.update {
            it.copy(
                isPaused = false,
                isBehindLive = false
            )
        }
        scheduleOsdAutoHide()
    }

    fun selectAudioTrack(option: TrackOption) {
        playerManager.selectAudioTrack(option)
    }

    fun selectSubtitleTrack(option: TrackOption?) {
        playerManager.selectSubtitleTrack(option)
    }

    fun saveSettings(
        stremioAddonUrl: String,
        tmdbApiKey: String,
        preferredQuality: PreferredQuality,
        animeAudioPreference: AnimeAudioPreference,
        subtitlePreference: SubtitlePreference,
        showWatermark: Boolean
    ) {
        viewModelScope.launch {
            val previousKey = _uiState.value.settings.tmdbApiKey
            settingsRepository.updateStremioAddonUrl(stremioAddonUrl)
            settingsRepository.updateTmdbApiKey(tmdbApiKey)
            settingsRepository.updatePreferredQuality(preferredQuality)
            settingsRepository.updateAnimeAudioPreference(animeAudioPreference)
            settingsRepository.updateSubtitlePreference(subtitlePreference)
            settingsRepository.updateShowWatermark(showWatermark)

            val updated = _uiState.value.settings.copy(
                stremioAddonUrl = stremioAddonUrl.trim(),
                tmdbApiKey = tmdbApiKey.trim(),
                preferredQuality = preferredQuality,
                animeAudioPreference = animeAudioPreference,
                subtitlePreference = subtitlePreference,
                showChannelWatermark = showWatermark
            )
            _uiState.update { it.copy(settings = updated, overlayMode = OverlayMode.EPG_GUIDE) }

            if (previousKey != updated.tmdbApiKey) {
                prefetchEraSchedules(updated.selectedEra, updated.tmdbApiKey)
            }
            if (_uiState.value.hasActiveStream) {
                tuneToChannel(_uiState.value.currentChannel, showOsd = true, forceReload = true)
            }
        }
    }

    fun testAddonConnection(rawUrl: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingAddon = true, addonTestResult = null) }
            val result = stremioAddonClient.testAddon(rawUrl)
            _uiState.update { it.copy(isTestingAddon = false, addonTestResult = result) }
        }
    }

    fun clearCatalogCache() {
        viewModelScope.launch {
            catalogRepository.clearCache()
            _uiState.update {
                it.copy(
                    schedulesByChannelId = emptyMap(),
                    cacheClearedMessage = "Catalog cache cleared. Schedules will reload fresh."
                )
            }
            prefetchEraSchedules(_uiState.value.selectedEra, _uiState.value.settings.tmdbApiKey)
        }
    }

    private fun advanceCurrentChannel() {
        intermissionJob?.cancel()
        intermissionJob = viewModelScope.launch {
            val state = _uiState.value
            val channel = state.currentChannel
            val finishedSlot = state.nowPlaying
            val now = System.currentTimeMillis()
            val schedule = state.schedulesByChannelId[channel.id]
            val liveSlot = schedule?.nowPlaying(now)

            // If the video file ended earlier than the scheduled slot end time (e.g. 22m file in a 24m slot),
            // do NOT reload the same finished episode in a loop — show a broadcast intermission countdown
            // until the next deterministic show starts.
            if (finishedSlot != null && liveSlot != null && liveSlot.program.id == finishedSlot.program.id) {
                val waitMs = (finishedSlot.endTimeMs - now).coerceAtLeast(1_500L)
                val nextSlot = schedule.upNext(now, 1).firstOrNull()
                playerManager.stop(clearSources = false)
                _uiState.update {
                    it.copy(
                        tuningState = TuningState.Intermission(
                            nextSlot = nextSlot,
                            startsAtMs = finishedSlot.endTimeMs
                        )
                    )
                }
                delay(waitMs + 500L)
                if (_uiState.value.currentChannel.id == channel.id && _uiState.value.hasActiveStream) {
                    tuneToChannel(channel, showOsd = true, forceReload = true, preserveOverlay = true)
                }
            } else {
                delay(400L)
                if (_uiState.value.currentChannel.id == channel.id && _uiState.value.hasActiveStream) {
                    tuneToChannel(channel, showOsd = true, forceReload = true, preserveOverlay = true)
                }
            }
        }
    }

    private fun scheduleOsdAutoHide() {
        osdAutoHideJob?.cancel()
        osdAutoHideJob = viewModelScope.launch {
            delay(5_500L)
            if (_uiState.value.overlayMode == OverlayMode.CHANNEL_OSD) {
                _uiState.update { it.copy(overlayMode = OverlayMode.NONE) }
            }
        }
    }

    private fun prefetchEraSchedules(era: Era, tmdbApiKey: String) {
        val channels = ChannelDirectory.channelsFor(era)
        channels.forEach { channel ->
            if (!_uiState.value.schedulesByChannelId.containsKey(channel.id)) {
                viewModelScope.launch {
                    loadChannelSchedule(channel, tmdbApiKey)
                }
            }
        }
    }

    private suspend fun loadChannelSchedule(
        channel: VirtualChannel,
        tmdbApiKey: String
    ): ChannelSchedule {
        _uiState.update { it.copy(loadingChannelIds = it.loadingChannelIds + channel.id) }
        val schedule = catalogRepository.getSchedule(channel, tmdbApiKey)
        _uiState.update {
            it.copy(
                loadingChannelIds = it.loadingChannelIds - channel.id,
                schedulesByChannelId = it.schedulesByChannelId + (channel.id to schedule)
            )
        }
        return schedule
    }

    private fun filteredChannels(era: Era, genre: Genre): List<VirtualChannel> {
        val all = ChannelDirectory.channelsFor(era)
        val filtered = all.filter { it.matchesGenre(genre) }
        return filtered.ifEmpty { all }
    }

    override fun onCleared() {
        super.onCleared()
        playerManager.release()
    }
}
