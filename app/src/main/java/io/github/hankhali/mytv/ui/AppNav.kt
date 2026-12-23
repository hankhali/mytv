package io.github.hankhali.mytv.ui

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.hankhali.mytv.ui.comingsoon.ComingSoonScreen
import io.github.hankhali.mytv.ui.comingsoon.Upcoming
import io.github.hankhali.mytv.ui.free.FreeChannelsScreen
import io.github.hankhali.mytv.ui.home.HomeActions
import io.github.hankhali.mytv.ui.home.HomeScreen
import io.github.hankhali.mytv.ui.live.LiveScreen
import io.github.hankhali.mytv.ui.login.LoginScreen
import io.github.hankhali.mytv.ui.profiles.ProfilesScreen
import io.github.hankhali.mytv.ui.settings.SettingsScreen
import io.github.hankhali.mytv.ui.start.StartScreen
import io.github.hankhali.mytv.ui.welcome.WelcomeScreen
import kotlinx.coroutines.launch

object Routes {
    const val START = "start"
    const val WELCOME = "welcome"
    const val LOGIN = "login?profileId={profileId}"
    const val PROFILES = "profiles"
    const val HOME = "home"
    const val LIVE = "live?play={play}&categoryId={categoryId}"
    const val SETTINGS = "settings"
    const val COMING_SOON = "soon/{what}"
    const val FREE = "free"

    fun login(profileId: Long? = null) = if (profileId == null) "login" else "login?profileId=$profileId"
    fun live(play: Long? = null, categoryId: String = "") =
        if (play == null) "live" else "live?play=$play&categoryId=${Uri.encode(categoryId)}"
    fun comingSoon(what: Upcoming) = "soon/${what.name}"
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
    val container = appContainer()
    val scope = rememberCoroutineScope()

    NavHost(navController = nav, startDestination = Routes.START) {
        composable(Routes.START) {
            StartScreen(onResult = { nav.resetTo(it) })
        }

        composable(Routes.WELCOME) {
            WelcomeScreen(
                onStart = {
                    scope.launch { container.settings.setWelcomeSeen() }
                    nav.navigate(Routes.login())
                },
                onFreeChannels = {
                    scope.launch { container.settings.setWelcomeSeen() }
                    nav.navigate(Routes.FREE)
                },
            )
        }

        composable(
            Routes.LOGIN,
            arguments = listOf(navArgument("profileId") { type = NavType.LongType; defaultValue = -1L }),
        ) {
            LoginScreen(
                canCancel = nav.previousBackStackEntry != null,
                onCancel = { nav.popBackStack() },
                onSignedIn = { nav.resetTo(Routes.HOME) },
                onFreeChannels = { nav.navigate(Routes.FREE) },
            )
        }

        composable(Routes.FREE) {
            FreeChannelsScreen(onDone = { nav.resetTo(Routes.HOME) })
        }

        composable(Routes.PROFILES) {
            ProfilesScreen(
                onAdd = { nav.navigate(Routes.login()) },
                onAddFree = { nav.navigate(Routes.FREE) },
                onSignInAgain = { id -> nav.navigate(Routes.login(id)) },
                onSwitched = { nav.resetTo(Routes.HOME) },
            )
        }

        composable(Routes.HOME) {
            val soon = { what: Upcoming -> nav.navigate(Routes.comingSoon(what)) }
            HomeScreen(
                HomeActions(
                    onLive = { nav.navigate(Routes.live()) },
                    onMovies = { soon(Upcoming.MOVIES) },
                    onSeries = { soon(Upcoming.SERIES) },
                    onGuide = { soon(Upcoming.GUIDE) },
                    onCatchUp = { soon(Upcoming.CATCH_UP) },
                    onFavourites = { soon(Upcoming.FAVOURITES) },
                    onSearch = { soon(Upcoming.SEARCH) },
                    onSettings = { nav.navigate(Routes.SETTINGS) },
                    onAccounts = { nav.navigate(Routes.PROFILES) },
                    onWatchChannel = { id, category -> nav.navigate(Routes.live(id, category)) },
                    onNoProfile = { nav.resetTo(Routes.START) },
                ),
            )
        }

        composable(
            Routes.LIVE,
            arguments = listOf(
                navArgument("play") { type = NavType.LongType; defaultValue = -1L },
                navArgument("categoryId") { type = NavType.StringType; defaultValue = "" },
            ),
        ) {
            LiveScreen()
        }

        composable(Routes.SETTINGS) {
            SettingsScreen(onAccounts = { nav.navigate(Routes.PROFILES) })
        }

        composable(Routes.COMING_SOON, arguments = listOf(navArgument("what") { type = NavType.StringType })) { entry ->
            val what = entry.arguments?.getString("what")
                ?.let { name -> Upcoming.entries.firstOrNull { it.name == name } } ?: Upcoming.MOVIES
            ComingSoonScreen(what, onBack = { nav.popBackStack() })
        }
    }
}
