package io.github.hankhali.mytv.ui.vod

import androidx.annotation.OptIn
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import io.github.hankhali.mytv.AppContainer
import io.github.hankhali.mytv.data.api.Episode
import io.github.hankhali.mytv.data.api.StreamUrls
import io.github.hankhali.mytv.data.appCatching
import io.github.hankhali.mytv.data.db.WatchProgressEntity
import io.github.hankhali.mytv.data.repo.ActiveProfile
import io.github.hankhali.mytv.data.repo.Section
import io.github.hankhali.mytv.data.repo.VodRepository
import io.github.hankhali.mytv.player.PlayerFactory
import io.github.hankhali.mytv.player.TrackOption
import io.github.hankhali.mytv.player.selectTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class VodPlayerUi(
    val title: String = "",
    val subtitle: String? = null,
    val buffering: Boolean = true,
    val playing: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val error: String? = null,
    val next: Episode? = null,
    /** Seconds until the next episode starts by itself; null when no countdown is running. */
    val countdown: Int? = null,
    /** Finished and nothing to play next: the screen closes. */
    val ended: Boolean = false,
)

/** What is playing now. */
private data class Playing(
    val kind: String,
    val id: Long,
    val title: String,
    val poster: String?,
    val extension: String?,
    val episode: Episode? = null,
)

/** Plays one movie, or episodes of one show one after another. */
@OptIn(UnstableApi::class)
class VodPlayerViewModel(private val container: AppContainer, handle: SavedStateHandle) : ViewModel() {
    private val vod = container.vod
    private val kind: String = handle.get<String>("kind") ?: WatchProgressEntity.KIND_MOVIE
    private val firstId: Long = handle.get<Long>("id") ?: -1L
    private val seriesId: Long? = handle.get<Long>("seriesId")?.takeIf { it > 0 }
    private val fromStart: Boolean = handle.get<Boolean>("fromStart") ?: false

    private val _player = MutableStateFlow<ExoPlayer?>(null)
    val player: StateFlow<ExoPlayer?> = _player.asStateFlow()
    private val _ui = MutableStateFlow(VodPlayerUi())
    val ui: StateFlow<VodPlayerUi> = _ui.asStateFlow()
    private val _tracks = MutableStateFlow(Tracks.EMPTY)
    val tracks: StateFlow<Tracks> = _tracks.asStateFlow()

    private var active: ActiveProfile? = null
    private var current: Playing? = null
    private var showName: String? = null
    private var showPoster: String? = null
    private var episodes: List<Episode> = emptyList()
    private var countdownJob: Job? = null
    private var lastSavedAt = 0L
    /** The end was handled for what's playing now (so it isn't handled twice). */
    private var endHandled = false
    /** Ticks spent stuck at the very end: some streams never say they finished. */
    private var stuckAtEnd = 0

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            _ui.update { it.copy(buffering = state == Player.STATE_BUFFERING) }
            if (state == Player.STATE_ENDED) onEnded()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _ui.update { it.copy(playing = isPlaying) }
            if (!isPlaying) saveProgress()
        }

        override fun onPlayerError(error: PlaybackException) {
            saveProgress()
            _ui.update { it.copy(error = describe(error), buffering = false) }
        }

        override fun onTracksChanged(tracks: Tracks) {
            _tracks.value = tracks
        }
    }

    init {
        viewModelScope.launch { start() }
        viewModelScope.launch {
            while (true) {
                delay(500)
                val exo = _player.value ?: continue
                val duration = exo.duration.takeIf { it > 0 } ?: 0
                _ui.update { it.copy(positionMs = exo.currentPosition, durationMs = duration) }
                if (exo.isPlaying && System.currentTimeMillis() - lastSavedAt > SAVE_EVERY_MS) saveProgress()
                val atEnd = exo.playbackState == Player.STATE_READY && exo.playWhenReady && !exo.isPlaying &&
                    duration > 0 && exo.currentPosition >= duration - 1_500
                stuckAtEnd = if (atEnd) stuckAtEnd + 1 else 0
                if (stuckAtEnd >= 4) onEnded()
            }
        }
    }

    private suspend fun start() {
        val a = container.profiles.current() ?: run {
            _ui.update { it.copy(error = "Sign in first.", buffering = false) }
            return
        }
        active = a
        if (kind == WatchProgressEntity.KIND_MOVIE) {
            val item = vod.itemOnce(a.id, Section.MOVIES, firstId)
            val extension = item?.extension ?: appCatching { vod.movieInfo(a, firstId).extension }.getOrNull()
            play(Playing(kind, firstId, item?.name ?: "Movie", item?.poster, extension), fromStart)
        } else {
            val show = seriesId ?: return
            val info = vod.cachedSeriesInfo(a.id, show) ?: appCatching { vod.seriesInfo(a, show) }.getOrElse { e ->
                _ui.update { it.copy(error = e.message, buffering = false) }
                return
            }
            val item = vod.itemOnce(a.id, Section.SERIES, show)
            showName = info.name ?: item?.name
            showPoster = info.cover ?: item?.poster
            episodes = info.episodes
            val episode = episodes.firstOrNull { it.id == firstId } ?: run {
                _ui.update { it.copy(error = "This episode isn't on your provider's list any more.", buffering = false) }
                return
            }
            playEpisode(episode, fromStart)
        }
    }

    private suspend fun playEpisode(episode: Episode, fromStart: Boolean) {
        play(
            Playing(WatchProgressEntity.KIND_EPISODE, episode.id, episode.title, showPoster, episode.extension, episode),
            fromStart,
        )
    }

    private suspend fun play(p: Playing, fromStart: Boolean) {
        val a = active ?: return
        countdownJob?.cancel()
        current = p
        endHandled = false
        stuckAtEnd = 0
        val exo = ensurePlayer()
        val saved = vod.progressOnce(a.id, p.kind, p.id)
        // Start a few seconds early, so you see where you were.
        val start = if (!fromStart && saved != null && !saved.finished && saved.positionMs >= VodRepository.MIN_RESUME_MS) {
            (saved.positionMs - 3_000).coerceAtLeast(0)
        } else {
            0L
        }
        val url = if (p.kind == WatchProgressEntity.KIND_MOVIE) {
            StreamUrls.movie(a.credentials, p.id, p.extension)
        } else {
            StreamUrls.episode(a.credentials, p.id, p.extension)
        }
        val next = p.episode?.let { e -> episodes.getOrNull(episodes.indexOfFirst { it.id == e.id } + 1) }
        _ui.value = VodPlayerUi(
            title = if (p.episode != null) showName ?: p.title else p.title,
            subtitle = p.episode?.let { "${code(it)}  ·  ${it.title}" },
            next = next,
        )
        exo.setMediaItem(MediaItem.fromUri(url), start)
        exo.prepare()
        exo.playWhenReady = true
        lastSavedAt = System.currentTimeMillis()
    }

    private suspend fun ensurePlayer(): ExoPlayer {
        _player.value?.let { return it }
        val settings = container.settings.playerSettings.first()
        val headers = mapOf("User-Agent" to container.userAgent)
        val exo = PlayerFactory.create(container.appContext, container.streamClient, { headers }, settings)
        exo.addListener(listener)
        _player.value = exo
        return exo
    }

    fun togglePause() {
        val exo = _player.value ?: return
        if (_ui.value.error != null) return retry()
        if (exo.playbackState == Player.STATE_ENDED || endHandled) {
            countdownJob?.cancel()
            _ui.update { it.copy(countdown = null) }
            endHandled = false
            exo.seekTo(0)
            exo.play()
        } else if (exo.isPlaying) {
            exo.pause()
        } else {
            exo.play()
        }
    }

    fun seekBy(deltaMs: Long) {
        val exo = _player.value ?: return
        val duration = exo.duration.takeIf { it > 0 } ?: return
        val target = (exo.currentPosition + deltaMs).coerceIn(0, (duration - 1_000).coerceAtLeast(0))
        exo.seekTo(target)
        _ui.update { it.copy(positionMs = target) }
    }

    fun startOver() {
        endHandled = false
        _player.value?.let {
            it.seekTo(0)
            it.play()
        }
    }

    fun retry() {
        val exo = _player.value ?: return
        _ui.update { it.copy(error = null, buffering = true) }
        val position = exo.currentPosition
        exo.prepare()
        if (position > 0) exo.seekTo(position)
        exo.playWhenReady = true
    }

    fun selectTrack(type: Int, option: TrackOption?) {
        _player.value?.selectTrack(type, option)
    }

    /** Next episode now, from the start. */
    fun playNext() {
        val next = _ui.value.next ?: return
        countdownJob?.cancel()
        saveProgress()
        viewModelScope.launch { playEpisode(next, fromStart = true) }
    }

    fun cancelCountdown() {
        countdownJob?.cancel()
        _ui.update { it.copy(countdown = null, ended = true) }
    }

    private fun onEnded() {
        if (endHandled) return
        endHandled = true
        stuckAtEnd = 0
        _player.value?.pause()
        saveProgress(finishedOverride = true)
        val next = _ui.value.next
        if (next == null) {
            _ui.update { it.copy(ended = true) }
            return
        }
        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            for (left in AUTOPLAY_SECONDS downTo 1) {
                _ui.update { it.copy(countdown = left) }
                delay(1_000)
            }
            _ui.update { it.copy(countdown = null) }
            // play() cancels countdownJob, which is this coroutine: start the next episode in its own.
            countdownJob = null
            viewModelScope.launch { playEpisode(next, fromStart = true) }
        }
    }

    /** The app went to the background: pause, and remember where we were. */
    fun onStop() {
        _player.value?.pause()
        saveProgress()
    }

    private fun saveProgress(finishedOverride: Boolean = false) {
        val p = current ?: return
        val a = active ?: return
        val exo = _player.value ?: return
        val duration = exo.duration.takeIf { it > 0 } ?: return
        val position = if (finishedOverride) duration else exo.currentPosition.coerceIn(0, duration)
        lastSavedAt = System.currentTimeMillis()
        val finished = finishedOverride || position >= duration * 0.95 ||
            (duration > 20 * 60_000 && duration - position < 3 * 60_000)
        val entity = WatchProgressEntity(
            profileId = a.id,
            kind = p.kind,
            itemId = p.id,
            seriesId = if (p.kind == WatchProgressEntity.KIND_EPISODE) seriesId else null,
            season = p.episode?.season,
            episode = p.episode?.number,
            title = if (p.episode != null) "${showName ?: ""} · ${code(p.episode)}".trimStart(' ', '·') else p.title,
            poster = p.poster,
            extension = p.extension,
            positionMs = position,
            durationMs = duration,
            finished = finished,
            updatedAt = System.currentTimeMillis(),
        )
        // Saved outside the screen's scope, so leaving the player never loses the spot.
        saveScope.launch {
            withContext(NonCancellable) {
                val old = vod.progressOnce(a.id, p.kind, p.id)
                // Opening something you finished for a few seconds keeps it marked as watched.
                if (old != null && old.finished && !finished && position < VodRepository.MIN_RESUME_MS) return@withContext
                vod.saveProgress(entity)
            }
        }
    }

    private fun describe(error: PlaybackException): String {
        val http = generateSequence<Throwable>(error) { it.cause }
            .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
            .firstOrNull()
        return when {
            http?.responseCode == 404 || http?.responseCode == 410 ->
                "This video isn't on your provider's server any more."
            http != null && http.responseCode in 401..403 ->
                "Your provider refused the video. Your account may be in use on another device right now."
            http != null && http.responseCode in 500..599 ->
                "Your provider's server is having problems. Try again in a moment."
            error.errorCode in PlaybackException.ERROR_CODE_DECODING_FAILED..PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
                error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ->
                "This TV box can't play this video's format."
            else -> "We couldn't play this. Check the internet connection and try again."
        }
    }

    override fun onCleared() {
        saveProgress()
        countdownJob?.cancel()
        _player.value?.let {
            it.removeListener(listener)
            it.release()
        }
        _player.value = null
    }

    companion object {
        const val SAVE_EVERY_MS = 10_000L
        const val AUTOPLAY_SECONDS = 10
        private val saveScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
