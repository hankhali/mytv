package io.github.hankhali.mytv.ui

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.hankhali.mytv.ui.home.HomeScreen
import io.github.hankhali.mytv.ui.live.LiveScreen
import io.github.hankhali.mytv.ui.login.LoginScreen
import io.github.hankhali.mytv.ui.player.PlayerScreen
import io.github.hankhali.mytv.ui.profiles.ProfilesScreen
import io.github.hankhali.mytv.ui.start.StartScreen

object Routes {
    const val START = "start"
    const val LOGIN = "login?profileId={profileId}"
    const val PROFILES = "profiles"
    const val HOME = "home"
    const val LIVE = "live"
    const val PLAYER_LIVE = "player/live/{streamId}?categoryId={categoryId}"

    fun login(profileId: Long? = null) = if (profileId == null) "login" else "login?profileId=$profileId"
    fun playerLive(streamId: Long, categoryId: String) = "player/live/$streamId?categoryId=${Uri.encode(categoryId)}"
}

/** Goes to [route] and clears everything behind it, so Back from there leaves the app. */
private fun NavHostController.resetTo(route: String) {
    navigate(route) {
        popUpTo(graph.id) { inclusive = true }
        launchSingleTop = true
    }
}

@Composable
fun AppNav() {
    val nav = rememberNavController()

    NavHost(navController = nav, startDestination = Routes.START) {
        composable(Routes.START) {
            StartScreen(onResult = { nav.resetTo(it) })
        }

        composable(
            Routes.LOGIN,
            arguments = listOf(navArgument("profileId") { type = NavType.LongType; defaultValue = -1L }),
        ) {
            LoginScreen(
                canCancel = nav.previousBackStackEntry != null,
                onCancel = { nav.popBackStack() },
                onSignedIn = { nav.resetTo(Routes.HOME) },
            )
        }

        composable(Routes.PROFILES) {
            ProfilesScreen(
                onAdd = { nav.navigate(Routes.login()) },
                onSignInAgain = { id -> nav.navigate(Routes.login(id)) },
                onSwitched = { nav.resetTo(Routes.HOME) },
            )
        }

        composable(Routes.HOME) {
            HomeScreen(
                onLive = { nav.navigate(Routes.LIVE) },
                onPlay = { id, category -> nav.navigate(Routes.playerLive(id, category)) },
                onProfiles = { nav.navigate(Routes.PROFILES) },
                onNoProfile = { nav.resetTo(Routes.START) },
            )
        }

        composable(Routes.LIVE) {
            LiveScreen(onPlay = { id, category -> nav.navigate(Routes.playerLive(id, category)) })
        }

        composable(
            Routes.PLAYER_LIVE,
            arguments = listOf(
                navArgument("streamId") { type = NavType.LongType },
                navArgument("categoryId") { type = NavType.StringType; defaultValue = "" },
            ),
        ) {
            PlayerScreen(onExit = { nav.popBackStack() })
        }
    }
}
