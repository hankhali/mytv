package io.github.hankhali.mytv.ui.settings

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hankhali.mytv.BuildConfig
import io.github.hankhali.mytv.data.prefs.BufferSize
import io.github.hankhali.mytv.data.prefs.SettingsStore
import io.github.hankhali.mytv.ui.appContainer
import kotlinx.coroutines.launch
import io.github.hankhali.mytv.ui.components.FocusCard
import io.github.hankhali.mytv.ui.theme.AppIcons
import io.github.hankhali.mytv.ui.theme.Brand
import kotlinx.coroutines.delay

/** Settings. More options (languages, clear saved lists) arrive in a later step. */
@Composable
fun SettingsScreen(onAccounts: () -> Unit) {
    val first = remember { FocusRequester() }
    val container = appContainer()
    val scope = rememberCoroutineScope()
    val player by container.settings.playerSettings.collectAsStateWithLifecycle(initialValue = null)
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 120.dp, vertical = 40.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Settings, contentDescription = null, tint = Brand.Accent, modifier = Modifier.size(34.dp))
            Spacer(Modifier.width(14.dp))
            Text("Settings", style = MaterialTheme.typography.displaySmall)
        }
        Spacer(Modifier.height(28.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SettingRow(
                icon = AppIcons.Person,
                title = "Logins",
                text = "Switch to another provider login, add one, or remove one",
                onClick = onAccounts,
                modifier = Modifier.focusRequester(first),
            )
            val buffer = player?.buffer ?: BufferSize.NORMAL
            SettingRow(
                icon = AppIcons.Wifi,
                title = "Picture buffer: ${buffer.label}",
                text = when (buffer) {
                    BufferSize.SMALL -> "Starts fastest. Best on a strong, steady connection."
                    BufferSize.NORMAL -> "A good balance for most homes."
                    BufferSize.LARGE -> "Keeps more video ready, so a weak or patchy connection freezes less. Starts a bit slower."
                } + "  Press OK to change.",
                onClick = {
                    val next = BufferSize.entries[(buffer.ordinal + 1) % BufferSize.entries.size]
                    scope.launch { container.settings.setBuffer(next) }
                },
            )
            val idleMinutes by container.settings.idleMinutes.collectAsStateWithLifecycle(initialValue = SettingsStore.DEFAULT_IDLE_MINUTES)
            val quran by produceState<String?>(initialValue = null) {
                val active = container.profiles.current()
                value = active?.let { container.live.findQuranChannel(it.id)?.name } ?: ""
            }
            // Debug builds get a 2-minute choice, to try this out without waiting hours.
            val choices = if (BuildConfig.DEBUG) listOf(2) + SettingsStore.IDLE_CHOICES else SettingsStore.IDLE_CHOICES
            SettingRow(
                icon = AppIcons.LiveTv,
                title = "When nobody's watching: ${idleLabel(idleMinutes)}",
                text = when {
                    idleMinutes <= 0 -> "Off: Live TV stays on the same channel however long nobody presses a button."
                    quran == "" -> "No Quran channel was found in your channel list, so Live TV will stay on the same channel."
                    else -> "If no button is pressed for ${idleLabel(idleMinutes)} on Live TV, it asks \"Still watching?\" " +
                        "and then switches to ${quran ?: "the Quran channel"}."
                } + "  Press OK to change.",
                onClick = {
                    val next = choices[(choices.indexOf(idleMinutes) + 1) % choices.size]
                    scope.launch { container.settings.setIdleMinutes(next) }
                },
            )
            SettingRow(
                icon = AppIcons.Info,
                title = "About mytv",
                text = "Version ${BuildConfig.VERSION_NAME}",
                onClick = {},
            )
        }
        Spacer(Modifier.height(24.dp))
        Text(
            "If channels keep freezing, try a Large buffer and, if you can, connect the TV box to the router " +
                "with a network cable. Changes apply the next time you start watching.",
            style = MaterialTheme.typography.bodyMedium,
            color = Brand.TextMuted,
        )
    }
    LaunchedEffect(Unit) {
        delay(80)
        runCatching { first.requestFocus() }
    }
}

@Composable
private fun SettingRow(icon: ImageVector, title: String, text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FocusCard(
        onClick = onClick,
        containerColor = Brand.Surface,
        focusedContainerColor = Brand.SurfaceHigh,
        focusedScale = 1.03f,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 22.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).background(Brand.Background, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = Brand.Accent, modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.width(18.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(text, style = MaterialTheme.typography.bodyMedium, color = Brand.TextSecondary)
            }
        }
    }
}

private fun idleLabel(minutes: Int): String = when {
    minutes <= 0 -> "Off"
    minutes < 60 -> "$minutes minutes"
    minutes == 60 -> "1 hour"
    else -> "${minutes / 60} hours"
}
