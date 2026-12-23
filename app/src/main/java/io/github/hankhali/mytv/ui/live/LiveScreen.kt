package io.github.hankhali.mytv.ui.live

import android.widget.Toast
import io.github.hankhali.mytv.data.repo.FAVOURITES
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.media3.exoplayer.ExoPlayer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.hankhali.mytv.data.api.EpgEntry
import io.github.hankhali.mytv.data.db.LiveStreamEntity
import io.github.hankhali.mytv.player.PlaybackState
import io.github.hankhali.mytv.ui.appViewModel
import io.github.hankhali.mytv.ui.components.ChannelLogo
import io.github.hankhali.mytv.ui.components.EmptyState
import io.github.hankhali.mytv.ui.components.ErrorState
import io.github.hankhali.mytv.ui.components.FocusCard
import io.github.hankhali.mytv.ui.components.KeyHint
import io.github.hankhali.mytv.ui.components.ListItemCard
import io.github.hankhali.mytv.ui.components.ProgressLine
import io.github.hankhali.mytv.ui.components.Spinner
import io.github.hankhali.mytv.ui.components.UpdatedLabel
import io.github.hankhali.mytv.ui.components.progress
import io.github.hankhali.mytv.ui.components.rememberNow
import io.github.hankhali.mytv.ui.components.shimmer
import io.github.hankhali.mytv.ui.theme.AppIcons
import io.github.hankhali.mytv.ui.theme.Brand
import io.github.hankhali.mytv.util.formatClock
import kotlinx.coroutines.delay

/** The number shown for a channel: the provider's number, or its position in the list. */
fun channelNumber(stream: LiveStreamEntity, index: Int): String =
    if (stream.num > 0) stream.num.toString() else (index + 1).toString()

/**
 * Live TV: categories on the left, channels in the middle, a small preview with now/next on the
 * right. OK on a channel plays it in the preview; OK again (or OK on the preview) goes full screen.
 */
@Composable
fun LiveScreen(vm: LiveViewModel = appViewModel { c, handle -> LiveViewModel(c, handle) }) {
    val state by vm.state.collectAsStateWithLifecycle()
    val playback by vm.playback.state.collectAsStateWithLifecycle()
    val player by vm.playback.player.collectAsStateWithLifecycle()
    val nowOn by vm.nowOn.collectAsStateWithLifecycle()
    var fullscreen by rememberSaveable { mutableStateOf(vm.startFullscreen.value) }

    LifecycleStartEffect(vm) {
        vm.playback.onStart()
        onStopOrDispose { vm.playback.onStop() }
    }

    val idle = rememberIdleSwitch(vm, playback.channel, onSwitched = { fullscreen = true })
    Box(Modifier.fillMaxSize().onPreviewKeyEvent { idle.swallow(it) }) {
        LiveContent(vm, state, playback, player, nowOn, fullscreen, setFullscreen = { fullscreen = it })
        IdleCard(idle)
    }
}

@Composable
private fun LiveContent(
    vm: LiveViewModel,
    state: LiveUiState,
    playback: PlaybackState,
    player: ExoPlayer?,
    nowOn: Map<Long, EpgEntry?>,
    fullscreen: Boolean,
    setFullscreen: (Boolean) -> Unit,
) {
    val exo = player
    if (fullscreen && exo != null && playback.channel != null) {
        LiveFullscreen(
            vm = vm,
            player = exo,
            playback = playback,
            categories = state.categories.orEmpty(),
            nowOn = nowOn,
            onExit = { setFullscreen(false) },
        )
        return
    }

    val categories = state.categories
    val channels = state.channels
    // Favourites and "All channels" are always listed, so real data means more than those two.
    val hasData = (categories?.size ?: 0) > 2 || !channels.isNullOrEmpty()
    val error = state.refreshError

    when {
        !hasData && error != null && !state.refreshing -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            ErrorState(message = error, buttonLabel = "Try again", onButton = { vm.refresh(force = true) }, icon = AppIcons.Wifi)
        }
        !hasData && categories != null && state.lastSync != null && !state.refreshing ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ErrorState(
                    title = "No channels yet",
                    message = "Your provider hasn't given this login any live channels.",
                    icon = AppIcons.LiveTv,
                    buttonLabel = "Check again",
                    onButton = { vm.refresh(force = true) },
                )
            }
        else -> LiveBrowse(
            state = state,
            playback = playback,
            player = exo,
            nowOn = nowOn,
            vm = vm,
            onFullscreen = { setFullscreen(true) },
        )
    }
}

@Composable
private fun LiveBrowse(
    state: LiveUiState,
    playback: PlaybackState,
    player: androidx.media3.exoplayer.ExoPlayer?,
    nowOn: Map<Long, EpgEntry?>,
    vm: LiveViewModel,
    onFullscreen: () -> Unit,
) {
    val categories = state.categories
    val channels = state.channels
    val selected = state.selectedCategoryId
    val categoryListState = rememberLazyListState()
    val channelListState = rememberLazyListState()
    val categoryFocus = remember { FocusRequester() }
    val channelFocus = remember { FocusRequester() }
    var initialFocusDone by remember { mutableStateOf(false) }
    val playingId = playback.channel?.streamId
    val context = LocalContext.current
    val toggleFavourite: (LiveStreamEntity) -> Unit = { stream ->
        vm.toggleFavourite(stream) { added ->
            val text = if (added) "${stream.name} added to Favourites" else "${stream.name} removed from Favourites"
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        }
    }
    val targetId = channels?.let { list ->
        val wanted = playingId ?: state.focusTargetId
        list.firstOrNull { it.streamId == wanted }?.streamId ?: list.firstOrNull()?.streamId
    }

    // On open (and when coming back from full screen): put the cursor on the channel last watched.
    LaunchedEffect(channels != null, targetId, categories?.size) {
        if (initialFocusDone || channels == null || categories == null) return@LaunchedEffect
        val categoryIndex = categories.indexOfFirst { it.id == selected }.coerceAtLeast(0)
        // Keep a few rows above the selected category in view, so Favourites at the top stays visible.
        categoryListState.scrollToItem((categoryIndex - 3).coerceAtLeast(0))
        if (channels.isEmpty()) {
            delay(80)
            initialFocusDone = runCatching { categoryFocus.requestFocus() }.isSuccess
        } else {
            channelListState.scrollToItem((channels.indexOfFirst { it.streamId == targetId } - 2).coerceAtLeast(0))
            delay(80)
            initialFocusDone = runCatching { channelFocus.requestFocus() }.isSuccess
        }
    }

    // Moving to another category starts its channel list at the top.
    LaunchedEffect(selected) {
        if (initialFocusDone) channelListState.scrollToItem(0)
    }

    Column(Modifier.fillMaxSize().padding(start = 32.dp, end = 32.dp, top = 24.dp)) {
        // Header
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(48.dp)) {
            Box(Modifier.size(40.dp).background(Brand.LiveGradient, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                Icon(AppIcons.LiveTv, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(14.dp))
            Text("Live TV", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.width(20.dp))
            state.refreshError?.let {
                Icon(AppIcons.Warning, contentDescription = null, tint = Brand.Problem, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Couldn't update just now", style = MaterialTheme.typography.labelMedium, color = Brand.Problem)
            }
            Spacer(Modifier.weight(1f))
            UpdatedLabel(state.lastSync, state.refreshing)
        }
        Spacer(Modifier.height(14.dp))

        Row(Modifier.fillMaxSize()) {
            // Categories
            Column(Modifier.width(214.dp).fillMaxHeight()) {
                ColumnTitle("Categories")
                if (categories == null) {
                    SkeletonList(rows = 8, rowHeight = 44)
                } else {
                    LazyColumn(
                        state = categoryListState,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 24.dp),
                    ) {
                        items(categories, key = { it.id }) { category ->
                            ListItemCard(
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
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.width(14.dp))

            // Channels
            Column(Modifier.weight(1f).fillMaxHeight()) {
                ColumnTitle(categories?.firstOrNull { it.id == selected }?.name ?: "Channels")
                when {
                    channels == null -> SkeletonList(rows = 6, rowHeight = 64)
                    channels.isEmpty() && selected == FAVOURITES -> EmptyState(
                        icon = AppIcons.Heart,
                        title = "No favourites yet",
                        message = "Go to any channel and hold OK for a second. It will show up here, " +
                            "and you can hold OK again to take it off.",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    channels.isEmpty() -> EmptyState(
                        icon = AppIcons.LiveTv,
                        title = "Nothing here",
                        message = "There are no channels in this category. Pick another one on the left.",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    else -> LazyColumn(
                        state = channelListState,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 24.dp),
                    ) {
                        itemsIndexed(channels, key = { _, s -> s.streamId }) { index, stream ->
                            LaunchedEffect(stream.streamId) {
                                delay(250)
                                vm.loadNowOn(stream.streamId)
                            }
                            ChannelRow(
                                stream = stream,
                                number = channelNumber(stream, index),
                                now = nowOn[stream.streamId],
                                playing = stream.streamId == playingId,
                                favourite = stream.streamId in state.favouriteIds,
                                onLongClick = { toggleFavourite(stream) },
                                onClick = {
                                    if (vm.playback.isPlaying(stream.streamId)) onFullscreen() else vm.play(stream)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (stream.streamId == targetId) Modifier.focusRequester(channelFocus) else Modifier),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.width(18.dp))

            // Preview
            Column(Modifier.width(336.dp).fillMaxHeight().padding(top = 6.dp)) {
                PreviewBox(playback, player, onFullscreen, onRetry = { vm.playback.retry() })
                Spacer(Modifier.height(16.dp))
                PreviewInfo(playback)
                Spacer(Modifier.weight(1f))
                Column(Modifier.padding(bottom = 22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (playingId == null) {
                        KeyHint("OK", "Watch the channel here")
                    } else {
                        KeyHint("OK", "Full screen")
                    }
                    KeyHint("HOLD OK", "Add to or remove from Favourites")
                    KeyHint("BACK", "Back to Home")
                }
            }
        }
    }
}

@Composable
private fun ColumnTitle(text: String) {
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
private fun SkeletonList(rows: Int, rowHeight: Int) {
    Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(rows) {
            Box(Modifier.fillMaxWidth().height(rowHeight.dp).shimmer())
        }
    }
}

@Composable
private fun ChannelRow(
    stream: LiveStreamEntity,
    number: String,
    now: EpgEntry?,
    playing: Boolean,
    favourite: Boolean,
    onLongClick: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val time = rememberNow()
    var focused by remember { mutableStateOf(false) }
    ListItemCard(
        onClick = onClick,
        onLongClick = onLongClick,
        selected = playing,
        modifier = modifier.onFocusChanged { focused = it.hasFocus },
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                number,
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.End,
                modifier = Modifier.width(38.dp),
            )
            Spacer(Modifier.width(12.dp))
            ChannelLogo(stream.icon, stream.name, Modifier.size(width = 60.dp, height = 42.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stream.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (favourite) {
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            AppIcons.HeartFilled,
                            contentDescription = "In Favourites",
                            tint = if (focused) Brand.OnAccent else Brand.Accent,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    if (playing) {
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            AppIcons.Audio,
                            contentDescription = "Playing",
                            tint = if (focused) Brand.OnAccent else Brand.Accent,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Text(
                    now?.title ?: " ",
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (focused) Brand.OnAccent.copy(alpha = 0.8f) else Brand.TextMuted,
                )
                if (now != null) {
                    Spacer(Modifier.height(4.dp))
                    ProgressLine(
                        now.progress(time),
                        Modifier.width(120.dp),
                        color = if (focused) Brand.OnAccent else Brand.Accent,
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewBox(
    playback: PlaybackState,
    player: androidx.media3.exoplayer.ExoPlayer?,
    onFullscreen: () -> Unit,
    onRetry: () -> Unit,
) {
    val playing = player != null && playback.channel != null
    val shape = RoundedCornerShape(18.dp)
    FocusCard(
        onClick = { if (playback.error != null) onRetry() else onFullscreen() },
        shape = shape,
        containerColor = Color.Black,
        focusedScale = 1.04f,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .focusProperties { canFocus = playing },
    ) {
        if (playing && player != null) {
            PlayerSurface(player, preview = true, modifier = Modifier.fillMaxSize().clip(shape))
            if (playback.buffering && playback.error == null) {
                Spinner(Modifier.align(Alignment.Center).size(40.dp))
            }
            playback.error?.let {
                Column(
                    Modifier.fillMaxSize().background(Color(0xCC000000)).padding(16.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(AppIcons.Warning, contentDescription = null, tint = Brand.Problem, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.height(8.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, maxLines = 3)
                    Spacer(Modifier.height(6.dp))
                    Text("Press OK to try again", style = MaterialTheme.typography.labelSmall, color = Brand.TextSecondary)
                }
            }
            if (playback.error == null) {
                Row(
                    Modifier.align(Alignment.TopStart).padding(10.dp).background(Brand.Accent, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text("LIVE", style = MaterialTheme.typography.labelSmall, color = Brand.OnAccent)
                }
                Icon(
                    AppIcons.Fullscreen,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp).size(22.dp),
                )
            }
        } else {
            Column(
                Modifier.fillMaxSize().background(Brand.Surface).padding(20.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(AppIcons.Play, contentDescription = null, tint = Brand.TextMuted, modifier = Modifier.size(40.dp))
                Spacer(Modifier.height(10.dp))
                Text(
                    "Pick a channel and press OK to watch it here",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Brand.TextSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun PreviewInfo(playback: PlaybackState) {
    val context = LocalContext.current
    val time = rememberNow()
    val channel = playback.channel ?: return
    Row(verticalAlignment = Alignment.CenterVertically) {
        ChannelLogo(channel.icon, channel.name, Modifier.size(width = 52.dp, height = 36.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            "${channelNumber(channel, playback.index)}  ${channel.name}",
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    Spacer(Modifier.height(14.dp))
    val now = playback.epg.getOrNull(0)
    val next = playback.epg.getOrNull(1)
    if (now == null) {
        Text("No TV guide for this channel", style = MaterialTheme.typography.bodyMedium, color = Brand.TextMuted)
        return
    }
    Text("NOW", style = MaterialTheme.typography.labelSmall, color = Brand.Accent)
    Text(now.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    Spacer(Modifier.height(6.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(formatClock(context, now.start), style = MaterialTheme.typography.labelSmall, color = Brand.TextSecondary)
        Spacer(Modifier.width(8.dp))
        ProgressLine(now.progress(time), Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Text(formatClock(context, now.end), style = MaterialTheme.typography.labelSmall, color = Brand.TextSecondary)
    }
    if (next != null) {
        Spacer(Modifier.height(12.dp))
        Text("NEXT · ${formatClock(context, next.start)}", style = MaterialTheme.typography.labelSmall, color = Brand.TextMuted)
        Text(next.title, style = MaterialTheme.typography.bodyMedium, color = Brand.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

