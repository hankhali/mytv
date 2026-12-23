package io.github.hankhali.mytv.ui.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.hankhali.mytv.AppContainer
import io.github.hankhali.mytv.data.SearchText
import io.github.hankhali.mytv.data.db.LiveStreamEntity
import io.github.hankhali.mytv.data.db.MediaItemEntity
import io.github.hankhali.mytv.data.repo.Section
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn

data class SearchResults(
    val query: String,
    val channels: List<LiveStreamEntity>,
    val movies: List<MediaItemEntity>,
    val series: List<MediaItemEntity>,
) {
    val isEmpty get() = channels.isEmpty() && movies.isEmpty() && series.isEmpty()
}

sealed interface SearchUi {
    /** Nothing typed yet (or too little). */
    data object Idle : SearchUi
    /** Looking, with nothing found yet to show. */
    data object Searching : SearchUi
    /** [searching]: these are for what was typed a moment ago; newer results are on the way. */
    data class Done(val results: SearchResults, val searching: Boolean = false) : SearchUi
}

/**
 * Search everything (from Home) or only movies or only series (from those sections).
 * Results come from what's saved on the TV, so they show while typing, without waiting for the provider.
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class SearchViewModel(container: AppContainer, private val handle: SavedStateHandle) : ViewModel() {
    private val profiles = container.profiles
    private val vod = container.vod
    private val live = container.live

    /** Null: everything. */
    val scope: Section? = handle.get<String>("section")?.let { key -> Section.entries.firstOrNull { it.key == key } }

    private val _query = MutableStateFlow(handle.get<String>("q") ?: "")
    val query: StateFlow<String> = _query.asStateFlow()

    /** Key of the result opened last ("movie:12"), so the cursor goes back to it on return. */
    var lastOpened: String? = null

    /** The keyboard opens by itself only the first time the screen shows. */
    var keyboardShown = false

    val isFree: StateFlow<Boolean> = profiles.active.map { it?.profile?.isPlaylist == true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val trimmed = _query.map { it.trim() }.distinctUntilChanged()

    private val searched = trimmed
        .debounce { if (it.length < MIN_LENGTH) 0 else DEBOUNCE_MS }
        .mapLatest { q -> if (q.length < MIN_LENGTH) null else search(q) }

    val ui: StateFlow<SearchUi> = combine(trimmed, searched) { q, done ->
        when {
            q.length < MIN_LENGTH -> SearchUi.Idle
            done == null -> SearchUi.Searching
            else -> SearchUi.Done(done, searching = done.query != q)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUi.Idle)

    fun setQuery(value: String) {
        _query.value = value
        handle["q"] = value
    }

    private suspend fun search(q: String): SearchResults {
        val nothing = SearchResults(q, emptyList(), emptyList(), emptyList())
        val active = profiles.current() ?: return nothing
        val id = active.id
        if (SearchText.words(q).isEmpty()) return nothing
        return withContext(Dispatchers.Default) {
            val channels = async { if (scope == null) live.search(id, q) else emptyList() }
            val movies = async { if (scope != Section.SERIES && !active.profile.isPlaylist) vod.search(id, Section.MOVIES, q) else emptyList() }
            val series = async { if (scope != Section.MOVIES && !active.profile.isPlaylist) vod.search(id, Section.SERIES, q) else emptyList() }
            SearchResults(q, channels.await(), movies.await(), series.await())
        }
    }

    companion object {
        const val MIN_LENGTH = 2
        private const val DEBOUNCE_MS = 250L
    }
}
