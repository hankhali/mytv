package io.github.hankhali.mytv.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.hankhali.mytv.data.db.LiveStreamEntity
import io.github.hankhali.mytv.data.db.MediaItemEntity
import io.github.hankhali.mytv.data.repo.Section
import io.github.hankhali.mytv.ui.appViewModel
import io.github.hankhali.mytv.ui.components.ChannelLogo
import io.github.hankhali.mytv.ui.components.EmptyState
import io.github.hankhali.mytv.ui.components.FocusCard
import io.github.hankhali.mytv.ui.components.PosterCard
import io.github.hankhali.mytv.ui.components.Spinner
import io.github.hankhali.mytv.ui.components.TvTextField
import io.github.hankhali.mytv.ui.components.formatRating
import io.github.hankhali.mytv.ui.components.rememberTvFieldState
import io.github.hankhali.mytv.ui.theme.AppIcons
import io.github.hankhali.mytv.ui.theme.Brand
import kotlinx.coroutines.delay

@Composable
fun SearchScreen(
    onChannel: (LiveStreamEntity) -> Unit,
    onMovie: (MediaItemEntity) -> Unit,
    onShow: (MediaItemEntity) -> Unit,
    vm: SearchViewModel = appViewModel { c, handle -> SearchViewModel(c, handle) },
) {
    val query by vm.query.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val isFree by vm.isFree.collectAsStateWithLifecycle()
    val field = rememberTvFieldState()
    val restoreFocus = remember { FocusRequester() }
    val restoreKey = vm.lastOpened

    val (title, what, gradient) = when (vm.scope) {
        Section.MOVIES -> Triple("Search movies", "a movie", Brand.MoviesGradient)
        Section.SERIES -> Triple("Search series", "a series", Brand.SeriesGradient)
        null -> Triple("Search", if (isFree) "a channel" else "a channel, movie or series", Brand.LogoGradient)
    }

    // First time: straight into typing. Coming back from something you opened: the cursor goes back to it.
    LaunchedEffect(Unit) {
        delay(120)
        if (!vm.keyboardShown) {
            vm.keyboardShown = true
            field.focus()
            field.startEditing()
        } else if (restoreKey == null || runCatching { restoreFocus.requestFocus() }.isFailure) {
            field.focus()
        }
    }

    val open = { key: String, action: () -> Unit ->
        vm.lastOpened = key
        action()
    }

    Column(Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 28.dp)) {
        Header(title, gradient)
        Spacer(Modifier.height(16.dp))
        TvTextField(
            state = field,
            value = query,
            onValueChange = vm::setQuery,
            label = "Name",
            placeholder = "Type the name of $what",
            icon = AppIcons.Search,
            imeAction = ImeAction.Search,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(14.dp))

        when (val u = ui) {
            SearchUi.Idle -> Hint(
                if (query.isBlank()) "Press OK on the box above and type a name." else "Keep typing: at least ${SearchViewModel.MIN_LENGTH} letters.",
                what,
            )
            SearchUi.Searching -> Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.TopCenter) {
                Spinner()
            }
            is SearchUi.Done -> {
                val r = u.results
                if (r.isEmpty) {
                    EmptyState(
                        icon = AppIcons.Search,
                        title = "Nothing found for \"${r.query}\"",
                        message = "Check the spelling, or try just one word of the name. " +
                            "If it's brand new, press Refresh in ${if (vm.scope == Section.SERIES) "Series" else if (vm.scope == Section.MOVIES) "Movies" else "Live TV, Movies or Series"} first.",
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(bottom = 40.dp),
                    ) {
                        if (r.channels.isNotEmpty()) {
                            item(key = "channels") {
                                ResultRow("Channels", r.channels.size) {
                                    items(r.channels, key = { "channel:${it.streamId}" }) { ch ->
                                        val key = "channel:${ch.streamId}"
                                        ChannelResult(
                                            ch,
                                            onClick = { open(key) { onChannel(ch) } },
                                            modifier = if (key == restoreKey) Modifier.focusRequester(restoreFocus) else Modifier,
                                        )
                                    }
                                }
                            }
                        }
                        if (r.movies.isNotEmpty()) {
                            item(key = "movies") {
                                ResultRow("Movies", r.movies.size) {
                                    items(r.movies, key = { "movie:${it.itemId}" }) { m ->
                                        val key = "movie:${m.itemId}"
                                        PosterCard(
                                            title = m.name,
                                            poster = m.poster,
                                            caption = listOfNotNull(m.year, formatRating(m.rating)).joinToString("  ·  ").ifEmpty { null },
                                            onClick = { open(key) { onMovie(m) } },
                                            modifier = Modifier.width(124.dp),
                                            cardModifier = if (key == restoreKey) Modifier.focusRequester(restoreFocus) else Modifier,
                                        )
                                    }
                                }
                            }
                        }
                        if (r.series.isNotEmpty()) {
                            item(key = "series") {
                                ResultRow("Series", r.series.size) {
                                    items(r.series, key = { "show:${it.itemId}" }) { s ->
                                        val key = "show:${s.itemId}"
                                        PosterCard(
                                            title = s.name,
                                            poster = s.poster,
                                            caption = listOfNotNull(s.year, formatRating(s.rating)).joinToString("  ·  ").ifEmpty { null },
                                            onClick = { open(key) { onShow(s) } },
                                            modifier = Modifier.width(124.dp),
                                            cardModifier = if (key == restoreKey) Modifier.focusRequester(restoreFocus) else Modifier,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(title: String, gradient: Brush) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).background(gradient, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            Icon(AppIcons.Search, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.width(14.dp))
        Text(title, style = MaterialTheme.typography.headlineMedium)
    }
}

@Composable
private fun Hint(text: String, what: String) {
    Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        EmptyState(
            icon = AppIcons.Search,
            title = "Find $what",
            message = "$text Results show up while you type. Close the keyboard with Back, then go down to them.",
        )
    }
}

@Composable
private fun ResultRow(title: String, count: Int, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    Column {
        Text(
            if (count >= io.github.hankhali.mytv.data.repo.VodRepository.SEARCH_LIMIT) "$title  ·  first $count" else "$title  ·  $count",
            style = MaterialTheme.typography.titleMedium,
            color = Brand.TextSecondary,
            modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            contentPadding = PaddingValues(vertical = 10.dp, horizontal = 6.dp),
            content = content,
        )
    }
}

@Composable
private fun ChannelResult(channel: LiveStreamEntity, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FocusCard(
        onClick = onClick,
        shape = Brand.CardShape,
        containerColor = Brand.Surface,
        focusedContainerColor = Brand.SurfaceHigh,
        modifier = modifier.width(300.dp).height(96.dp),
    ) {
        Row(Modifier.fillMaxSize().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            ChannelLogo(channel.icon, channel.name, Modifier.size(width = 104.dp, height = 72.dp), RoundedCornerShape(10.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(channel.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Text("Press OK to watch", style = MaterialTheme.typography.labelSmall, color = Brand.TextSecondary, maxLines = 1)
            }
        }
    }
}
