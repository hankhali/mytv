package io.github.hankhali.mytv.ui.vod

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.hankhali.mytv.player.buildTrackOptions
import io.github.hankhali.mytv.ui.appViewModel
import io.github.hankhali.mytv.ui.components.AppButton
import io.github.hankhali.mytv.ui.components.ErrorState
import io.github.hankhali.mytv.ui.components.KeyHint
import io.github.hankhali.mytv.ui.components.ProgressLine
import io.github.hankhali.mytv.ui.components.Spinner
import io.github.hankhali.mytv.ui.components.formatPosition
import io.github.hankhali.mytv.ui.live.PlayerSurface
import io.github.hankhali.mytv.ui.player.TrackDialog
import io.github.hankhali.mytv.ui.theme.AppIcons
import io.github.hankhali.mytv.ui.theme.Brand
import kotlinx.coroutines.delay

/**
 * Full screen movie or episode. Remote keys:
 * OK = pause / play, LEFT / RIGHT = back / forward 10 s (hold to go faster),
 * DOWN = Sound, Subtitles, Next episode, Start over; BACK = leave (your place is saved).
 */
@Composable
fun VodPlayerScreen(
    onExit: () -> Unit,
    vm: VodPlayerViewModel = appViewModel { c, h -> VodPlayerViewModel(c, h) },
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val player by vm.player.collectAsStateWithLifecycle()
    val tracks by vm.tracks.collectAsStateWithLifecycle()
    var controls by remember { mutableStateOf(true) }
    var menu by remember { mutableStateOf(false) }
    var trackDialog by remember { mutableStateOf<Int?>(null) }
    var touched by remember { mutableIntStateOf(0) }
    val rootFocus = remember { FocusRequester() }
    val menuFocus = remember { FocusRequester() }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.onStop() }
    LaunchedEffect(ui.ended) { if (ui.ended) onExit() }

    fun show() {
        controls = true
        touched++
    }

    BackHandler {
        when {
            menu -> {
                menu = false
                runCatching { rootFocus.requestFocus() }
            }
            ui.countdown != null -> vm.cancelCountdown()
            else -> onExit()
        }
    }

    // Controls fade away after a few seconds while playing.
    LaunchedEffect(touched, ui.playing, menu) {
        if (ui.playing && !menu) {
            delay(4_000)
            controls = false
        } else {
            controls = true
        }
    }

    LaunchedEffect(menu) {
        delay(60)
        runCatching { if (menu) menuFocus.requestFocus() else rootFocus.requestFocus() }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocus)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown || trackDialog != null) return@onPreviewKeyEvent false
                if (menu) {
                    // In the button row only Up is ours: it closes the row.
                    if (event.key == Key.DirectionUp) {
                        menu = false
                        show()
                        return@onPreviewKeyEvent true
                    }
                    return@onPreviewKeyEvent false
                }
                if (ui.error != null) return@onPreviewKeyEvent false
                val repeats = event.nativeKeyEvent.repeatCount
                val step = when {
                    repeats > 20 -> 120_000L
                    repeats > 6 -> 60_000L
                    repeats > 0 -> 30_000L
                    else -> 10_000L
                }
                when (event.key) {
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        if (ui.countdown != null) vm.playNext() else vm.togglePause()
                        show()
                        true
                    }
                    Key.MediaPlayPause, Key.MediaPlay, Key.MediaPause, Key.Spacebar -> {
                        vm.togglePause()
                        show()
                        true
                    }
                    Key.DirectionLeft, Key.MediaRewind -> {
                        vm.seekBy(-step)
                        show()
                        true
                    }
                    Key.DirectionRight, Key.MediaFastForward -> {
                        vm.seekBy(step)
                        show()
                        true
                    }
                    Key.DirectionDown, Key.Menu, Key.Info -> {
                        menu = true
                        show()
                        true
                    }
                    Key.DirectionUp -> {
                        show()
                        true
                    }
                    Key.MediaNext -> {
                        vm.playNext()
                        true
                    }
                    else -> false
                }
            }
            .focusable(),
    ) {
        player?.let { PlayerSurface(it, preview = false, modifier = Modifier.fillMaxSize()) }

        if (ui.buffering && ui.error == null) {
            Spinner(Modifier.size(64.dp).align(Alignment.Center))
        } else if (!ui.playing && ui.error == null && ui.countdown == null && player != null) {
            Box(
                Modifier.align(Alignment.Center).size(96.dp).background(Color(0x99000000), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(AppIcons.Play, contentDescription = "Paused", tint = Color.White, modifier = Modifier.size(52.dp))
            }
        }

        AnimatedVisibility(
            visible = controls || menu || ui.error != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().background(Brand.ScrimBottom))
                Column(
                    Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 56.dp, vertical = 36.dp),
                ) {
                    Text(ui.title, style = MaterialTheme.typography.headlineMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    ui.subtitle?.let {
                        Text(it, style = MaterialTheme.typography.titleMedium, color = Brand.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.height(16.dp))
                    val fraction = if (ui.durationMs > 0) ui.positionMs.toFloat() / ui.durationMs else 0f
                    ProgressLine(fraction, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(formatPosition(ui.positionMs), style = MaterialTheme.typography.labelLarge, color = Color.White)
                        Spacer(Modifier.weight(1f))
                        if (ui.durationMs > 0) {
                            Text(
                                "-${formatPosition(ui.durationMs - ui.positionMs)}  ·  ${formatPosition(ui.durationMs)}",
                                style = MaterialTheme.typography.labelLarge,
                                color = Brand.TextSecondary,
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    if (menu) {
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            AppButton("Sound", { trackDialog = C.TRACK_TYPE_AUDIO }, Modifier.focusRequester(menuFocus), icon = AppIcons.Audio)
                            AppButton("Subtitles", { trackDialog = C.TRACK_TYPE_TEXT }, icon = AppIcons.Subtitles)
                            if (ui.next != null) AppButton("Next episode", { menu = false; vm.playNext() }, icon = AppIcons.Play)
                            AppButton("Start over", { menu = false; vm.startOver() }, icon = AppIcons.Refresh)
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                            KeyHint("OK", if (ui.playing) "Pause" else "Play")
                            KeyHint("◀ ▶", "Back / forward (hold to go faster)")
                            KeyHint("▼", "Sound, subtitles and more")
                        }
                    }
                }
            }
        }

        ui.countdown?.let { seconds ->
            val next = ui.next
            if (next != null) {
                Column(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(48.dp)
                        .widthIn(max = 420.dp)
                        .background(Brand.Surface, RoundedCornerShape(18.dp))
                        .padding(22.dp),
                ) {
                    Text("NEXT EPISODE IN $seconds", style = MaterialTheme.typography.labelMedium, color = Brand.Accent)
                    Spacer(Modifier.height(6.dp))
                    Text("${code(next)}  ·  ${next.title}", style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        KeyHint("OK", "Play now")
                        KeyHint("BACK", "Stop")
                    }
                }
            }
        }

        ui.error?.let { message ->
            Box(Modifier.fillMaxSize().background(Color(0xCC000000)), contentAlignment = Alignment.Center) {
                ErrorState(
                    message = message,
                    buttonLabel = "Try again",
                    onButton = vm::retry,
                    title = "Can't play this",
                    secondaryLabel = "Back",
                    onSecondary = onExit,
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

    LaunchedEffect(Unit) {
        delay(60)
        runCatching { rootFocus.requestFocus() }
    }
}
