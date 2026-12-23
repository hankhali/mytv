package io.github.hankhali.mytv.ui.live

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.hankhali.mytv.AppContainer
import io.github.hankhali.mytv.data.api.EpgEntry
import io.github.hankhali.mytv.data.appCatching
import io.github.hankhali.mytv.data.db.LiveCategoryEntity
import io.github.hankhali.mytv.data.db.LiveStreamEntity
import io.github.hankhali.mytv.data.repo.ALL_CATEGORIES
import io.github.hankhali.mytv.data.repo.FAVOURITES
import io.github.hankhali.mytv.data.repo.ActiveProfile
import io.github.hankhali.mytv.player.LivePlayback
import io.github.hankhali.mytv.player.TrackOption
import io.github.hankhali.mytv.util.startWithNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

data class CategoryItem(val id: String, val name: String)

data class LiveUiState(
    /** Null until loaded. Always starts with "All channels". */
    val categories: List<CategoryItem>? = null,
    val selectedCategoryId: String? = null,
    /** Null until loaded. */
    val channels: List<LiveStreamEntity>? = null,
    val lastSync: Long? = null,
    val refreshing: Boolean = false,
    val refreshError: String? = null,
    /** The channel that should get the cursor when the screen opens (the last one watched). */
    val focusTargetId: Long? = null,
    /** Channels saved to Favourites, to mark them with a heart. */
    val favouriteIds: Set<Long> = emptySet(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class LiveViewModel(private val container: AppContainer, savedState: SavedStateHandle) : ViewModel() {
    private val profiles = container.profiles
    private val live = container.live

    /** Set when opened from "Continue watching": start playing this channel full screen. */
    private val autoPlayId: Long? = savedState.get<Long>("play")?.takeIf { it > 0 }
    private val autoPlayCategory: String? = savedState.get<String>("categoryId")?.takeIf { it.isNotEmpty() }

    val playback = LivePlayback(container, viewModelScope)

    private val active = MutableStateFlow<ActiveProfile?>(null)
    private val selectedCategory = MutableStateFlow<String?>(null)
    private val refreshing = MutableStateFlow(false)
    private val refreshError = MutableStateFlow<String?>(null)
    private val focusTarget = MutableStateFlow<Long?>(null)
    private var autoSelectedAll = false

    /** "What's on now" per channel, filled in as rows come into view. A null value means "no guide". */
    private val _nowOn = MutableStateFlow<Map<Long, EpgEntry?>>(emptyMap())
    val nowOn: StateFlow<Map<Long, EpgEntry?>> = _nowOn.asStateFlow()
    private val nowRequested = HashSet<Long>()
    private val guideLimit = Semaphore(3)

    /** True when the screen should open straight into full screen. */
    private val _startFullscreen = MutableStateFlow(autoPlayId != null)
    val startFullscreen: StateFlow<Boolean> = _startFullscreen.asStateFlow()

    private val categories: Flow<List<LiveCategoryEntity>> =
        active.filterNotNull().flatMapLatest { live.categories(it.id) }

    /**
     * Favourites always come first. Free channels list "All channels" last: thousands of channels
     * from A to Z is a poor first view.
     */
    private val categoryItems: Flow<List<CategoryItem>?> =
        combine(active.filterNotNull(), categories) { profile, list ->
            val favourites = CategoryItem(FAVOURITES, "Favourites")
            val all = CategoryItem(ALL_CATEGORIES, "All channels")
            val items = list.map { CategoryItem(it.categoryId, it.name) }
            listOf(favourites) + if (profile.profile.isPlaylist) items + all else listOf(all) + items
        }.startWithNull()

    private val favouriteIds: Flow<Set<Long>> =
        active.filterNotNull().flatMapLatest { live.favouriteIds(it.id) }.onStart { emit(emptySet()) }

    private val channels: Flow<List<LiveStreamEntity>?> =
        combine(active.filterNotNull(), selectedCategory.filterNotNull()) { a, c -> a.id to c }
            .distinctUntilChanged()
            .flatMapLatest { (profileId, categoryId) -> live.channels(profileId, categoryId).startWithNull() }
            .onStart { emit(null) }

    private val lastSync: Flow<Long?> =
        active.filterNotNull().flatMapLatest { live.lastSync(it.id) }.onStart { emit(null) }

    val state: StateFlow<LiveUiState> =
        combine(
            combine(categoryItems, channels, selectedCategory) { a, b, c -> Triple(a, b, c) },
            lastSync,
            refreshing,
            refreshError,
            combine(focusTarget, favouriteIds) { t, f -> t to f },
        ) { (cats, chans, selected), sync, r, e, (target, favs) ->
            LiveUiState(
                categories = cats,
                selectedCategoryId = selected,
                channels = chans,
                lastSync = sync,
                refreshing = r,
                refreshError = e,
                focusTargetId = target,
                favouriteIds = favs,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LiveUiState())

    init {
        viewModelScope.launch {
            val profile = profiles.current()
            if (profile == null) {
                refreshError.value = "No login is selected. Go back and choose one."
                return@launch
            }
            // Open on the last channel watched, in the category it was watched from.
            val last = container.settings.lastChannel(profile.id).first()
            focusTarget.value = autoPlayId ?: last?.streamId
            // Free channels open on a country (the viewer's own first), never on the A-Z list of everything.
            val remembered = last?.categoryId?.takeUnless { profile.profile.isPlaylist && it == ALL_CATEGORIES }
            selectedCategory.value = autoPlayCategory ?: remembered
            active.value = profile

            if (autoPlayId != null) {
                val category = autoPlayCategory ?: ALL_CATEGORIES
                val list = live.channelsOnce(profile.id, category)
                val channel = list.firstOrNull { it.streamId == autoPlayId } ?: live.channel(profile.id, autoPlayId)
                if (channel != null) {
                    playback.play(profile, channel, list, category)
                } else {
                    _startFullscreen.value = false
                }
            }
            // Cached channels show at once; this fetches the current list from the server behind them.
            refresh(force = false)
        }
        viewModelScope.launch {
            categories.collect { pickDefaultCategory(it) }
        }
    }

    private fun pickDefaultCategory(list: List<LiveCategoryEntity>) {
        val current = selectedCategory.value
        if (list.isEmpty()) {
            if (current == null) {
                selectedCategory.value = ALL_CATEGORIES
                autoSelectedAll = true
            }
            return
        }
        val missing = current != null && current != ALL_CATEGORIES && current != FAVOURITES &&
            list.none { it.categoryId == current }
        if (current == null || missing || (current == ALL_CATEGORIES && autoSelectedAll)) {
            selectedCategory.value = list.first().categoryId
            autoSelectedAll = false
        }
    }

    /** Adds or removes the channel from Favourites; [onDone] gets true when it was added. */
    fun toggleFavourite(stream: LiveStreamEntity, onDone: (Boolean) -> Unit) {
        val profile = active.value ?: return
        viewModelScope.launch { onDone(live.toggleFavourite(profile.id, stream.streamId)) }
    }

    fun selectCategory(id: String) {
        if (selectedCategory.value != id) {
            selectedCategory.value = id
            autoSelectedAll = false
        }
    }

    fun refresh(force: Boolean = true) {
        val profile = active.value ?: return
        if (refreshing.value) return
        refreshing.value = true
        refreshError.value = null
        viewModelScope.launch {
            appCatching { live.refresh(profile, force = force) }
                .onSuccess { if (force) clearGuide() }
                .onFailure { refreshError.value = it.message }
            refreshing.value = false
        }
    }

    /** Plays [channel] in the preview (or full screen), with up/down moving through the current category. */
    fun play(channel: LiveStreamEntity) {
        val profile = active.value ?: return
        val list = state.value.channels.orEmpty()
        playback.play(profile, channel, list, selectedCategory.value ?: ALL_CATEGORIES)
    }

    /** Switches to another channel from the list shown over the video, keeping that list for up/down. */
    fun playFromOverlay(channel: LiveStreamEntity) {
        val profile = active.value ?: return
        val s = playback.state.value
        playback.play(profile, channel, s.list, s.categoryId)
    }

    fun selectTrack(type: Int, option: TrackOption?) = playback.selectTrack(type, option)

    /** The channel to switch to when nobody's watching. */
    suspend fun idleChannel(): LiveStreamEntity? {
        val profile = active.value ?: return null
        return live.findQuranChannel(profile.id)
    }

    /** Nobody pressed a button for a long time: play [channel], with up/down moving through its category. */
    fun playIdleChannel(channel: LiveStreamEntity) {
        val profile = active.value ?: return
        viewModelScope.launch {
            val category = channel.categoryId ?: ALL_CATEGORIES
            val list = live.channelsOnce(profile.id, category).ifEmpty { listOf(channel) }
            playback.play(profile, channel, list, category)
        }
    }

    /** Asks for "what's on now" for a channel that came into view. */
    fun loadNowOn(streamId: Long) {
        val profile = active.value ?: return
        if (!nowRequested.add(streamId)) return
        viewModelScope.launch {
            // One quiet retry: a single failed request shouldn't leave a channel without its line.
            repeat(2) { attempt ->
                val result = guideLimit.withPermit { appCatching { live.nowNext(profile, streamId) } }
                result.onSuccess { entries ->
                    _nowOn.update { it + (streamId to entries.firstOrNull()) }
                    return@launch
                }
                if (attempt == 0) delay(2_000)
            }
            // Still failing: let the row ask again the next time it scrolls into view.
            nowRequested.remove(streamId)
        }
    }

    private fun clearGuide() {
        nowRequested.clear()
        _nowOn.value = emptyMap()
    }

    override fun onCleared() {
        playback.release()
    }
}
