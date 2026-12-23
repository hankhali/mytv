package io.github.hankhali.mytv.ui.live

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.hankhali.mytv.data.api.EpgEntry
import io.github.hankhali.mytv.data.appCatching
import io.github.hankhali.mytv.data.db.LiveCategoryEntity
import io.github.hankhali.mytv.data.db.LiveStreamEntity
import io.github.hankhali.mytv.data.prefs.SettingsStore
import io.github.hankhali.mytv.data.repo.ALL_CATEGORIES
import io.github.hankhali.mytv.data.repo.ActiveProfile
import io.github.hankhali.mytv.data.repo.LiveRepository
import io.github.hankhali.mytv.data.repo.ProfileRepository
import io.github.hankhali.mytv.util.startWithNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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
    val focused: LiveStreamEntity? = null,
    val focusedEpg: List<EpgEntry> = emptyList(),
    /** The channel that should get focus when the screen opens (the last one watched). */
    val focusTargetId: Long? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class LiveViewModel(
    private val profiles: ProfileRepository,
    private val live: LiveRepository,
    private val settings: SettingsStore,
) : ViewModel() {

    private val active = MutableStateFlow<ActiveProfile?>(null)
    private val selectedCategory = MutableStateFlow<String?>(null)
    private val refreshing = MutableStateFlow(false)
    private val refreshError = MutableStateFlow<String?>(null)
    private val focused = MutableStateFlow<LiveStreamEntity?>(null)
    private val focusedEpg = MutableStateFlow<List<EpgEntry>>(emptyList())
    private val focusTarget = MutableStateFlow<Long?>(null)
    private var autoSelectedAll = false
    private var epgJob: Job? = null

    private val categories: Flow<List<LiveCategoryEntity>> =
        active.filterNotNull().flatMapLatest { live.categories(it.id) }

    private val categoryItems: Flow<List<CategoryItem>?> = categories.map { list ->
        listOf(CategoryItem(ALL_CATEGORIES, "All channels")) + list.map { CategoryItem(it.categoryId, it.name) }
    }.startWithNull()

    private val channels: Flow<List<LiveStreamEntity>?> =
        combine(active.filterNotNull(), selectedCategory.filterNotNull()) { a, c -> a.id to c }
            .distinctUntilChanged()
            .flatMapLatest { (profileId, categoryId) -> live.channels(profileId, categoryId) }
            .startWithNull()

    private val lastSync: Flow<Long?> =
        active.filterNotNull().flatMapLatest { live.lastSync(it.id) }.onStart { emit(null) }

    private data class Extras(
        val refreshing: Boolean,
        val error: String?,
        val focused: LiveStreamEntity?,
        val epg: List<EpgEntry>,
        val target: Long?,
    )

    private val extras: Flow<Extras> =
        combine(refreshing, refreshError, focused, focusedEpg, focusTarget) { r, e, f, epg, t -> Extras(r, e, f, epg, t) }

    val state: StateFlow<LiveUiState> =
        combine(categoryItems, channels, selectedCategory, lastSync, extras) { cats, chans, selected, sync, x ->
            LiveUiState(
                categories = cats,
                selectedCategoryId = selected,
                channels = chans,
                lastSync = sync,
                refreshing = x.refreshing,
                refreshError = x.error,
                focused = x.focused,
                focusedEpg = x.epg,
                focusTargetId = x.target,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LiveUiState())

    init {
        viewModelScope.launch {
            val profile = profiles.current()
            if (profile == null) {
                refreshError.value = "No account is selected. Go back and choose an account."
                return@launch
            }
            // Open on the last channel watched, in the category it was watched from.
            val last = settings.lastChannel(profile.id).first()
            focusTarget.value = last?.streamId
            selectedCategory.value = last?.categoryId
            active.value = profile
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
        val missing = current != null && current != ALL_CATEGORIES && list.none { it.categoryId == current }
        if (current == null || missing || (current == ALL_CATEGORIES && autoSelectedAll)) {
            selectedCategory.value = list.first().categoryId
            autoSelectedAll = false
        }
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
                .onFailure { refreshError.value = it.message }
            refreshing.value = false
        }
    }

    /** Loads now/next for the channel under the cursor, after a short pause so scrolling stays smooth. */
    fun onChannelFocused(stream: LiveStreamEntity) {
        if (focused.value?.streamId == stream.streamId) return
        focused.value = stream
        focusedEpg.value = emptyList()
        epgJob?.cancel()
        epgJob = viewModelScope.launch {
            delay(350)
            val profile = active.value ?: return@launch
            focusedEpg.value = appCatching { live.nowNext(profile, stream.streamId) }.getOrDefault(emptyList())
        }
    }
}
