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
import io.github.hankhali.mytv.data.db.WatchProgressEntity
import io.github.hankhali.mytv.data.repo.FAVOURITES
import io.github.hankhali.mytv.data.repo.Section
import io.github.hankhali.mytv.ui.comingsoon.ComingSoonScreen
import io.github.hankhali.mytv.ui.comingsoon.Upcoming
import io.github.hankhali.mytv.ui.home.HomeActions
import io.github.hankhali.mytv.ui.home.HomeScreen
import io.github.hankhali.mytv.ui.live.LiveScreen
import io.github.hankhali.mytv.ui.login.LoginScreen
import io.github.hankhali.mytv.ui.profiles.ProfilesScreen
import io.github.hankhali.mytv.ui.search.SearchScreen
import io.github.hankhali.mytv.ui.settings.SettingsScreen
import io.github.hankhali.mytv.ui.start.StartScreen
import io.github.hankhali.mytv.ui.vod.MediaBrowseScreen
import io.github.hankhali.mytv.ui.vod.MovieDetailsScreen
import io.github.hankhali.mytv.ui.vod.SeriesDetailsScreen
import io.github.hankhali.mytv.ui.vod.VodPlayerScreen
import kotlinx.coroutines.launch

object Routes {
    const val START = "start"
    const val LOGIN = "login?profileId={profileId}"
    const val PROFILES = "profiles"
    const val HOME = "home"
    const val LIVE = "live?play={play}&categoryId={categoryId}"
    const val SETTINGS = "settings"
    const val COMING_SOON = "soon/{what}"
    const val MOVIES = "movies"
    const val SERIES = "series"
    const val MOVIE = "movie/{id}"
    const val SHOW = "show/{id}"
    const val PLAY = "play/{kind}/{id}?seriesId={seriesId}&fromStart={fromStart}"
    const val SEARCH = "search?section={section}"

    fun login(profileId: Long? = null) = if (profileId == null) "login" else "login?profileId=$profileId"
    fun live(play: Long? = null, categoryId: String = "") = when {
        play != null -> "live?play=$play&categoryId=${Uri.encode(categoryId)}"
        categoryId.isNotEmpty() -> "live?categoryId=${Uri.encode(categoryId)}"
        else -> "live"
    }
    fun comingSoon(what: Upcoming) = "soon/${what.name}"
    fun movie(id: Long) = "movie/$id"
    fun show(id: Long) = "show/$id"
    fun playMovie(id: Long, fromStart: Boolean) = "play/${WatchProgressEntity.KIND_MOVIE}/$id?fromStart=$fromStart"
    /** [section] null: search channels, movies and series together. */
    fun search(section: Section? = null) = if (section == null) "search" else "search?section=${section.key}"
    fun playEpisode(seriesId: Long, episodeId: Long) = "play/${WatchProgressEntity.KIND_EPISODE}/$episodeId?seriesId=$seriesId"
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
                onAddFree = {
                    scope.launch {
                        container.profiles.addFreeChannels()
                        nav.resetTo(Routes.HOME)
                    }
                },
                onSignInAgain = { id -> nav.navigate(Routes.login(id)) },
                onSwitched = { nav.resetTo(Routes.HOME) },
            )
        }

        composable(Routes.HOME) {
            val soon = { what: Upcoming -> nav.navigate(Routes.comingSoon(what)) }
            HomeScreen(
                HomeActions(
                    onLive = { nav.navigate(Routes.live()) },
                    onMovies = { nav.navigate(Routes.MOVIES) },
                    onSeries = { nav.navigate(Routes.SERIES) },
                    onGuide = { soon(Upcoming.GUIDE) },
                    onCatchUp = { soon(Upcoming.CATCH_UP) },
                    onFavourites = { nav.navigate(Routes.live(categoryId = FAVOURITES)) },
                    onSearch = { nav.navigate(Routes.search()) },
                    onSettings = { nav.navigate(Routes.SETTINGS) },
                    onAccounts = { nav.navigate(Routes.PROFILES) },
                    onWatchChannel = { id, category -> nav.navigate(Routes.live(id, category)) },
                    onNoProfile = { nav.resetTo(Routes.START) },
                    onOpenMovie = { nav.navigate(Routes.movie(it)) },
                    onOpenShow = { nav.navigate(Routes.show(it)) },
                    onResumeMovie = { nav.navigate(Routes.playMovie(it, fromStart = false)) },
                    onResumeEpisode = { show, episode -> nav.navigate(Routes.playEpisode(show, episode)) },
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

        composable(Routes.MOVIES) {
            MediaBrowseScreen(Section.MOVIES, onOpen = { nav.navigate(Routes.movie(it.itemId)) }, onSearch = { nav.navigate(Routes.search(Section.MOVIES)) })
        }

        composable(Routes.SERIES) {
            MediaBrowseScreen(Section.SERIES, onOpen = { nav.navigate(Routes.show(it.itemId)) }, onSearch = { nav.navigate(Routes.search(Section.SERIES)) })
        }

        composable(Routes.MOVIE, arguments = listOf(navArgument("id") { type = NavType.LongType })) {
            MovieDetailsScreen(onPlay = { id, fromStart -> nav.navigate(Routes.playMovie(id, fromStart)) })
        }

        composable(Routes.SHOW, arguments = listOf(navArgument("id") { type = NavType.LongType })) {
            SeriesDetailsScreen(onPlayEpisode = { seriesId, episodeId -> nav.navigate(Routes.playEpisode(seriesId, episodeId)) })
        }

        composable(
            Routes.PLAY,
            arguments = listOf(
                navArgument("kind") { type = NavType.StringType },
                navArgument("id") { type = NavType.LongType },
                navArgument("seriesId") { type = NavType.LongType; defaultValue = -1L },
                navArgument("fromStart") { type = NavType.BoolType; defaultValue = false },
            ),
        ) {
            // Only leave once, even if the video ends and Back is pressed at the same moment.
            VodPlayerScreen(onExit = { if (nav.currentDestination?.route == Routes.PLAY) nav.popBackStack() })
        }

        composable(
            Routes.SEARCH,
            arguments = listOf(navArgument("section") { type = NavType.StringType; nullable = true; defaultValue = null }),
        ) {
            SearchScreen(
                onChannel = { nav.navigate(Routes.live(it.streamId, it.categoryId ?: "")) },
                onMovie = { nav.navigate(Routes.movie(it.itemId)) },
                onShow = { nav.navigate(Routes.show(it.itemId)) },
            )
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
