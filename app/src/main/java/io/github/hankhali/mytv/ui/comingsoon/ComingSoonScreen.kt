package io.github.hankhali.mytv.ui.comingsoon

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.hankhali.mytv.ui.components.AppButton
import io.github.hankhali.mytv.ui.components.EmptyState
import io.github.hankhali.mytv.ui.theme.AppIcons
import kotlinx.coroutines.delay

/** Sections that arrive in later updates. */
enum class Upcoming(val title: String, val icon: ImageVector, val message: String) {
    MOVIES("Movies are on the way", AppIcons.Movie, "Browsing and watching movies arrives in the next update of mytv."),
    SERIES("Series are on the way", AppIcons.Series, "Series, with new episodes showing up straight away, arrive in an update very soon."),
    GUIDE("The TV guide is on the way", AppIcons.Guide, "A full TV guide with every channel and time arrives in a later update."),
    CATCH_UP("Catch Up is on the way", AppIcons.CatchUp, "Watching programmes you missed arrives in a later update."),
    FAVOURITES("Favourites are on the way", AppIcons.Heart, "Soon you'll be able to hold OK on any channel, movie or show to keep it here."),
    SEARCH("Search is on the way", AppIcons.Search, "Searching channels, movies and series arrives in a later update."),
}

@Composable
fun ComingSoonScreen(section: Upcoming, onBack: () -> Unit) {
    val back = remember { FocusRequester() }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        EmptyState(icon = section.icon, title = section.title, message = section.message) {
            AppButton("Back to Home", onBack, Modifier.focusRequester(back), primary = true, big = true)
        }
    }
    LaunchedEffect(Unit) {
        delay(80)
        runCatching { back.requestFocus() }
    }
}
