package io.github.hankhali.mytv.ui.vod

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.hankhali.mytv.AppContainer
import io.github.hankhali.mytv.data.appCatching
import io.github.hankhali.mytv.data.db.MediaItemEntity
import io.github.hankhali.mytv.data.repo.ALL_CATEGORIES
import io.github.hankhali.mytv.data.repo.CONTINUE
import io.github.hankhali.mytv.data.repo.FAVOURITES
import io.github.hankhali.mytv.data.repo.RECENT
import io.github.hankhali.mytv.data.repo.Section
import io.github.hankhali.mytv.data.repo.VodRepository
import io.github.hankhali.mytv.util.startWithNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BrowseCategory(val id: String, val name: String)

data class BrowseState(
    val isFree: Boolean,
    val categories: List<BrowseCategory>?,
    val selected: String,
    /** Null while loading. */
    val items: List<MediaItemEntity>?,
    val favouriteIds: Set<Long>,
    /** Progress bars for things being watched. */
    val progress: Map<Long, Float>,
    val lastSync: Long?,
    val refreshing: Boolean,
    val refreshError: String?,
)

/** The Movies or Series section: categories on the left, posters on the right. */
@OptIn(ExperimentalCoroutinesApi::class)
class MediaBrowseViewModel(container: AppContainer, val section: Section) : ViewModel() {
    private val profiles = container.profiles
    private val vod = container.vod
    private val selected = MutableStateFlow(RECENT)
    private val refreshing = MutableStateFlow(false)
    private val refreshError = MutableStateFlow<String?>(null)

    /** The poster opened last, so the cursor goes back to it when you come back. */
    var lastOpenedId: Long? = null

    private data class Status(val selected: String, val refreshing: Boolean, val error: String?)

    val state: StateFlow<BrowseState?> = profiles.active.flatMapLatest { active ->
        if (active == null) {
            flowOf(null)
        } else {
            val id = active.id
            val categories = vod.categories(id, section).map { list ->
                listOf(
                    BrowseCategory(CONTINUE, "Continue watching"),
                    BrowseCategory(FAVOURITES, "Favourites"),
                    BrowseCategory(RECENT, if (section == Section.SERIES) "Recently updated" else "Recently added"),
                    BrowseCategory(ALL_CATEGORIES, if (section == Section.SERIES) "All series" else "All movies"),
                ) + list.map { BrowseCategory(it.categoryId, it.name) }
            }
            val items = selected.flatMapLatest { vod.items(id, section, it).startWithNull() }
            val status = combine(selected, refreshing, refreshError) { s, r, e -> Status(s, r, e) }
            val marks = combine(vod.favouriteIds(id, section), vod.progressByItem(id, section)) { f, p -> f to p }
            combine(categories, items, marks, vod.lastSync(id, section), status) { c, i, (f, p), sync, st ->
                BrowseState(
                    isFree = active.profile.isPlaylist,
                    categories = c,
                    selected = st.selected,
                    items = i,
                    favouriteIds = f,
                    progress = p,
                    lastSync = sync,
                    refreshing = st.refreshing,
                    refreshError = st.error,
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        // Series: always fetched again when the section opens, so new episodes are never missed.
        // Movies: only when the saved list is more than an hour old.
        if (section == Section.SERIES) refresh(force = true) else refresh(force = false, maxAgeMs = VodRepository.MOVIES_MAX_AGE_MS)
    }

    fun refreshNow() = refresh(force = true)

    private fun refresh(force: Boolean, maxAgeMs: Long = 0) {
        if (refreshing.value) return
        viewModelScope.launch {
            val active = profiles.current() ?: return@launch
            refreshing.value = true
            refreshError.value = null
            appCatching { vod.refresh(active, section, force = force, maxAgeMs = maxAgeMs) }
                .onFailure { refreshError.value = it.message }
            refreshing.value = false
        }
    }

    fun select(categoryId: String) {
        selected.value = categoryId
    }

    fun toggleFavourite(item: MediaItemEntity, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val active = profiles.current() ?: return@launch
            onDone(vod.toggleFavourite(active.id, section, item.itemId))
        }
    }
}
