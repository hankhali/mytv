package io.github.hankhali.mytv.ui.vod

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.hankhali.mytv.AppContainer
import io.github.hankhali.mytv.data.api.Episode
import io.github.hankhali.mytv.data.api.SeriesInfo
import io.github.hankhali.mytv.data.appCatching
import io.github.hankhali.mytv.data.db.MediaItemEntity
import io.github.hankhali.mytv.data.db.WatchProgressEntity
import io.github.hankhali.mytv.data.repo.Section
import io.github.hankhali.mytv.data.repo.VodRepository
import io.github.hankhali.mytv.ui.appViewModel
import io.github.hankhali.mytv.ui.components.AppButton
import io.github.hankhali.mytv.ui.components.ListItemCard
import io.github.hankhali.mytv.ui.components.LoadingView
import io.github.hankhali.mytv.ui.components.PosterImage
import io.github.hankhali.mytv.ui.components.ProgressLine
import io.github.hankhali.mytv.ui.components.Spinner
import io.github.hankhali.mytv.ui.components.UpdatedLabel
import io.github.hankhali.mytv.ui.components.formatRating
import io.github.hankhali.mytv.ui.components.formatRuntime
import io.github.hankhali.mytv.ui.components.shimmer
import io.github.hankhali.mytv.ui.theme.AppIcons
import io.github.hankhali.mytv.ui.theme.Brand
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The episode the big button plays, and what the button says. */
data class NextUp(val episode: Episode, val label: String)

/**
 * Picks what to watch next: the episode in progress, or the one after the last finished one,
 * or the very first episode.
 */
fun nextUp(episodes: List<Episode>, progress: Map<Long, WatchProgressEntity>): NextUp? {
    if (episodes.isEmpty()) return null
    val ids = episodes.mapTo(HashSet()) { it.id }
    val last = progress.values.filter { it.itemId in ids }.maxByOrNull { it.updatedAt }
        ?: return NextUp(episodes.first(), "Play ${code(episodes.first())}")
    val index = episodes.indexOfFirst { it.id == last.itemId }
    val episode = episodes[index]
    return when {
        !last.finished && last.positionMs >= VodRepository.MIN_RESUME_MS -> NextUp(episode, "Continue ${code(episode)}")
        !last.finished -> NextUp(episode, "Play ${code(episode)}")
        index + 1 < episodes.size -> episodes[index + 1].let { NextUp(it, "Play ${code(it)}") }
        else -> NextUp(episodes.first(), "Watch again from ${code(episodes.first())}")
    }
}

fun code(e: Episode): String = "S${e.season} E${e.number}"

data class SeriesState(
    val item: MediaItemEntity?,
    val info: SeriesInfo?,
    val loading: Boolean,
    val error: String?,
    /** When the episode list was last fetched from the provider. */
    val checkedAt: Long?,
    val favourite: Boolean,
    val progress: Map<Long, WatchProgressEntity>,
)

@OptIn(ExperimentalCoroutinesApi::class)
class SeriesDetailsViewModel(container: AppContainer, handle: SavedStateHandle) : ViewModel() {
    private val profiles = container.profiles
    private val vod = container.vod
    val seriesId: Long = handle.get<Long>("id") ?: -1L
    private val info = MutableStateFlow<SeriesInfo?>(null)
    private val loading = MutableStateFlow(true)
    private val error = MutableStateFlow<String?>(null)
    private val checkedAt = MutableStateFlow<Long?>(null)
    var selectedSeason by mutableStateOf<Int?>(null)

    private data class Fetch(val info: SeriesInfo?, val loading: Boolean, val error: String?, val checkedAt: Long?)

    val state: StateFlow<SeriesState?> = profiles.active.flatMapLatest { active ->
        if (active == null) {
            flowOf(null)
        } else {
            val id = active.id
            combine(
                vod.item(id, Section.SERIES, seriesId),
                vod.favouriteIds(id, Section.SERIES),
                vod.seriesProgress(id, seriesId),
                combine(info, loading, error, checkedAt) { i, l, e, c -> Fetch(i, l, e, c) },
            ) { item, favs, progress, f ->
                SeriesState(item, f.info, f.loading, f.error, f.checkedAt, seriesId in favs, progress.associateBy { it.itemId })
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        load()
    }

    /** Always asks the provider again, so episodes added since last time show up. */
    fun load() {
        viewModelScope.launch {
            val active = profiles.current() ?: return@launch
            if (info.value == null) info.value = vod.cachedSeriesInfo(active.id, seriesId)
            loading.value = true
            error.value = null
            appCatching { vod.seriesInfo(active, seriesId) }
                .onSuccess {
                    info.value = it
                    checkedAt.value = System.currentTimeMillis()
                }
                .onFailure { error.value = it.message }
            loading.value = false
        }
    }

    fun toggleFavourite(onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val active = profiles.current() ?: return@launch
            onDone(vod.toggleFavourite(active.id, Section.SERIES, seriesId))
        }
    }
}

@Composable
fun SeriesDetailsScreen(
    onPlayEpisode: (seriesId: Long, episodeId: Long) -> Unit,
    vm: SeriesDetailsViewModel = appViewModel { c, h -> SeriesDetailsViewModel(c, h) },
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val s = state ?: run {
        LoadingView("Opening…")
        return
    }
    val context = LocalContext.current
    val info = s.info
    val item = s.item
    val title = info?.name ?: item?.name ?: "Series"
    val episodes = info?.episodes.orEmpty()
    val next = nextUp(episodes, s.progress)
    val seasons = info?.seasons.orEmpty()
    val season = vm.selectedSeason?.takeIf { it in seasons } ?: next?.episode?.season ?: seasons.firstOrNull()
    val seasonEpisodes = episodes.filter { it.season == season }
    val playFocus = remember { FocusRequester() }
    val episodeListState = rememberLazyListState()

    Row(Modifier.fillMaxSize().padding(start = 44.dp, end = 32.dp, top = 30.dp)) {
        // The show
        Column(Modifier.width(340.dp).fillMaxHeight()) {
            Row {
                PosterImage(
                    url = info?.cover ?: item?.poster,
                    title = title,
                    modifier = Modifier.width(118.dp).height(177.dp).clip(RoundedCornerShape(12.dp)),
                )
                Spacer(Modifier.width(18.dp))
                Column {
                    Text(title, style = MaterialTheme.typography.headlineSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(8.dp))
                    val meta = listOfNotNull(info?.year ?: item?.year, formatRating(info?.rating ?: item?.rating)).joinToString("  ·  ")
                    if (meta.isNotEmpty()) Text(meta, style = MaterialTheme.typography.labelLarge, color = Brand.TextSecondary)
                    (info?.genre ?: item?.genre)?.let {
                        Text(it, style = MaterialTheme.typography.labelMedium, color = Brand.TextMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    if (seasons.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "${seasons.size} season${if (seasons.size == 1) "" else "s"} · ${episodes.size} episodes",
                            style = MaterialTheme.typography.labelMedium,
                            color = Brand.TextMuted,
                        )
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (next != null) {
                    AppButton(
                        next.label,
                        { onPlayEpisode(vm.seriesId, next.episode.id) },
                        Modifier.focusRequester(playFocus),
                        icon = AppIcons.Play,
                        primary = true,
                    )
                }
                AppButton(
                    if (s.favourite) "In Favourites" else "Add to Favourites",
                    {
                        vm.toggleFavourite { added ->
                            val text = if (added) "Added to Favourites" else "Removed from Favourites"
                            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = if (next == null) Modifier.focusRequester(playFocus) else Modifier,
                    icon = if (s.favourite) AppIcons.HeartFilled else AppIcons.Heart,
                )
            }
            Spacer(Modifier.height(16.dp))
            if (s.loading) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spinner(Modifier.size(14.dp), color = Brand.TextSecondary)
                    Spacer(Modifier.width(8.dp))
                    Text("Checking for new episodes…", style = MaterialTheme.typography.labelMedium, color = Brand.TextSecondary)
                }
            } else if (s.checkedAt != null) {
                UpdatedLabel(s.checkedAt, refreshing = false)
            }
            (info?.plot ?: item?.plot)?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium, color = Brand.TextSecondary, maxLines = 5, overflow = TextOverflow.Ellipsis)
            }
        }

        Spacer(Modifier.width(28.dp))

        // Seasons and episodes
        Column(Modifier.weight(1f).fillMaxHeight()) {
            when {
                info == null && s.loading -> Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    repeat(6) { Box(Modifier.fillMaxWidth().height(62.dp).shimmer()) }
                }
                info == null && s.error != null -> Column(Modifier.padding(top = 40.dp)) {
                    Text("We couldn't get the episodes", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(8.dp))
                    Text(s.error, style = MaterialTheme.typography.bodyLarge, color = Brand.TextSecondary)
                    Spacer(Modifier.height(18.dp))
                    AppButton("Try again", vm::load, primary = true)
                }
                episodes.isEmpty() -> Column(Modifier.padding(top = 40.dp)) {
                    Text("No episodes yet", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Your provider hasn't added any episodes of this show. We check again every time you open it.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Brand.TextSecondary,
                    )
                }
                else -> {
                    if (s.error != null) {
                        Text(
                            "Couldn't check for new episodes just now. Showing the ones we had.",
                            style = MaterialTheme.typography.labelMedium,
                            color = Brand.Problem,
                            modifier = Modifier.padding(start = 6.dp, bottom = 6.dp),
                        )
                    }
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(6.dp),
                    ) {
                        items(seasons, key = { it }) { number ->
                            ListItemCard(
                                onClick = { vm.selectedSeason = number },
                                selected = number == season,
                                modifier = Modifier.onFocusChanged { if (it.isFocused) vm.selectedSeason = number },
                            ) {
                                Text(
                                    "Season $number",
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    LaunchedEffect(season) { episodeListState.scrollToItem(0) }
                    LazyColumn(
                        state = episodeListState,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 30.dp),
                    ) {
                        items(seasonEpisodes, key = { it.id }) { episode ->
                            EpisodeRow(
                                episode = episode,
                                progress = s.progress[episode.id],
                                isNext = episode.id == next?.episode?.id,
                                onClick = { onPlayEpisode(vm.seriesId, episode.id) },
                            )
                        }
                    }
                }
            }
        }
    }

    // On open, and again once the episodes arrive (the button changes from Favourites to Play).
    LaunchedEffect(next != null) {
        delay(120)
        runCatching { playFocus.requestFocus() }
    }
}

@Composable
private fun EpisodeRow(episode: Episode, progress: WatchProgressEntity?, isNext: Boolean, onClick: () -> Unit) {
    ListItemCard(onClick = onClick, selected = isNext, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(38.dp).background(Brand.Background.copy(alpha = 0.5f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text("${episode.number}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(episode.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = listOfNotNull(
                    code(episode),
                    formatRuntime(episode.durationSecs),
                    when {
                        progress?.finished == true -> "Watched"
                        progress != null && progress.positionMs >= VodRepository.MIN_RESUME_MS -> "Started"
                        else -> null
                    },
                ).joinToString("  ·  ")
                Text(sub, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                if (progress != null && !progress.finished && progress.positionMs >= VodRepository.MIN_RESUME_MS) {
                    Spacer(Modifier.height(5.dp))
                    ProgressLine(progress.fraction, Modifier.fillMaxWidth(0.6f))
                }
            }
            if (progress?.finished == true) {
                Spacer(Modifier.width(10.dp))
                Icon(AppIcons.Check, contentDescription = "Watched", tint = Brand.Good, modifier = Modifier.size(22.dp))
            }
        }
    }
}
