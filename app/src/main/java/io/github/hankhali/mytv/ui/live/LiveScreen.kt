package io.github.hankhali.mytv.ui.live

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import io.github.hankhali.mytv.data.api.EpgEntry
import io.github.hankhali.mytv.data.db.LiveStreamEntity
import io.github.hankhali.mytv.data.repo.ALL_CATEGORIES
import io.github.hankhali.mytv.ui.appViewModel
import io.github.hankhali.mytv.ui.components.AppButton
import io.github.hankhali.mytv.ui.components.EpgProgress
import io.github.hankhali.mytv.ui.components.ErrorPanel
import io.github.hankhali.mytv.ui.components.FocusItem
import io.github.hankhali.mytv.ui.components.LoadingView
import io.github.hankhali.mytv.ui.components.UpdatedLabel
import io.github.hankhali.mytv.util.formatClock
import kotlinx.coroutines.delay

/** The number shown for a channel: the provider's number, or its position in the list. */
fun channelNumber(stream: LiveStreamEntity, index: Int): String =
    if (stream.num > 0) stream.num.toString() else (index + 1).toString()

@Composable
fun LiveScreen(
    onPlay: (streamId: Long, categoryId: String) -> Unit,
    vm: LiveViewModel = appViewModel { c, _ -> LiveViewModel(c.profiles, c.live, c.settings) },
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val categories = state.categories
    val channels = state.channels
    val error = state.refreshError
    val hasData = (categories?.size ?: 0) > 1 || !channels.isNullOrEmpty()

    when {
        hasData -> LiveContent(state, vm, onPlay)
        error != null && !state.refreshing -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            ErrorPanel(message = error, onRetry = { vm.refresh(force = true) })
        }
        categories != null && state.lastSync != null && !state.refreshing ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ErrorPanel(
                    message = "This account has no live channels.",
                    onRetry = { vm.refresh(force = true) },
                    retryLabel = "Check again",
                )
            }
        else -> LoadingView("Loading channels…")
    }
}

@Composable
private fun LiveContent(state: LiveUiState, vm: LiveViewModel, onPlay: (Long, String) -> Unit) {
    val categories = state.categories.orEmpty()
    val channels = state.channels
    val selected = state.selectedCategoryId
    val categoryListState = rememberLazyListState()
    val channelListState = rememberLazyListState()
    val categoryFocus = remember { FocusRequester() }
    val channelFocus = remember { FocusRequester() }
    var initialFocusDone by remember { mutableStateOf(false) }
    val targetId = channels?.let { list ->
        list.firstOrNull { it.streamId == state.focusTargetId }?.streamId ?: list.firstOrNull()?.streamId
    }

    // On open (and when coming back from the player): put the cursor on the last channel watched.
    LaunchedEffect(channels != null, targetId, categories.size) {
        if (initialFocusDone || channels == null) return@LaunchedEffect
        val categoryIndex = categories.indexOfFirst { it.id == selected }.coerceAtLeast(0)
        if (categories.isNotEmpty()) categoryListState.scrollToItem(categoryIndex)
        if (channels.isEmpty()) {
            delay(80)
            initialFocusDone = runCatching { categoryFocus.requestFocus() }.isSuccess
        } else {
            channelListState.scrollToItem(channels.indexOfFirst { it.streamId == targetId }.coerceAtLeast(0))
            delay(80)
            initialFocusDone = runCatching { channelFocus.requestFocus() }.isSuccess
        }
    }

    // Moving to another category starts its channel list at the top.
    LaunchedEffect(selected) {
        if (initialFocusDone) channelListState.scrollToItem(0)
    }

    Row(Modifier.fillMaxSize().padding(start = 40.dp, top = 28.dp, end = 40.dp)) {
        Column(Modifier.width(300.dp).fillMaxHeight()) {
            Text("Live TV", style = MaterialTheme.typography.headlineMedium)
            UpdatedLabel(state.lastSync, state.refreshing)
            state.refreshError?.let { message ->
                Spacer(Modifier.height(8.dp))
                Text(
                    "Couldn't update: $message",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                AppButton("Retry", { vm.refresh(force = true) })
            }
            Spacer(Modifier.height(12.dp))
            LazyColumn(
                state = categoryListState,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(vertical = 8.dp, horizontal = 4.dp),
                modifier = Modifier.fillMaxHeight(),
            ) {
                items(categories, key = { it.id }) { category ->
                    FocusItem(
                        onClick = { vm.selectCategory(category.id) },
                        selected = category.id == selected,
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (category.id == selected) Modifier.focusRequester(categoryFocus) else Modifier)
                            .onFocusChanged { if (it.isFocused) vm.selectCategory(category.id) },
                    ) {
                        Text(
                            category.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.width(28.dp))

        Column(Modifier.weight(1f).fillMaxHeight()) {
            NowNextHeader(state.focused, state.focusedEpg)
            Spacer(Modifier.height(12.dp))
            when {
                channels == null -> LoadingView("Loading…", Modifier.fillMaxWidth().weight(1f))
                channels.isEmpty() -> Text(
                    "No channels in this category.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                else -> LazyColumn(
                    state = channelListState,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(vertical = 8.dp, horizontal = 4.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    itemsIndexed(channels, key = { _, s -> s.streamId }) { index, stream ->
                        ChannelRow(
                            stream = stream,
                            number = channelNumber(stream, index),
                            onClick = { onPlay(stream.streamId, selected ?: ALL_CATEGORIES) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (stream.streamId == targetId) Modifier.focusRequester(channelFocus) else Modifier)
                                .onFocusChanged { if (it.isFocused) vm.onChannelFocused(stream) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelRow(stream: LiveStreamEntity, number: String, onClick: () -> Unit, modifier: Modifier) {
    FocusItem(onClick = onClick, modifier = modifier) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(number, style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(64.dp))
            Box(Modifier.size(width = 64.dp, height = 40.dp), contentAlignment = Alignment.Center) {
                AsyncImage(
                    model = stream.icon,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(Modifier.width(16.dp))
            Text(stream.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun NowNextHeader(channel: LiveStreamEntity?, epg: List<EpgEntry>) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth().height(120.dp), verticalAlignment = Alignment.CenterVertically) {
        if (channel == null) {
            Text(
                "Choose a channel to see what's on.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Row
        }
        AsyncImage(
            model = channel.icon,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(96.dp),
        )
        Spacer(Modifier.width(20.dp))
        Column(Modifier.weight(1f)) {
            Text(channel.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val now = epg.getOrNull(0)
            val next = epg.getOrNull(1)
            if (now == null) {
                Text(
                    "No programme information",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    "Now  ${formatClock(context, now.start)}–${formatClock(context, now.end)}  ${now.title}",
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                EpgProgress(now)
            }
            if (next != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Next  ${formatClock(context, next.start)}  ${next.title}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
