package io.github.hankhali.mytv.ui.start

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import io.github.hankhali.mytv.ui.Routes
import io.github.hankhali.mytv.ui.appContainer
import io.github.hankhali.mytv.ui.components.LoadingView
import kotlinx.coroutines.flow.first

/**
 * Decides where the app opens: Home when a login is in use, the list of logins when there are
 * some but none is chosen. The very first time, the free channels are set up and Home opens
 * straight away: nothing to read or type first.
 */
@Composable
fun StartScreen(onResult: (String) -> Unit) {
    val container = appContainer()
    LaunchedEffect(Unit) {
        container.profiles.foldOldFreePacks()
        val destination = when {
            container.profiles.current() != null -> Routes.HOME
            container.profiles.profiles.first().isNotEmpty() -> Routes.PROFILES
            else -> {
                container.profiles.addFreeChannels()
                Routes.HOME
            }
        }
        onResult(destination)
    }
    LoadingView("Starting…")
}
