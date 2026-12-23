package io.github.hankhali.mytv.ui.live

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.hankhali.mytv.data.db.LiveStreamEntity
import io.github.hankhali.mytv.ui.appContainer
import io.github.hankhali.mytv.ui.components.ChannelLogo
import io.github.hankhali.mytv.ui.components.ProgressLine
import io.github.hankhali.mytv.ui.theme.Brand
import io.github.hankhali.mytv.util.UserActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** Seconds the "Still watching?" card shows before switching. */
private const val COUNTDOWN_SECONDS = 60

@Stable
class IdleSwitchState {
    /** Seconds left before switching; null when the card isn't showing. */
    var countdown by mutableStateOf<Int?>(null)
        internal set
    var target by mutableStateOf<LiveStreamEntity?>(null)
        internal set
    var watching by mutableStateOf<LiveStreamEntity?>(null)
        internal set
    private var swallowUntilUp = false

    /**
     * The button that answers "Still watching?" only closes the card: it doesn't also change the
     * channel or open a menu. (The press itself has already counted as someone watching.)
     */
    fun swallow(event: KeyEvent): Boolean {
        if (countdown != null && event.type == KeyEventType.KeyDown) {
            swallowUntilUp = true
            countdown = null
            return true
        }
        if (swallowUntilUp) {
            if (event.type == KeyEventType.KeyUp) swallowUntilUp = false
            return true
        }
        return false
    }
}

/**
 * While a channel plays, waits for the time set in Settings without any button press, shows
 * "Still watching?" for a minute, and then switches to the Quran channel ([onSwitched] then goes
 * full screen). Any button resets the wait. Nothing happens while the app is in the background,
 * when it's switched off, or when the Quran channel is already on.
 */
@Composable
fun rememberIdleSwitch(vm: LiveViewModel, playing: LiveStreamEntity?, onSwitched: () -> Unit): IdleSwitchState {
    val state = remember { IdleSwitchState() }
    val minutes by appContainer().settings.idleMinutes.collectAsStateWithLifecycle(initialValue = 0)
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val resumed = lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    val switched by rememberUpdatedState(onSwitched)

    LaunchedEffect(minutes, playing?.streamId, resumed) {
        state.countdown = null
        if (minutes <= 0 || playing == null || !resumed) return@LaunchedEffect
        val target = vm.idleChannel() ?: return@LaunchedEffect
        if (target.streamId == playing.streamId) return@LaunchedEffect
        state.target = target
        state.watching = playing
        UserActivity.lastInput.collectLatest { last ->
            state.countdown = null
            // The card shows during the last minute, so the switch happens at the time chosen in Settings.
            val wait = minutes * 60_000L - COUNTDOWN_SECONDS * 1_000L - (SystemClock.elapsedRealtime() - last)
            if (wait > 0) delay(wait)
            for (left in COUNTDOWN_SECONDS downTo 1) {
                state.countdown = left
                delay(1_000)
            }
            state.countdown = null
            vm.playIdleChannel(target)
            switched()
        }
    }
    return state
}

/** "Still watching?" in the bottom corner, over the video or the channel guide. */
@Composable
fun IdleCard(state: IdleSwitchState) {
    val left = state.countdown
    val target = state.target
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
        AnimatedVisibility(
            visible = left != null && target != null,
            enter = slideInVertically { it / 2 } + fadeIn(),
            exit = slideOutVertically { it / 2 } + fadeOut(),
        ) {
            if (left == null || target == null) return@AnimatedVisibility
            Column(
                Modifier
                    .padding(40.dp)
                    .widthIn(max = 520.dp)
                    .background(Brand.Surface.copy(alpha = 0.96f), RoundedCornerShape(24.dp))
                    .padding(24.dp),
            ) {
                Text("STILL WATCHING?", style = MaterialTheme.typography.labelLarge, color = Brand.Accent)
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ChannelLogo(target.icon, target.name, Modifier.size(width = 84.dp, height = 58.dp), RoundedCornerShape(10.dp))
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text("Switching in $left", style = MaterialTheme.typography.titleLarge)
                        Text(target.name, style = MaterialTheme.typography.bodyMedium, color = Brand.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.height(14.dp))
                ProgressLine(left / COUNTDOWN_SECONDS.toFloat(), Modifier.fillMaxWidth())
                Spacer(Modifier.height(14.dp))
                Text(
                    "Nobody has pressed a button for a long time. Press any button to keep watching" +
                        (state.watching?.name?.let { " $it." } ?: "."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Brand.TextSecondary,
                )
            }
        }
    }
}
