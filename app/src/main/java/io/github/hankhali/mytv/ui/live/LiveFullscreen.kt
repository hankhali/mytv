package io.github.hankhali.mytv.ui.live

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.hankhali.mytv.data.api.EpgEntry
import io.github.hankhali.mytv.data.db.LiveStreamEntity
import io.github.hankhali.mytv.player.PlaybackState
import io.github.hankhali.mytv.player.buildTrackOptions
import io.github.hankhali.mytv.ui.components.AppButton
import io.github.hankhali.mytv.ui.components.ChannelLogo
import io.github.hankhali.mytv.ui.components.ErrorState
import io.github.hankhali.mytv.ui.components.KeyHint
import io.github.hankhali.mytv.ui.components.ListItemCard
import io.github.hankhali.mytv.ui.components.ProgressLine
import io.github.hankhali.mytv.ui.components.Spinner
import io.github.hankhali.mytv.ui.components.progress
import io.github.hankhali.mytv.ui.components.rememberNow
import io.github.hankhali.mytv.ui.player.TrackDialog
import io.github.hankhali.mytv.ui.theme.AppIcons
import io.github.hankhali.mytv.ui.theme.Brand
import io.github.hankhali.mytv.util.formatClock
import kotlinx.coroutines.delay

private enum class Overlay { NONE, BANNER, INFO, LIST }

/**
 * Full screen live TV. Remote keys:
 *  ▲ / CH+  next channel            ▼ / CH-  previous channel
 *  OK       show the info bar (Audio, Subtitles)
 *  ◀        channel list over the video
 *  BACK     closes whatever is open, then returns to the channel guide
 */
@Composable
fun LiveFullscreen(
    vm: LiveViewModel,
    player: ExoPlayer,
    playback: PlaybackState,
    categories: List<CategoryItem>,
    nowOn: Map<Long, EpgEntry?>,
    onExit: () -> Unit,
) {
    val tracks by vm.playback.tracks.collectAsStateWithLifecycle()
    var overlay by remember { mutableStateOf(Overlay.BANNER) }
    var interaction by remember { mutableIntStateOf(0) }
    var trackDialog by remember { mutableStateOf<Int?>(null) }
    val rootFocus = remember { FocusRequester() }
    val infoFocus = remember { FocusRequester() }
    val retryFocus = remember { FocusRequester() }
    val hasError = playback.error != null

    BackHandler {
        when (overlay) {
            Overlay.LIST, Overlay.INFO -> overlay = Overlay.NONE
            Overlay.BANNER, Overlay.NONE -> onExit()
        }
    }

    // The banner and info bar hide themselves after a few seconds without key presses.
    LaunchedEffect(overlay, interaction, hasError, trackDialog) {
        if ((overlay == Overlay.BANNER || overlay == Overlay.INFO) && !hasError && trackDialog == null) {
            delay(if (overlay == Overlay.BANNER) 4_000 else 7_000)
            overlay = Overlay.NONE
        }
    }

    // Keep focus somewhere sensible.
    LaunchedEffect(overlay, hasError, trackDialog) {
        if (trackDialog != null || overlay == Overlay.LIST) return@LaunchedEffect
        delay(60)
        val moved = when {
            hasError -> runCatching { retryFocus.requestFocus() }.isSuccess
            overlay == Overlay.INFO -> runCatching { infoFocus.requestFocus() }.isSuccess
            else -> false
        }
        if (!moved) runCatching { rootFocus.requestFocus() }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { event ->
                interaction++
                if (overlay == Overlay.LIST || trackDialog != null) return@onPreviewKeyEvent false
                val down = event.type == KeyEventType.KeyDown
                when (event.key) {
                    Key.DirectionUp, Key.ChannelUp -> {
                        if (down) {
                            vm.playback.zap(+1)
                            if (overlay != Overlay.INFO) overlay = Overlay.BANNER
                        }
                        true
                    }
                    Key.DirectionDown, Key.ChannelDown -> {
                        if (down) {
                            vm.playback.zap(-1)
                            if (overlay != Overlay.INFO) overlay = Overlay.BANNER
                        }
                        true
                    }
                    Key.DirectionLeft -> if (overlay != Overlay.INFO && !hasError) {
                        if (!down) overlay = Overlay.LIST
                        true
                    } else {
                        false
                    }
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.DirectionRight ->
                        if (overlay != Overlay.INFO && !hasError) {
                            // Opened on key-up so the same press doesn't also click a button.
                            if (!down) overlay = Overlay.INFO
                            true
                        } else {
                            false
                        }
                    Key.Menu, Key.Info, Key.Guide -> {
                        if (down) overlay = if (overlay == Overlay.INFO) Overlay.NONE else Overlay.INFO
                        true
                    }
                    else -> false
                }
            }
            .focusRequester(rootFocus)
            .focusable(),
    ) {
        PlayerSurface(player, preview = false, modifier = Modifier.fillMaxSize())

        if (playback.buffering && !hasError) {
            Spinner(Modifier.align(Alignment.Center).size(60.dp))
        }

        AnimatedVisibility(
            visible = overlay == Overlay.BANNER || overlay == Overlay.INFO,
            enter = slideInVertically { it / 2 } + fadeIn(),
            exit = slideOutVertically { it / 2 } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            InfoBar(
                playback = playback,
                showButtons = overlay == Overlay.INFO,
                audioCount = buildTrackOptions(tracks, C.TRACK_TYPE_AUDIO).size,
                subtitleCount = buildTrackOptions(tracks, C.TRACK_TYPE_TEXT).size,
                firstButton = infoFocus,
                onAudio = { trackDialog = C.TRACK_TYPE_AUDIO },
                onSubtitles = { trackDialog = C.TRACK_TYPE_TEXT },
                onChannelList = { overlay = Overlay.LIST },
            )
        }

        AnimatedVisibility(
            visible = overlay == Overlay.LIST,
            enter = slideInHorizontally { -it } + fadeIn(),
            exit = slideOutHorizontally { -it } + fadeOut(),
        ) {
            ChannelListOverlay(
                playback = playback,
                categoryName = categories.firstOrNull { it.id == playback.categoryId }?.name ?: "All channels",
                nowOn = nowOn,
                onLoadNow = vm::loadNowOn,
                onPick = { channel ->
                    if (channel.streamId != playback.channel?.streamId) vm.playFromOverlay(channel)
                    overlay = Overlay.BANNER
                },
            )
        }

        playback.error?.let { message ->
            Box(Modifier.fillMaxSize().background(Color(0xD9000000)), contentAlignment = Alignment.Center) {
                ErrorState(
                    title = "This channel isn't playing",
                    message = message,
                    buttonLabel = "Try again",
                    onButton = { vm.playback.retry() },
                    secondaryLabel = "Other channels",
                    onSecondary = { overlay = Overlay.LIST },
                    focusRequester = retryFocus,
                    autoFocus = false,
                )
            }
        }
    }

    trackDialog?.let { type ->
        TrackDialog(
            title = if (type == C.TRACK_TYPE_AUDIO) "Sound" else "Subtitles",
            options = buildTrackOptions(tracks, type),
            allowOff = type == C.TRACK_TYPE_TEXT,
            onSelect = { option ->
                vm.selectTrack(type, option)
                trackDialog = null
            },
            onDismiss = { trackDialog = null },
        )
    }
}

@Composable
private fun InfoBar(
    playback: PlaybackState,
    showButtons: Boolean,
    audioCount: Int,
    subtitleCount: Int,
    firstButton: FocusRequester,
    onAudio: () -> Unit,
    onSubtitles: () -> Unit,
    onChannelList: () -> Unit,
) {
    val context = LocalContext.current
    val time = rememberNow()
    val channel = playback.channel ?: return
    val now = playback.epg.getOrNull(0)
    val next = playback.epg.getOrNull(1)

    Column(
        Modifier
            .fillMaxWidth()
            .background(Brand.ScrimBottom)
            .padding(start = 56.dp, end = 56.dp, top = 80.dp, bottom = 36.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChannelLogo(channel.icon, channel.name, Modifier.size(width = 104.dp, height = 72.dp), RoundedCornerShape(14.dp))
            Spacer(Modifier.width(22.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.background(Brand.Accent, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 2.dp)) {
                        Text(channelNumber(channel, playback.index), style = MaterialTheme.typography.titleMedium, color = Brand.OnAccent)
                    }
                    Spacer(Modifier.width(14.dp))
                    Text(
                        channel.name,
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(10.dp))
                if (now != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("NOW", style = MaterialTheme.typography.labelMedium, color = Brand.Accent)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            now.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(Modifier.width(14.dp))
                        Text(
                            "${formatClock(context, now.start)} – ${formatClock(context, now.end)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Brand.TextSecondary,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    ProgressLine(now.progress(time), Modifier.width(420.dp))
                    if (next != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "NEXT  ${formatClock(context, next.start)}  ${next.title}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Brand.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    Text("No TV guide for this channel", style = MaterialTheme.typography.bodyLarge, color = Brand.TextSecondary)
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (showButtons) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    AppButton(
                        if (audioCount > 1) "Sound ($audioCount)" else "Sound",
                        onAudio,
                        Modifier.focusRequester(firstButton),
                        icon = AppIcons.Audio,
                    )
                    AppButton(if (subtitleCount > 0) "Subtitles ($subtitleCount)" else "Subtitles", onSubtitles, icon = AppIcons.Subtitles)
                    AppButton("Channel list", onChannelList, icon = AppIcons.List)
                }
            }
            Spacer(Modifier.weight(1f))
            // With the buttons showing there is less room, and "Channel list" is already a button.
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                KeyHint("▲ ▼", "Change channel")
                if (!showButtons) {
                    KeyHint("◀", "Channel list")
                    KeyHint("OK", "More")
                }
                KeyHint("BACK", if (showButtons) "Hide" else "Exit full screen")
            }
        }
    }
}

@Composable
private fun ChannelListOverlay(
    playback: PlaybackState,
    categoryName: String,
    nowOn: Map<Long, EpgEntry?>,
    onLoadNow: (Long) -> Unit,
    onPick: (LiveStreamEntity) -> Unit,
) {
    val listState = rememberLazyListState()
    val currentFocus = remember { FocusRequester() }
    val list = playback.list
    val current = playback.index.coerceIn(0, (list.size - 1).coerceAtLeast(0))

    LaunchedEffect(Unit) {
        listState.scrollToItem((current - 3).coerceAtLeast(0))
        delay(80)
        runCatching { currentFocus.requestFocus() }
    }

    Row(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .width(440.dp)
                .fillMaxHeight()
                .background(Color(0xF20B0E14))
                .padding(top = 30.dp),
        ) {
            Text(
                categoryName,
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 28.dp),
            )
            Text(
                "${list.size} channels",
                style = MaterialTheme.typography.labelMedium,
                color = Brand.TextSecondary,
                modifier = Modifier.padding(horizontal = 28.dp),
            )
            Spacer(Modifier.height(12.dp))
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp, top = 6.dp),
                modifier = Modifier.weight(1f),
            ) {
                itemsIndexed(list, key = { _, s -> s.streamId }) { index, stream ->
                    LaunchedEffect(stream.streamId) {
                        delay(250)
                        onLoadNow(stream.streamId)
                    }
                    var focused by remember { mutableStateOf(false) }
                    val playing = index == current
                    ListItemCard(
                        onClick = { onPick(stream) },
                        selected = playing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { focused = it.hasFocus }
                            .then(if (playing) Modifier.focusRequester(currentFocus) else Modifier),
                    ) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                channelNumber(stream, index),
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = TextAlign.End,
                                modifier = Modifier.width(40.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            ChannelLogo(stream.icon, stream.name, Modifier.size(width = 54.dp, height = 38.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(stream.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    nowOn[stream.streamId]?.title ?: " ",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (focused) Brand.OnAccent.copy(alpha = 0.8f) else Brand.TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (playing) {
                                Icon(
                                    AppIcons.Audio,
                                    contentDescription = "Playing",
                                    tint = if (focused) Brand.OnAccent else Brand.Accent,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
            Row(Modifier.padding(horizontal = 28.dp, vertical = 18.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                KeyHint("OK", "Watch")
                KeyHint("BACK", "Close list")
            }
        }
        Box(Modifier.width(120.dp).fillMaxHeight().background(Brand.ScrimLeft))
    }
}
