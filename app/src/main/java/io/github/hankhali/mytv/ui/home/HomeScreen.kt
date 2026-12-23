package io.github.hankhali.mytv.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.hankhali.mytv.data.api.ServerUrl
import io.github.hankhali.mytv.ui.appViewModel
import io.github.hankhali.mytv.ui.components.FocusItem
import io.github.hankhali.mytv.ui.components.LoadingView
import io.github.hankhali.mytv.ui.components.UpdatedLabel
import io.github.hankhali.mytv.util.formatExpiry
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    onLive: () -> Unit,
    onPlay: (streamId: Long, categoryId: String) -> Unit,
    onProfiles: () -> Unit,
    onNoProfile: () -> Unit,
    vm: HomeViewModel = appViewModel { c, _ -> HomeViewModel(c.profiles, c.live, c.settings) },
) {
    val state by vm.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResume() }

    val s = state ?: run {
        LoadingView("Loading…")
        return
    }
    val active = s.profile ?: run {
        LaunchedEffect(Unit) { onNoProfile() }
        return
    }
    val profile = active.profile
    val firstTile = remember { FocusRequester() }

    Column(Modifier.fillMaxSize().padding(horizontal = 56.dp, vertical = 40.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text("mytv", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(4.dp))
                Text(profile.name, style = MaterialTheme.typography.titleLarge)
                Text(
                    listOfNotNull(
                        ServerUrl.displayHost(profile.server),
                        formatExpiry(profile.expiresAt),
                        profile.maxConnections?.let { "Max connections $it" },
                    ).joinToString("  ·  "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            UpdatedLabel(s.lastSync, s.refreshing)
        }

        s.accountProblem?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)
        }
        s.refreshError?.let {
            Spacer(Modifier.height(8.dp))
            Text("Couldn't update channels: $it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }

        Spacer(Modifier.height(40.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            HomeTile("Live TV", "Channels and what's on now", onLive, Modifier.focusRequester(firstTile))
            s.lastWatched?.let { watched ->
                HomeTile("Continue watching", watched.channel.name, { onPlay(watched.channel.streamId, watched.categoryId) })
            }
            HomeTile("Refresh", if (s.refreshing) "Updating…" else "Reload the channel lists now", vm::refreshNow)
            HomeTile("Accounts", "Switch or add an account", onProfiles)
        }

        Spacer(Modifier.height(32.dp))
        Text(
            "Movies and series are coming in the next steps.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    LaunchedEffect(Unit) {
        delay(60)
        runCatching { firstTile.requestFocus() }
    }
}

@Composable
private fun HomeTile(title: String, subtitle: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FocusItem(onClick = onClick, selected = true, modifier = modifier.size(width = 240.dp, height = 140.dp)) {
        Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
