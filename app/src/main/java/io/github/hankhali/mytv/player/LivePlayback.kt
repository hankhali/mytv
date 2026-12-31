package io.github.hankhali.mytv.player

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.annotation.OptIn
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
import io.github.hankhali.mytv.data.api.UserAgents
import io.github.hankhali.mytv.data.api.StreamUrls
import io.github.hankhali.mytv.data.appCatching
import io.github.hankhali.mytv.data.db.LiveStreamEntity
import io.github.hankhali.mytv.data.playlist.StreamLink
import io.github.hankhali.mytv.data.repo.ActiveProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlaybackState(
    val channel: LiveStreamEntity? = null,
    /** The channels up/down moves through (the category it was started from). */
    val list: List<LiveStreamEntity> = emptyList(),
    val categoryId: String? = null,
    val index: Int = 0,
    val epg: List<EpgEntry> = emptyList(),
    val buffering: Boolean = false,
    val error: String? = null,
)

/**
 * One live player shared by the small preview and full screen, so switching between them never
 * reopens the stream (which would use a second connection on the account).
 *
 * Tries the .m3u8 (HLS) stream first and falls back to .ts once if it fails (or the other way
 * round when the account only allows .ts). Reconnects a few times when the server drops us.
 */
@OptIn(UnstableApi::class)
class LivePlayback(private val container: AppContainer, private val scope: CoroutineScope) {

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val _player = MutableStateFlow<ExoPlayer?>(null)
    val player: StateFlow<ExoPlayer?> = _player.asStateFlow()

    private val _tracks = MutableStateFlow(Tracks.EMPTY)
    val tracks: StateFlow<Tracks> = _tracks.asStateFlow()

    private var active: ActiveProfile? = null
    private var preferredExt = "m3u8"
    private var currentExt = "m3u8"
    private var triedFallback = false
    private var reconnects = 0
    private var stoppedInBackground = false
    private var zapJob: Job? = null
    /** Headers sent with every stream request; changed per channel. Read on the player's loader threads. */
    @Volatile private var requestHeaders: Map<String, String> = mapOf("User-Agent" to container.userAgent)
    /** Free channels: every link we know, the one being tried, and whether it was retried as VLC. */
    private var links: List<String> = emptyList()
    private var linkIndex = 0
    private var triedAsVlc = false

    /** For a provider channel that was refused: the player name being tried, and the ones already tried. */
    private var streamAgent: String? = null
    private var agentsTriedFor: Long? = null
    private val agentsTried = mutableSetOf<String>()
    /** A free channel that failed; hidden once the person moves on, so the cursor isn't pulled away. */
    private var pendingBroken: Pair<Long, Long>? = null
    private var epgJob: Job? = null

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState != Player.STATE_IDLE) {
                _state.update { it.copy(buffering = playbackState == Player.STATE_BUFFERING) }
            }
            if (playbackState == Player.STATE_READY) {
                reconnects = 0
                val playing = _state.value.channel
                val profile = active
                if (playing?.url != null && profile != null) {
                    scope.launch { appCatching { container.live.markWorking(profile.id, playing.streamId) } }
                }
                // Another player name got through where mytv's own was refused: keep using it.
                if (playing?.url == null) streamAgent?.let(UserAgents::use)
            }
            // A live stream should never end; when it does the server dropped us, so reconnect.
            if (playbackState == Player.STATE_ENDED) reconnect()
        }

        override fun onPlayerError(error: PlaybackException) = handleError(error)

        override fun onTracksChanged(tracks: Tracks) {
            _tracks.value = tracks
        }
    }

    /** Plays [channel], with up/down moving through [list]. */
    fun play(profile: ActiveProfile, channel: LiveStreamEntity, list: List<LiveStreamEntity>, categoryId: String?) {
        active = profile
        val formats = profile.profile.allowedFormats.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        preferredExt = if (formats.isNotEmpty() && "m3u8" !in formats && "ts" in formats) "ts" else "m3u8"
        val channels = if (list.any { it.streamId == channel.streamId }) list else listOf(channel) + list
        val index = channels.indexOfFirst { it.streamId == channel.streamId }.coerceAtLeast(0)
        _state.update { it.copy(list = channels, categoryId = categoryId, index = index) }
        zapJob?.cancel()
        scope.launch {
            ensurePlayer()
            playCurrent()
        }
    }

    fun isPlaying(streamId: Long): Boolean = _state.value.channel?.streamId == streamId && _player.value != null

    private suspend fun ensurePlayer(): ExoPlayer {
        _player.value?.let { return it }
        val settings = container.settings.playerSettings.first()
        val exo = PlayerFactory.create(container.appContext, container.streamClient, { requestHeaders }, settings)
        exo.addListener(listener)
        _player.value = exo
        return exo
    }

    private fun playCurrent(extension: String = preferredExt) {
        val exo = _player.value ?: return
        val profile = active ?: return
        val s = _state.value
        val channel = s.list.getOrNull(s.index) ?: return
        currentExt = extension
        if (extension == preferredExt) triedFallback = false

        commitBroken(except = channel.streamId)
        val direct = channel.url
        if (direct != null) {
            links = direct.split('\n').filter { it.isNotBlank() }
            linkIndex = 0
            triedAsVlc = false
            playLink()
        } else {
            if (agentsTriedFor != channel.streamId) {
                agentsTriedFor = channel.streamId
                agentsTried.clear()
                streamAgent = null
            }
            requestHeaders = mapOf("User-Agent" to (streamAgent ?: container.userAgent))
            val item = MediaItem.Builder()
                .setUri(StreamUrls.live(profile.credentials, channel.streamId, extension))
                .setMimeType(if (extension == "m3u8") MimeTypes.APPLICATION_M3U8 else MimeTypes.VIDEO_MP2T)
                .build()
            exo.setMediaItem(item)
            exo.prepare()
            exo.playWhenReady = true
        }

        _state.update {
            it.copy(
                channel = channel,
                error = null,
                buffering = true,
                epg = if (it.channel?.streamId == channel.streamId) it.epg else emptyList(),
            )
        }
        scope.launch { container.settings.setLastChannel(profile.id, channel.streamId, s.categoryId) }
        loadEpg(channel)
    }

    /** Opens the current free-channel link with the headers it needs. */
    private fun playLink() {
        val exo = _player.value ?: return
        val link = links.getOrNull(linkIndex) ?: return
        val (url, headers) = StreamLink.decode(link)
        val agent = when {
            triedAsVlc -> VLC_USER_AGENT
            else -> headers["User-Agent"] ?: container.userAgent
        }
        requestHeaders = headers + ("User-Agent" to agent)
        val item = MediaItem.Builder()
            .setUri(url)
            // The player works out the format, except HLS links without ".m3u8" in them.
            .apply { if (".m3u8" in url.lowercase()) setMimeType(MimeTypes.APPLICATION_M3U8) }
            .build()
        exo.setMediaItem(item)
        exo.prepare()
        exo.playWhenReady = true
    }

    /**
     * A free link failed: some servers refuse apps they don't know, so a refused link is tried once
     * more as the VLC player; then the channel's other links are tried. False when none are left.
     */
    private fun tryNextLink(error: PlaybackException): Boolean {
        val http = generateSequence<Throwable>(error) { it.cause }
            .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
            .firstOrNull()
        val refused = http != null && http.responseCode in 400..499 && http.responseCode != 404 && http.responseCode != 410
        val ownAgent = StreamLink.decode(links.getOrNull(linkIndex).orEmpty()).second.containsKey("User-Agent")
        if (refused && !triedAsVlc && !ownAgent) {
            triedAsVlc = true
            playLink()
            return true
        }
        if (linkIndex + 1 < links.size) {
            linkIndex++
            triedAsVlc = false
            _state.update { it.copy(buffering = true, error = null) }
            playLink()
            return true
        }
        return false
    }

    /**
     * Channel up/down. The name shows straight away, but the stream only opens once you stop
     * pressing, so quick zapping doesn't use up the account's connections.
     */
    fun zap(delta: Int) {
        val s = _state.value
        if (s.list.size < 2) return
        val index = (s.index + delta).mod(s.list.size)
        _state.update { it.copy(index = index, channel = s.list[index], epg = emptyList(), error = null, buffering = true) }
        _player.value?.stop()
        epgJob?.cancel()
        zapJob?.cancel()
        zapJob = scope.launch {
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
        val exo = _player.value ?: return
        if (_state.value.channel != null) {
            exo.stop()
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
        val channel = _state.value.channel
        val profile = active
        if (channel?.url != null && profile != null) {
            if (tryNextLink(error)) return
            if (!isOnline()) {
                // The box's internet is down, not the channel: keep it in the list.
                _state.update { it.copy(error = "No internet connection. Check the TV box's Wi-Fi or cable, then press OK to try again.", buffering = false) }
                return
            }
            // Free links have no .ts/.m3u8 twin to fall back to. Hide this one so the list stays usable.
            pendingBroken = profile.id to channel.streamId
            _state.update {
                it.copy(
                    error = "This free channel isn't working right now, so we've hidden it from the list. " +
                        "Press ▲ or ▼ for another channel.",
                    buffering = false,
                )
            }
            return
        }
        if (!triedFallback) {
            triedFallback = true
            playCurrent(if (currentExt == "m3u8") "ts" else "m3u8")
            return
        }
        if (looksRefused(error)) {
            // Some providers only serve apps they recognise. Try the other common player names.
            agentsTried += streamAgent ?: container.userAgent
            val next = UserAgents.candidates().firstOrNull { it !in agentsTried }
            if (next != null) {
                streamAgent = next
                playCurrent(currentExt)
                return
            }
        }
        _state.update { it.copy(error = describe(error), buffering = false) }
    }

    private fun reconnect() {
        if (reconnects >= MAX_RECONNECTS) {
            _state.update { it.copy(error = "The channel stopped and couldn't be restarted. Try again.", buffering = false) }
            return
        }
        reconnects++
        scope.launch {
            delay(1_000)
            playCurrent(currentExt)
        }
    }

    /** True when Android reports a working internet connection. */
    private fun isOnline(): Boolean {
        val cm = container.appContext.getSystemService(ConnectivityManager::class.java) ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    /** A refusal, or an answer that isn't video (often a web page): what a provider gives apps it won't serve. */
    private fun looksRefused(error: PlaybackException): Boolean {
        val http = generateSequence<Throwable>(error) { it.cause }
            .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
            .firstOrNull()
        return when {
            http != null -> http.responseCode in setOf(400, 401, 403, 405, 406, 451, 503)
            else -> error.errorCode in 1000..1999 || error.errorCode in 3000..3999
        }
    }

    private fun describe(error: PlaybackException): String {
        val http = generateSequence<Throwable>(error) { it.cause }
            .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
            .firstOrNull()
        val maxConnections = active?.profile?.maxConnections
        return when {
            http != null && (http.responseCode == 401 || http.responseCode == 403) ->
                "Your provider didn't allow this channel. Your login may be in use on another TV" +
                    (maxConnections?.let { " (it allows $it at a time)" } ?: "") + "."
            http != null && http.responseCode == 404 -> "This channel isn't available right now."
            http != null -> "Your provider's service is having problems with this channel. Try again later."
            error.errorCode in 2000..2999 -> "Lost the connection. Check the internet and try again."
            error.errorCode in 4000..4999 -> "This channel uses a picture format this TV box can't play."
            error.errorCode in 3000..3999 ->
                "Your provider sent back something that isn't video. Usually this means your internet is blocking " +
                    "your provider, or your provider has moved to a new address. Ask your provider."
            else -> "This channel won't play right now. Try again, or pick another channel."
        }
    }

    private fun loadEpg(channel: LiveStreamEntity) {
        epgJob?.cancel()
        val profile = active ?: return
        epgJob = scope.launch {
            while (isActive) {
                val entries = appCatching { container.live.nowNext(profile, channel.streamId) }.getOrDefault(emptyList())
                _state.update { if (it.channel?.streamId == channel.streamId) it.copy(epg = entries) else it }
                delay(60_000)
            }
        }
    }

    private fun commitBroken(except: Long? = null) {
        val (profileId, streamId) = pendingBroken ?: return
        if (streamId == except) return
        pendingBroken = null
        scope.launch { appCatching { container.live.markBroken(profileId, streamId) } }
    }

    fun release() {
        commitBroken()
        zapJob?.cancel()
        epgJob?.cancel()
        _player.value?.let {
            it.removeListener(listener)
            it.release()
        }
        _player.value = null
    }

    private companion object {
        /** What VLC sends; many free stream servers accept it when they refuse unknown apps. */
        const val VLC_USER_AGENT = "VLC/3.0.20 LibVLC/3.0.20"
        const val ZAP_DELAY_MS = 400L
        const val MAX_RECONNECTS = 3
    }
}
