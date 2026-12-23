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
import io.github.hankhali.mytv.BuildConfig
import io.github.hankhali.mytv.ui.components.FocusCard
import io.github.hankhali.mytv.ui.theme.AppIcons
import io.github.hankhali.mytv.ui.theme.Brand
import kotlinx.coroutines.delay

/** Settings. More options (picture buffer, languages, clear saved lists) arrive in a later step. */
@Composable
fun SettingsScreen(onAccounts: () -> Unit) {
    val first = remember { FocusRequester() }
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
            SettingRow(
                icon = AppIcons.Info,
                title = "About mytv",
                text = "Version ${BuildConfig.VERSION_NAME}",
                onClick = {},
            )
        }
        Spacer(Modifier.height(24.dp))
        Text(
            "Picture and sound options, languages and more are coming in a later update.",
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
