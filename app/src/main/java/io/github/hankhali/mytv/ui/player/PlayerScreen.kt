package io.github.hankhali.mytv.ui.player

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import io.github.hankhali.mytv.player.buildTrackOptions
import io.github.hankhali.mytv.ui.appViewModel
import io.github.hankhali.mytv.ui.components.AppButton
import io.github.hankhali.mytv.ui.components.EpgProgress
import io.github.hankhali.mytv.ui.components.ErrorPanel
import io.github.hankhali.mytv.ui.components.Spinner
import io.github.hankhali.mytv.ui.live.channelNumber
import io.github.hankhali.mytv.util.formatClock
import kotlinx.coroutines.delay

/**
 * Remote keys while watching:
 *  Up / CH+      next channel          Down / CH-   previous channel
 *  OK / Left / Right   show the info bar (Audio, Subtitles, Channel list)
 *  Menu / Info / Guide  show or hide the info bar
 *  Back          hides the info bar first, then returns to the channel list
 */
@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    onExit: () -> Unit,
    vm: PlayerViewModel = appViewModel { c, handle -> PlayerViewModel(c, handle) },
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val player by vm.player.collectAsStateWithLifecycle()
    val tracks by vm.tracks.collectAsStateWithLifecycle()

    var overlay by remember { mutableStateOf(true) }
    var interaction by remember { mutableIntStateOf(0) }
    var trackDialog by remember { mutableStateOf<Int?>(null) }
    val rootFocus = remember { FocusRequester() }
    val firstButton = remember { FocusRequester() }
    val retryFocus = remember { FocusRequester() }
    val hasError = ui.error != null

    LifecycleStartEffect(vm) {
        vm.onStart()
        onStopOrDispose { vm.onStop() }
    }

    BackHandler(enabled = overlay && !hasError) { overlay = false }

    // Hide the info bar after a few seconds without key presses.
    LaunchedEffect(overlay, interaction, hasError, trackDialog) {
        if (overlay && !hasError && trackDialog == null) {
            delay(6_000)
            overlay = false
        }
    }

    // Keep focus somewhere sensible: Retry on errors, the first button with the bar, else the video.
    LaunchedEffect(overlay, hasError, trackDialog, ui.channel != null) {
        if (trackDialog != null) return@LaunchedEffect
        delay(60)
        val moved = when {
            hasError -> runCatching { retryFocus.requestFocus() }.isSuccess
            overlay -> runCatching { firstButton.requestFocus() }.isSuccess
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
                val down = event.type == KeyEventType.KeyDown
                when (event.key) {
                    Key.DirectionUp, Key.ChannelUp -> {
                        if (down) {
                            vm.zap(+1)
                            overlay = true
                        }
                        true
                    }
                    Key.DirectionDown, Key.ChannelDown -> {
                        if (down) {
                            vm.zap(-1)
                            overlay = true
                        }
                        true
                    }
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.DirectionLeft, Key.DirectionRight ->
                        if (!overlay && !hasError) {
                            // Shown on key-up so the same press doesn't also click the first button.
                            if (!down) overlay = true
                            true
                        } else {
                            false
                        }
                    Key.Menu, Key.Info, Key.Guide -> {
                        if (down) overlay = !overlay
                        true
                    }
                    else -> false
                }
            }
            .focusRequester(rootFocus)
            .focusable(),
    ) {
        val exo = player
        if (exo != null) {
            AndroidView(
                factory = { context ->
                    PlayerView(context).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                        keepScreenOn = true
                        // The video must never take focus away from the remote handling above.
                        isFocusable = false
                        isFocusableInTouchMode = false
                        descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                        this.player = exo
                    }
                },
                update = { it.player = exo },
                onRelease = { it.player = null },
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (ui.buffering && !hasError) {
            Spinner(Modifier.align(Alignment.Center).size(56.dp))
        }

        if (overlay || hasError) {
            ChannelOverlay(
                ui = ui,
                audioCount = buildTrackOptions(tracks, C.TRACK_TYPE_AUDIO).size,
                subtitleCount = buildTrackOptions(tracks, C.TRACK_TYPE_TEXT).size,
                firstButton = firstButton,
                onAudio = { trackDialog = C.TRACK_TYPE_AUDIO },
                onSubtitles = { trackDialog = C.TRACK_TYPE_TEXT },
                onChannelList = onExit,
            )
        }

        val error = ui.error
        if (error != null) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .background(Color(0xCC000000), MaterialTheme.shapes.large),
            ) {
                ErrorPanel(
                    message = error,
                    onRetry = vm::retry,
                    secondaryLabel = "Channel list",
                    onSecondary = onExit,
                    focusRequester = retryFocus,
                    autoFocus = false,
                )
            }
        }
    }

    trackDialog?.let { type ->
        TrackDialog(
            title = if (type == C.TRACK_TYPE_AUDIO) "Audio" else "Subtitles",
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
private fun BoxScope.ChannelOverlay(
    ui: PlayerUiState,
    audioCount: Int,
    subtitleCount: Int,
    firstButton: FocusRequester,
    onAudio: () -> Unit,
    onSubtitles: () -> Unit,
    onChannelList: () -> Unit,
) {
    val context = LocalContext.current
    val channel = ui.channel ?: return
    val muted = Color(0xFFB0B8C4)

    Column(
        Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6000000))))
            .padding(horizontal = 48.dp, vertical = 32.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = channel.icon,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(80.dp),
            )
            Spacer(Modifier.width(20.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "${channelNumber(channel, ui.index)}   ${channel.name}",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val now = ui.epg.getOrNull(0)
                val next = ui.epg.getOrNull(1)
                if (now != null) {
                    Text(
                        "Now  ${formatClock(context, now.start)}–${formatClock(context, now.end)}  ${now.title}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                    EpgProgress(now)
                } else {
                    Text("No programme information", style = MaterialTheme.typography.bodyMedium, color = muted)
                }
                if (next != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Next  ${formatClock(context, next.start)}  ${next.title}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            AppButton(if (audioCount > 1) "Audio ($audioCount)" else "Audio", onAudio, Modifier.focusRequester(firstButton))
            AppButton(if (subtitleCount > 0) "Subtitles ($subtitleCount)" else "Subtitles", onSubtitles)
            AppButton("Channel list", onChannelList)
            Spacer(Modifier.weight(1f))
            Text(
                "▲ ▼ change channel   ·   ${ui.index + 1} of ${ui.count}",
                style = MaterialTheme.typography.bodySmall,
                color = muted,
            )
        }
    }
}
