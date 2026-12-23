package io.github.hankhali.mytv.ui.welcome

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.hankhali.mytv.ui.components.AppButton
import io.github.hankhali.mytv.ui.components.KeyHint
import io.github.hankhali.mytv.ui.components.Logo
import io.github.hankhali.mytv.ui.theme.AppIcons
import io.github.hankhali.mytv.ui.theme.Brand
import kotlinx.coroutines.delay

/** Shown once, the very first time the app opens. */
@Composable
fun WelcomeScreen(onStart: () -> Unit, onFreeChannels: () -> Unit) {
    val startFocus = remember { FocusRequester() }

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Brand.Accent.copy(alpha = 0.22f), Color.Transparent),
                    center = androidx.compose.ui.geometry.Offset(0f, 0f),
                    radius = 1400f,
                ),
            ),
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 64.dp, vertical = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Logo(markSize = 56.dp)
                Spacer(Modifier.height(36.dp))
                Text("Welcome to mytv", style = MaterialTheme.typography.displayMedium)
                Spacer(Modifier.height(12.dp))
                Text(
                    "Live TV, movies and series from your TV provider, all in one place.",
                    style = MaterialTheme.typography.titleLarge,
                    color = Brand.TextSecondary,
                )
                Spacer(Modifier.height(40.dp))
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    AppButton(
                        "Sign in with my provider",
                        onStart,
                        Modifier.focusRequester(startFocus),
                        icon = AppIcons.Key,
                        primary = true,
                        big = true,
                    )
                    AppButton("Watch free channels", onFreeChannels, icon = AppIcons.LiveTv, big = true)
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    "No provider? Free channels need no login and nothing to type.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Brand.TextSecondary,
                )
                Spacer(Modifier.height(18.dp))
                KeyHint("▲ ▼", "Choose, then press OK")
            }
            Spacer(Modifier.width(48.dp))
            Column(Modifier.width(380.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Setting up takes a minute", style = MaterialTheme.typography.titleMedium, color = Brand.TextSecondary)
                Step(1, AppIcons.Key, "Have your provider login ready", "The server address, username and password your TV provider sent you.")
                Step(2, AppIcons.Remote, "Type it in once", "We'll fix small typing mistakes for you and remember it.")
                Step(3, AppIcons.LiveTv, "Start watching", "Next time, mytv opens straight to your channels.")
            }
        }
    }

    LaunchedEffect(Unit) {
        delay(80)
        runCatching { startFocus.requestFocus() }
    }
}

@Composable
private fun Step(number: Int, icon: ImageVector, title: String, text: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Brand.Surface, Brand.CardShape)
            .padding(18.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.size(46.dp).background(Brand.SurfaceHigh, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Brand.Accent, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column {
            Text("$number. $title", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = Brand.TextSecondary)
        }
    }
}
