package io.github.hankhali.mytv.ui.vod

import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.hankhali.mytv.data.db.MediaItemEntity
import io.github.hankhali.mytv.data.repo.CONTINUE
import io.github.hankhali.mytv.data.repo.FAVOURITES
import io.github.hankhali.mytv.data.repo.RECENT
import io.github.hankhali.mytv.data.repo.Section
import io.github.hankhali.mytv.ui.appViewModel
import io.github.hankhali.mytv.ui.components.AppButton
import io.github.hankhali.mytv.ui.components.EmptyState
import io.github.hankhali.mytv.ui.components.KeyHint
import io.github.hankhali.mytv.ui.components.ListItemCard
import io.github.hankhali.mytv.ui.components.LoadingView
import io.github.hankhali.mytv.ui.components.PosterCard
import io.github.hankhali.mytv.ui.components.UpdatedLabel
import io.github.hankhali.mytv.ui.components.formatRating
import io.github.hankhali.mytv.ui.components.shimmer
import io.github.hankhali.mytv.ui.theme.AppIcons
import io.github.hankhali.mytv.ui.theme.Brand
import kotlinx.coroutines.delay

@Composable
fun MediaBrowseScreen(
    section: Section,
    onOpen: (MediaItemEntity) -> Unit,
    onSearch: () -> Unit,
    vm: MediaBrowseViewModel = appViewModel { c, _ -> MediaBrowseViewModel(c, section) },
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val s = state ?: run {
        LoadingView(if (section == Section.SERIES) "Getting your series…" else "Getting your movies…")
        return
    }
    val isSeries = section == Section.SERIES
    val title = if (isSeries) "Series" else "Movies"

    if (s.isFree) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyState(
                icon = if (isSeries) AppIcons.Series else AppIcons.Movie,
                title = "$title need a provider login",
                message = "The free channels don't include $title. Sign in with your IPTV provider's details " +
                    "from Home → your name at the top, and they will show up here.",
            )
        }
        return
    }

    val context = LocalContext.current
    val categories = s.categories
    val items = s.items
    val categoryFocus = remember { FocusRequester() }
    val restoreFocus = remember { FocusRequester() }
    val categoryListState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    var gridFocused by remember { mutableStateOf(false) }
    var initialFocusDone by remember { mutableStateOf(false) }
    val restoreId = vm.lastOpenedId

    val toggleFavourite: (MediaItemEntity) -> Unit = { item ->
        vm.toggleFavourite(item) { added ->
            val text = if (added) "${item.name} added to Favourites" else "${item.name} removed from Favourites"
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        }
    }

    // Back from the posters goes to the categories first; Back again leaves.
    BackHandler(enabled = gridFocused) { runCatching { categoryFocus.requestFocus() } }

    // On open: the category list. Coming back from a movie or show: the poster you opened.
    LaunchedEffect(categories != null, items != null) {
        if (initialFocusDone || categories == null || items == null) return@LaunchedEffect
        delay(80)
        initialFocusDone = if (restoreId != null && items.any { it.itemId == restoreId }) {
            runCatching { restoreFocus.requestFocus() }.isSuccess || runCatching { categoryFocus.requestFocus() }.isSuccess
        } else {
            runCatching { categoryFocus.requestFocus() }.isSuccess
        }
    }

    LaunchedEffect(s.selected) {
        if (initialFocusDone) gridState.scrollToItem(0)
    }

    Column(Modifier.fillMaxSize().padding(start = 32.dp, end = 32.dp, top = 24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(48.dp)) {
            Box(
                Modifier.size(40.dp).background(if (isSeries) Brand.SeriesGradient else Brand.MoviesGradient, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (isSeries) AppIcons.Series else AppIcons.Movie, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(14.dp))
            Text(title, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.width(20.dp))
            s.refreshError?.let {
                Icon(AppIcons.Warning, contentDescription = null, tint = Brand.Problem, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Couldn't update just now", style = MaterialTheme.typography.labelMedium, color = Brand.Problem)
            }
            Spacer(Modifier.weight(1f))
            UpdatedLabel(s.lastSync, s.refreshing)
            Spacer(Modifier.width(16.dp))
            AppButton("Search", onSearch, icon = AppIcons.Search)
            Spacer(Modifier.width(12.dp))
            AppButton("Refresh", vm::refreshNow, icon = AppIcons.Refresh)
        }
        Spacer(Modifier.height(14.dp))

        Row(Modifier.fillMaxSize()) {
            Column(Modifier.width(214.dp).fillMaxHeight()) {
                SmallTitle("Categories")
                if (categories == null) {
                    Skeleton(8, 44)
                } else {
                    LazyColumn(
                        state = categoryListState,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 24.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        items(categories, key = { it.id }) { category ->
                            ListItemCard(
                                onClick = { vm.select(category.id) },
                                selected = category.id == s.selected,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (category.id == s.selected) Modifier.focusRequester(categoryFocus) else Modifier)
                                    .onFocusChanged { if (it.isFocused) vm.select(category.id) },
                            ) {
                                Row(Modifier.padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                                    val icon = when (category.id) {
                                        FAVOURITES -> AppIcons.Heart
                                        CONTINUE -> AppIcons.Play
                                        else -> null
                                    }
                                    if (icon != null) {
                                        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    Text(category.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                                }
                            }
                        }
                    }
                    Column(Modifier.padding(start = 10.dp, bottom = 18.dp, top = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        KeyHint("HOLD OK", "Add to Favourites")
                    }
                }
            }

            Spacer(Modifier.width(18.dp))

            Column(Modifier.weight(1f).fillMaxHeight().onFocusChanged { gridFocused = it.hasFocus }) {
                SmallTitle(categories?.firstOrNull { it.id == s.selected }?.name ?: title)
                when {
                    items == null || (items.isEmpty() && s.refreshing && s.lastSync == null) -> Skeleton(2, 220)
                    items.isEmpty() && s.selected == CONTINUE -> EmptyState(
                        icon = AppIcons.Play,
                        title = "Nothing to continue",
                        message = "${if (isSeries) "Shows" else "Movies"} you start watching show up here, " +
                            "so you can carry on where you stopped.",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    items.isEmpty() && s.selected == FAVOURITES -> EmptyState(
                        icon = AppIcons.Heart,
                        title = "No favourites yet",
                        message = "Go to any ${if (isSeries) "show" else "movie"} and hold OK for a second. " +
                            "It will show up here. Hold OK again to take it off.",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    items.isEmpty() && s.selected == RECENT && s.lastSync != null -> EmptyState(
                        icon = if (isSeries) AppIcons.Series else AppIcons.Movie,
                        title = "No dates from your provider",
                        message = "Your provider doesn't say when things were added. Look in " +
                            "\"${if (isSeries) "All series" else "All movies"}\" or a category on the left.",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    items.isEmpty() -> EmptyState(
                        icon = if (isSeries) AppIcons.Series else AppIcons.Movie,
                        title = "Nothing here",
                        message = if (s.lastSync == null) {
                            "We couldn't get the list from your provider yet. Press Refresh to try again."
                        } else {
                            "There's nothing in this category. Pick another one on the left."
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    else -> LazyVerticalGrid(
                        columns = GridCells.Fixed(5),
                        state = gridState,
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 30.dp),
                    ) {
                        items(items, key = { it.itemId }) { item ->
                            PosterCard(
                                title = item.name,
                                poster = item.poster,
                                favourite = item.itemId in s.favouriteIds,
                                progress = s.progress[item.itemId],
                                caption = listOfNotNull(item.year, formatRating(item.rating)).joinToString("  ·  ").ifEmpty { null },
                                onClick = {
                                    vm.lastOpenedId = item.itemId
                                    onOpen(item)
                                },
                                onLongClick = { toggleFavourite(item) },
                                cardModifier = if (item.itemId == restoreId) Modifier.focusRequester(restoreFocus) else Modifier,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SmallTitle(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = Brand.TextMuted,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = 10.dp, bottom = 4.dp),
    )
}

@Composable
private fun Skeleton(rows: Int, rowHeight: Int) {
    Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(rows) { Box(Modifier.fillMaxWidth().height(rowHeight.dp).shimmer()) }
    }
}
