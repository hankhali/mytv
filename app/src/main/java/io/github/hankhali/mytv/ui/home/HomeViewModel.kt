package io.github.hankhali.mytv.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.hankhali.mytv.data.AppError
import io.github.hankhali.mytv.data.api.EpgEntry
import io.github.hankhali.mytv.data.appCatching
import io.github.hankhali.mytv.data.db.LiveStreamEntity
import io.github.hankhali.mytv.data.db.MediaItemEntity
import io.github.hankhali.mytv.data.db.WatchProgressEntity
import io.github.hankhali.mytv.data.repo.Section
import io.github.hankhali.mytv.data.repo.VodRepository
import io.github.hankhali.mytv.data.prefs.SettingsStore
import io.github.hankhali.mytv.data.repo.ALL_CATEGORIES
import io.github.hankhali.mytv.data.repo.ActiveProfile
import io.github.hankhali.mytv.data.repo.LiveRepository
import io.github.hankhali.mytv.data.repo.ProfileRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Movies and shows on Home: what you're watching, and what's new. */
data class HomeMedia(
    val continueItems: List<WatchProgressEntity> = emptyList(),
    val newMovies: List<MediaItemEntity> = emptyList(),
    val newSeries: List<MediaItemEntity> = emptyList(),
)

data class LastWatched(val channel: LiveStreamEntity, val categoryId: String)

data class HomeState(
    val profile: ActiveProfile?,
    val lastWatched: LastWatched?,
    val lastSync: Long?,
    val refreshing: Boolean,
    val refreshError: String?,
    val accountProblem: String?,
    /** What's on now on the last channel watched, for the "Continue watching" card. */
    val lastWatchedNow: EpgEntry? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val profiles: ProfileRepository,
    private val live: LiveRepository,
    private val settings: SettingsStore,
    private val vod: VodRepository,
) : ViewModel() {

    private val refreshing = MutableStateFlow(false)
    private val refreshError = MutableStateFlow<String?>(null)
    private val accountProblem = MutableStateFlow<String?>(null)
    private val lastWatchedNow = MutableStateFlow<EpgEntry?>(null)
    private var firstResume = true

    private data class ProfilePart(val profile: ActiveProfile?, val lastWatched: LastWatched?, val lastSync: Long?)

    private val profilePart: Flow<ProfilePart> = profiles.active.flatMapLatest { active ->
        if (active == null) {
            flowOf(ProfilePart(null, null, null))
        } else {
            combine(
                settings.lastChannel(active.id).map { last ->
                    last?.let { l ->
                        live.channel(active.id, l.streamId)?.let { LastWatched(it, l.categoryId ?: ALL_CATEGORIES) }
                    }
                },
                live.lastSync(active.id),
            ) { watched, sync -> ProfilePart(active, watched, sync) }
        }
    }

    val state: StateFlow<HomeState?> =
        combine(profilePart, refreshing, refreshError, accountProblem, lastWatchedNow) { p, r, e, a, now ->
            HomeState(p.profile, p.lastWatched, p.lastSync, r, e, a, now)
        }.stateIn<HomeState?>(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val media: StateFlow<HomeMedia> = profiles.active.flatMapLatest { active ->
        if (active == null) {
            flowOf(HomeMedia())
        } else {
            combine(
                vod.continueWatching(active.id),
                vod.recent(active.id, Section.MOVIES, HOME_ROW),
                vod.recent(active.id, Section.SERIES, HOME_ROW),
            ) { c, m, s -> HomeMedia(c, m, s) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeMedia())

    init {
        viewModelScope.launch {
            profilePart
                .map { it.profile to it.lastWatched?.channel?.streamId }
                .distinctUntilChanged()
                .collectLatest { (profile, streamId) ->
                    lastWatchedNow.value = if (profile != null && streamId != null) {
                        appCatching { live.nowNext(profile, streamId) }.getOrNull()?.firstOrNull()
                    } else {
                        null
                    }
                }
        }
    }

    /**
     * App start: refresh right away and re-check the account.
     * Coming back to the app later: refresh if the lists are more than an hour old.
     */
    fun onResume() {
        val maxAge = if (firstResume) LiveRepository.MIN_GAP_MS else LiveRepository.MAX_AGE_MS
        val checkAccount = firstResume
        firstResume = false
        viewModelScope.launch {
            val active = profiles.current() ?: return@launch
            if (checkAccount) launch { checkAccount(active) }
            // Movies and series in the background, for the rows below. Series always on app start.
            launch {
                appCatching { vod.refresh(active, Section.SERIES, force = checkAccount, maxAgeMs = VodRepository.MOVIES_MAX_AGE_MS) }
                appCatching { vod.refresh(active, Section.MOVIES, maxAgeMs = VodRepository.MOVIES_MAX_AGE_MS) }
            }
            refresh(active, force = false, maxAgeMs = maxAge)
        }
    }

    /** The Refresh tile: always reloads from the server. */
    fun refreshNow() {
        viewModelScope.launch {
            val active = profiles.current() ?: return@launch
            refresh(active, force = true, maxAgeMs = 0)
        }
    }

    private suspend fun refresh(active: ActiveProfile, force: Boolean, maxAgeMs: Long) {
        if (refreshing.value) return
        refreshing.value = true
        refreshError.value = null
        appCatching { live.refresh(active, force = force, maxAgeMs = maxAgeMs) }
            .onFailure { refreshError.value = it.message }
        refreshing.value = false
    }

    private companion object {
        const val HOME_ROW = 20
    }

    private suspend fun checkAccount(active: ActiveProfile) {
        appCatching { profiles.refreshAccount(active) }
            .onSuccess { accountProblem.value = null }
            .onFailure { e ->
                // Only account problems are shown here; network trouble already shows as a refresh error.
                if (e is AppError.AccountExpired || e is AppError.AccountDisabled || e is AppError.WrongLogin) {
                    accountProblem.value = e.message
                }
            }
    }
}
