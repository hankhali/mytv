package io.github.hankhali.mytv.ui.start

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import io.github.hankhali.mytv.ui.Routes
import io.github.hankhali.mytv.ui.appContainer
import io.github.hankhali.mytv.ui.components.LoadingView
import kotlinx.coroutines.flow.first

/**
 * Decides where the app opens: Home when a login is in use, the list of logins when there are
 * some, the welcome screen the very first time, otherwise straight to sign-in.
 */
@Composable
fun StartScreen(onResult: (String) -> Unit) {
    val container = appContainer()
    LaunchedEffect(Unit) {
        val destination = when {
            container.profiles.current() != null -> Routes.HOME
            container.profiles.profiles.first().isNotEmpty() -> Routes.PROFILES
            !container.settings.welcomeSeen.first() -> Routes.WELCOME
            else -> Routes.login()
        }
        onResult(destination)
    }
    LoadingView("Starting…")
}
