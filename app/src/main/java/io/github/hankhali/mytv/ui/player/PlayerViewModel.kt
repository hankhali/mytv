package io.github.hankhali.mytv.ui.player

import androidx.annotation.OptIn
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import io.github.hankhali.mytv.AppContainer
import io.github.hankhali.mytv.data.api.EpgEntry
import io.github.hankhali.mytv.data.api.StreamUrls
import io.github.hankhali.mytv.data.appCatching
import io.github.hankhali.mytv.data.db.LiveStreamEntity
import io.github.hankhali.mytv.data.repo.ALL_CATEGORIES
import io.github.hankhali.mytv.data.repo.ActiveProfile
import io.github.hankhali.mytv.player.PlayerFactory
import io.github.hankhali.mytv.player.TrackOption
import io.github.hankhali.mytv.player.selectTrack
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlayerUiState(
    val channel: LiveStreamEntity? = null,
    val index: Int = 0,
    val count: Int = 0,
    val epg: List<EpgEntry> = emptyList(),
    val buffering: Boolean = true,
    val error: String? = null,
)

/**
 * Live playback. Tries the .m3u8 (HLS) stream first and falls back to .ts once if it fails
 * (or the other way round when the account only allows .ts).
 */
@OptIn(UnstableApi::class)
class PlayerViewModel(private val container: AppContainer, savedState: SavedStateHandle) : ViewModel() {

    private val startStreamId: Long = savedState.get<Long>("streamId") ?: -1L
    private val categoryId: String = savedState.get<String>("categoryId")?.takeIf { it.isNotEmpty() } ?: ALL_CATEGORIES

    private val _ui = MutableStateFlow(PlayerUiState())
    val ui: StateFlow<PlayerUiState> = _ui.asStateFlow()

    private val _player = MutableStateFlow<ExoPlayer?>(null)
    val player: StateFlow<ExoPlayer?> = _player.asStateFlow()

    private val _tracks = MutableStateFlow(Tracks.EMPTY)
    val tracks: StateFlow<Tracks> = _tracks.asStateFlow()

    private var active: ActiveProfile? = null
    private var channels: List<LiveStreamEntity> = emptyList()
    private var index = 0
    private var preferredExt = "m3u8"
    private var currentExt = "m3u8"
    private var triedFallback = false
    private var reconnects = 0
    private var stoppedInBackground = false
    private var zapJob: Job? = null
    private var epgJob: Job? = null

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState != Player.STATE_IDLE) {
                _ui.update { it.copy(buffering = playbackState == Player.STATE_BUFFERING) }
            }
            if (playbackState == Player.STATE_READY) reconnects = 0
            // A live stream should never end; when it does the server dropped us, so reconnect.
            if (playbackState == Player.STATE_ENDED) reconnect()
        }

        override fun onPlayerError(error: PlaybackException) = handleError(error)

        override fun onTracksChanged(tracks: Tracks) {
            _tracks.value = tracks
        }
    }

    init {
        viewModelScope.launch {
            val profile = container.profiles.current()
            if (profile == null) {
                _ui.update { it.copy(error = "No account is selected.", buffering = false) }
                return@launch
            }
            active = profile

            val formats = profile.profile.allowedFormats.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            preferredExt = if (formats.isNotEmpty() && "m3u8" !in formats && "ts" in formats) "ts" else "m3u8"

            var list = container.live.channelsOnce(profile.id, categoryId)
            if (list.none { it.streamId == startStreamId }) {
                container.live.channel(profile.id, startStreamId)?.let { list = listOf(it) + list }
            }
            channels = list
            index = list.indexOfFirst { it.streamId == startStreamId }.coerceAtLeast(0)

            val settings = container.settings.playerSettings.first()
            val exo = PlayerFactory.create(container.appContext, container.streamClient, container.userAgent, settings)
            exo.addListener(listener)
            _player.value = exo

            if (channels.isEmpty()) {
                _ui.update { it.copy(error = "This channel is no longer available.", buffering = false) }
                return@launch
            }
            playCurrent()
        }
    }

    private fun playCurrent(extension: String = preferredExt) {
        val exo = _player.value ?: return
        val profile = active ?: return
        val channel = channels.getOrNull(index) ?: return
        currentExt = extension
        if (extension == preferredExt) triedFallback = false

        val item = MediaItem.Builder()
            .setUri(StreamUrls.live(profile.credentials, channel.streamId, extension))
            .setMimeType(if (extension == "m3u8") MimeTypes.APPLICATION_M3U8 else MimeTypes.VIDEO_MP2T)
            .build()
        exo.setMediaItem(item)
        exo.prepare()
        exo.playWhenReady = true

        _ui.update {
            it.copy(
                channel = channel,
                index = index,
                count = channels.size,
                error = null,
                buffering = true,
                epg = if (it.channel?.streamId == channel.streamId) it.epg else emptyList(),
            )
        }
        viewModelScope.launch { container.settings.setLastChannel(profile.id, channel.streamId, categoryId) }
        loadEpg(channel)
    }

    /**
     * Channel up/down. The name shows straight away, but the stream only opens once you stop
     * pressing, so quick zapping doesn't use up the account's connections.
     */
    fun zap(delta: Int) {
        if (channels.size < 2) return
        index = (index + delta).mod(channels.size)
        val channel = channels[index]
        _ui.update { it.copy(channel = channel, index = index, epg = emptyList(), error = null, buffering = true) }
        _player.value?.stop()
        epgJob?.cancel()
        zapJob?.cancel()
        zapJob = viewModelScope.launch {
            delay(ZAP_DELAY_MS)
            playCurrent()
        }
    }

    fun retry() {
        reconnects = 0
        triedFallback = false
        playCurrent(preferredExt)
    }

    fun selectTrack(type: Int, option: TrackOption?) {
        _player.value?.selectTrack(type, option)
    }

    /** The app went to the background: close the stream so it doesn't hold a connection. */
    fun onStop() {
        zapJob?.cancel()
        _player.value?.let {
            it.stop()
            stoppedInBackground = true
        }
    }

    fun onStart() {
        if (stoppedInBackground) {
            stoppedInBackground = false
            playCurrent(currentExt)
        }
    }

    private fun handleError(error: PlaybackException) {
        val exo = _player.value ?: return
        if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
            exo.seekToDefaultPosition()
            exo.prepare()
            return
        }
        if (!triedFallback) {
            triedFallback = true
            playCurrent(if (currentExt == "m3u8") "ts" else "m3u8")
            return
        }
        _ui.update { it.copy(error = describe(error), buffering = false) }
    }

    private fun reconnect() {
        if (reconnects >= MAX_RECONNECTS) {
            _ui.update { it.copy(error = "The stream stopped and couldn't be restarted.", buffering = false) }
            return
        }
        reconnects++
        viewModelScope.launch {
            delay(1_000)
            playCurrent(currentExt)
        }
    }

    private fun describe(error: PlaybackException): String {
        val http = generateSequence<Throwable>(error) { it.cause }
            .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
            .firstOrNull()
        val maxConnections = active?.profile?.maxConnections
        return when {
            http != null && (http.responseCode == 401 || http.responseCode == 403) ->
                "The provider refused this channel. Your account may be in use on another device" +
                    (maxConnections?.let { " (it allows $it connection${if (it == 1) "" else "s"})" } ?: "") + "."
            http != null && http.responseCode == 404 -> "This channel isn't available right now."
            http != null -> "The stream server answered with error ${http.responseCode}."
            error.errorCode in 2000..2999 -> "Lost the connection to the stream. Check your internet connection."
            error.errorCode in 3000..3999 -> "This stream sent data the player couldn't read."
            error.errorCode in 4000..4999 -> "This channel's video format can't be played on this device."
            else -> "This channel won't play right now."
        }
    }

    private fun loadEpg(channel: LiveStreamEntity) {
        epgJob?.cancel()
        val profile = active ?: return
        epgJob = viewModelScope.launch {
            while (isActive) {
                val entries = appCatching { container.live.nowNext(profile, channel.streamId) }.getOrDefault(emptyList())
                _ui.update { if (it.channel?.streamId == channel.streamId) it.copy(epg = entries) else it }
                delay(60_000)
            }
        }
    }

    override fun onCleared() {
        zapJob?.cancel()
        epgJob?.cancel()
        _player.value?.let {
            it.removeListener(listener)
            it.release()
        }
        _player.value = null
    }

    private companion object {
        const val ZAP_DELAY_MS = 400L
        const val MAX_RECONNECTS = 3
    }
}
