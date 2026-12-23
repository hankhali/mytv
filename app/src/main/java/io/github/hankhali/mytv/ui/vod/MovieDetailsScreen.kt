package io.github.hankhali.mytv.ui.vod

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import io.github.hankhali.mytv.AppContainer
import io.github.hankhali.mytv.data.api.MovieInfo
import io.github.hankhali.mytv.data.appCatching
import io.github.hankhali.mytv.data.db.MediaItemEntity
import io.github.hankhali.mytv.data.db.WatchProgressEntity
import io.github.hankhali.mytv.data.repo.Section
import io.github.hankhali.mytv.data.repo.VodRepository
import io.github.hankhali.mytv.ui.appViewModel
import io.github.hankhali.mytv.ui.components.AppButton
import io.github.hankhali.mytv.ui.components.LoadingView
import io.github.hankhali.mytv.ui.components.PosterImage
import io.github.hankhali.mytv.ui.components.ProgressLine
import io.github.hankhali.mytv.ui.components.Spinner
import io.github.hankhali.mytv.ui.components.formatPosition
import io.github.hankhali.mytv.ui.components.formatRating
import io.github.hankhali.mytv.ui.components.formatRuntime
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

data class MovieState(
    val item: MediaItemEntity?,
    val info: MovieInfo?,
    val loading: Boolean,
    val error: String?,
    val favourite: Boolean,
    val progress: WatchProgressEntity?,
)

@OptIn(ExperimentalCoroutinesApi::class)
class MovieDetailsViewModel(container: AppContainer, handle: SavedStateHandle) : ViewModel() {
    private val profiles = container.profiles
    private val vod = container.vod
    val movieId: Long = handle.get<Long>("id") ?: -1L
    private val info = MutableStateFlow<MovieInfo?>(null)
    private val loading = MutableStateFlow(true)
    private val error = MutableStateFlow<String?>(null)

    val state: StateFlow<MovieState?> = profiles.active.flatMapLatest { active ->
        if (active == null) {
            flowOf(null)
        } else {
            val id = active.id
            combine(
                vod.item(id, Section.MOVIES, movieId),
                vod.favouriteIds(id, Section.MOVIES),
                vod.progress(id, WatchProgressEntity.KIND_MOVIE, movieId),
                combine(info, loading, error) { i, l, e -> Triple(i, l, e) },
            ) { item, favs, progress, (i, l, e) ->
                MovieState(item, i, l, e, movieId in favs, progress)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            val active = profiles.current() ?: return@launch
            loading.value = true
            error.value = null
            appCatching { vod.movieInfo(active, movieId) }
                .onSuccess { info.value = it }
                .onFailure { error.value = it.message }
            loading.value = false
        }
    }

    fun toggleFavourite(onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val active = profiles.current() ?: return@launch
            onDone(vod.toggleFavourite(active.id, Section.MOVIES, movieId))
        }
    }
}

@Composable
fun MovieDetailsScreen(
    onPlay: (movieId: Long, fromStart: Boolean) -> Unit,
    vm: MovieDetailsViewModel = appViewModel { c, h -> MovieDetailsViewModel(c, h) },
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val s = state ?: run {
        LoadingView("Opening…")
        return
    }
    val context = LocalContext.current
    val item = s.item
    val info = s.info
    val title = item?.name ?: "Movie"
    val playFocus = remember { FocusRequester() }
    val progress = s.progress?.takeIf { !it.finished && it.positionMs >= VodRepository.MIN_RESUME_MS }

    Box(Modifier.fillMaxSize()) {
        val backdrop = info?.backdrop
        if (!backdrop.isNullOrBlank()) {
            AsyncImage(
                model = backdrop,
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize().alpha(0.35f),
            )
            Box(Modifier.fillMaxSize().background(Brand.ScrimLeft))
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0.6f to Color.Transparent, 1f to Brand.Background),
            ),
        )

        Row(Modifier.fillMaxSize().padding(horizontal = 56.dp, vertical = 44.dp)) {
            PosterImage(
                url = info?.poster ?: item?.poster,
                title = title,
                modifier = Modifier.width(250.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(16.dp)),
            )
            Spacer(Modifier.width(40.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.displaySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(10.dp))
                val meta = listOfNotNull(
                    info?.year ?: item?.year,
                    info?.genre,
                    formatRating(info?.rating ?: item?.rating),
                    formatRuntime(info?.durationSecs),
                ).joinToString("   ·   ")
                if (meta.isNotEmpty()) {
                    Text(meta, style = MaterialTheme.typography.titleSmall, color = Brand.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(18.dp))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (progress != null) {
                        AppButton(
                            "Resume from ${formatPosition(progress.positionMs)}",
                            { onPlay(vm.movieId, false) },
                            Modifier.focusRequester(playFocus),
                            icon = AppIcons.Play,
                            primary = true,
                        )
                        AppButton("Start over", { onPlay(vm.movieId, true) }, icon = AppIcons.Refresh)
                    } else {
                        AppButton("Play", { onPlay(vm.movieId, true) }, Modifier.focusRequester(playFocus), icon = AppIcons.Play, primary = true)
                    }
                    AppButton(
                        if (s.favourite) "In Favourites" else "Favourite",
                        {
                            vm.toggleFavourite { added ->
                                val text = if (added) "Added to Favourites" else "Removed from Favourites"
                                Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
                            }
                        },
                        icon = if (s.favourite) AppIcons.HeartFilled else AppIcons.Heart,
                    )
                }
                if (progress != null) {
                    Spacer(Modifier.height(14.dp))
                    ProgressLine(progress.fraction, Modifier.widthIn(max = 420.dp).fillMaxWidth())
                }

                Spacer(Modifier.height(24.dp))
                when {
                    info == null && s.loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Spinner(Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("Getting the details…", style = MaterialTheme.typography.bodyLarge, color = Brand.TextSecondary)
                    }
                    info == null && s.error != null -> Column {
                        Text("We couldn't get the details. ${s.error}", style = MaterialTheme.typography.bodyLarge, color = Brand.TextSecondary)
                        Spacer(Modifier.height(12.dp))
                        AppButton("Try again", vm::load)
                    }
                    else -> Column(Modifier.widthIn(max = 640.dp)) {
                        info?.plot?.let {
                            Text(it, style = MaterialTheme.typography.bodyLarge, color = Brand.Text, maxLines = 6, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(16.dp))
                        }
                        info?.director?.let { Detail("Director", it) }
                        info?.cast?.let { Detail("Cast", it) }
                    }
                }
            }
        }
    }

    // Again when Resume appears or goes, since the button under the cursor changes.
    LaunchedEffect(progress != null) {
        delay(120)
        runCatching { playFocus.requestFocus() }
    }
}

@Composable
internal fun Detail(label: String, value: String) {
    Row(Modifier.padding(bottom = 6.dp)) {
        Text("$label  ", style = MaterialTheme.typography.bodyMedium, color = Brand.TextMuted)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = Brand.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
