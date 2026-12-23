package io.github.hankhali.mytv.ui.home

import android.app.Activity
import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import io.github.hankhali.mytv.data.db.MediaItemEntity
import io.github.hankhali.mytv.ui.appViewModel
import io.github.hankhali.mytv.ui.components.PosterCard
import io.github.hankhali.mytv.ui.components.formatPosition
import io.github.hankhali.mytv.ui.components.ChannelLogo
import io.github.hankhali.mytv.ui.components.ConfirmDialog
import io.github.hankhali.mytv.ui.components.FocusCard
import io.github.hankhali.mytv.ui.components.LoadingView
import io.github.hankhali.mytv.ui.components.Logo
import io.github.hankhali.mytv.ui.components.ProgressLine
import io.github.hankhali.mytv.ui.components.SectionTitle
import io.github.hankhali.mytv.ui.components.Spinner
import io.github.hankhali.mytv.ui.components.UpdatedLabel
import io.github.hankhali.mytv.ui.components.progress
import io.github.hankhali.mytv.ui.components.rememberNow
import io.github.hankhali.mytv.ui.theme.AppIcons
import io.github.hankhali.mytv.ui.theme.Brand
import io.github.hankhali.mytv.util.formatClock
import io.github.hankhali.mytv.util.formatDate
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Where each Home button goes. */
class HomeActions(
    val onLive: () -> Unit,
    val onMovies: () -> Unit,
    val onSeries: () -> Unit,
    val onGuide: () -> Unit,
    val onCatchUp: () -> Unit,
    val onFavourites: () -> Unit,
    val onSearch: () -> Unit,
    val onSettings: () -> Unit,
    val onAccounts: () -> Unit,
    val onWatchChannel: (streamId: Long, categoryId: String) -> Unit,
    val onNoProfile: () -> Unit,
    val onOpenMovie: (Long) -> Unit,
    val onOpenShow: (Long) -> Unit,
    val onResumeMovie: (Long) -> Unit,
    val onResumeEpisode: (seriesId: Long, episodeId: Long) -> Unit,
)

@Composable
fun HomeScreen(
    actions: HomeActions,
    vm: HomeViewModel = appViewModel { c, _ -> HomeViewModel(c.profiles, c.live, c.settings, c.vod) },
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val media by vm.media.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResume() }
    var askExit by remember { mutableStateOf(false) }
    val activity = LocalContext.current as? Activity

    BackHandler { askExit = true }
    if (askExit) {
        ConfirmDialog(
            title = "Exit mytv?",
            message = "",
            confirmLabel = "Exit",
            dismissLabel = "Stay",
            onConfirm = { activity?.finish() },
            onDismiss = { askExit = false },
        )
    }

    val s = state ?: run {
        LoadingView("Getting things ready…")
        return
    }
    val active = s.profile ?: run {
        LaunchedEffect(Unit) { actions.onNoProfile() }
        return
    }
    val profile = active.profile
    val liveTile = remember { FocusRequester() }

    Column(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to Brand.Accent.copy(alpha = 0.10f),
                    0.35f to Color.Transparent,
                ),
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 44.dp, vertical = 26.dp),
    ) {
        TopBar(
            accountName = profile.name,
            expiresAt = profile.expiresAt,
            isFree = profile.isPlaylist,
            lastSync = s.lastSync,
            refreshing = s.refreshing,
            onRefresh = vm::refreshNow,
            onAccounts = actions.onAccounts,
        )

        s.accountProblem?.let { problem ->
            Spacer(Modifier.height(14.dp))
            Banner(problem, AppIcons.Warning)
        }
        if (s.accountProblem == null) {
            s.refreshError?.let { problem ->
                Spacer(Modifier.height(14.dp))
                Banner("We couldn't update your channels just now. $problem", AppIcons.Wifi)
            }
        }

        Spacer(Modifier.height(22.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            BigTile("Live TV", "Channels and what's on now", AppIcons.LiveTv, Brand.LiveGradient, actions.onLive, Modifier.weight(1f).focusRequester(liveTile))
            BigTile("Movies", "Newest at the top", AppIcons.Movie, Brand.MoviesGradient, actions.onMovies, Modifier.weight(1f))
            BigTile("Series", "New episodes straight away", AppIcons.Series, Brand.SeriesGradient, actions.onSeries, Modifier.weight(1f))
        }

        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            SmallTile("TV Guide", AppIcons.Guide, actions.onGuide, Modifier.weight(1f))
            SmallTile("Catch Up", AppIcons.CatchUp, actions.onCatchUp, Modifier.weight(1f))
            SmallTile("Favourites", AppIcons.Heart, actions.onFavourites, Modifier.weight(1f))
            SmallTile("Search", AppIcons.Search, actions.onSearch, Modifier.weight(1f))
            SmallTile("Settings", AppIcons.Settings, actions.onSettings, Modifier.weight(1f))
        }

        Spacer(Modifier.height(30.dp))
        SectionTitle("Continue watching")
        Spacer(Modifier.height(12.dp))
        val watched = s.lastWatched
        if (watched == null && media.continueItems.isEmpty()) {
            EmptyRow(AppIcons.Play, "Nothing here yet. Channels, movies and episodes you watch will show up here.")
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                contentPadding = PaddingValues(vertical = 8.dp, horizontal = 4.dp),
            ) {
                if (watched != null) {
                    item(key = "live") {
                        ContinueChannelCard(
                            name = watched.channel.name,
                            logo = watched.channel.icon,
                            nowTitle = s.lastWatchedNow?.title,
                            progress = s.lastWatchedNow?.progress(rememberNow()),
                            onClick = { actions.onWatchChannel(watched.channel.streamId, watched.categoryId) },
                        )
                    }
                }
                items(media.continueItems, key = { "${it.kind}:${it.itemId}" }) { p ->
                    val show = p.seriesId
                    PosterCard(
                        title = p.title,
                        poster = p.poster,
                        progress = if (p.finished) null else p.fraction,
                        caption = when {
                            show == null -> "${formatPosition(p.durationMs - p.positionMs)} left"
                            p.finished -> "Next episode"
                            else -> "${formatPosition(p.durationMs - p.positionMs)} left"
                        },
                        onClick = {
                            when {
                                show == null -> actions.onResumeMovie(p.itemId)
                                p.finished -> actions.onOpenShow(show)
                                else -> actions.onResumeEpisode(show, p.itemId)
                            }
                        },
                        modifier = Modifier.width(112.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(30.dp))
        SectionTitle("New movies")
        Spacer(Modifier.height(12.dp))
        if (media.newMovies.isEmpty()) {
            EmptyRow(AppIcons.Movie, if (profile.isPlaylist) "Sign in with your provider to get movies." else "New movies from your provider will show up here, newest first.")
        } else {
            PosterRow(media.newMovies) { actions.onOpenMovie(it.itemId) }
        }

        Spacer(Modifier.height(30.dp))
        SectionTitle("Series with new episodes")
        Spacer(Modifier.height(12.dp))
        if (media.newSeries.isEmpty()) {
            EmptyRow(AppIcons.Series, if (profile.isPlaylist) "Sign in with your provider to get series." else "Shows that just got new episodes will show up here, newest first.")
        } else {
            PosterRow(media.newSeries) { actions.onOpenShow(it.itemId) }
        }
        Spacer(Modifier.height(20.dp))
    }

    LaunchedEffect(Unit) {
        delay(80)
        runCatching { liveTile.requestFocus() }
    }
}

@Composable
private fun TopBar(
    accountName: String,
    expiresAt: Long?,
    isFree: Boolean,
    lastSync: Long?,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onAccounts: () -> Unit,
) {
    val context = LocalContext.current
    val now = rememberNow(10_000)
    Row(Modifier.fillMaxWidth().height(60.dp), verticalAlignment = Alignment.CenterVertically) {
        Logo(markSize = 40.dp)
        Spacer(Modifier.weight(1f))

        UpdatedLabel(lastSync, refreshing)
        Spacer(Modifier.width(12.dp))
        FocusCard(
            onClick = onRefresh,
            shape = Brand.PillShape,
            containerColor = Brand.SurfaceHigh,
            focusedContainerColor = Brand.Accent,
            focusedContentColor = Brand.OnAccent,
            focusedScale = 1.1f,
        ) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                if (refreshing) {
                    Spinner(Modifier.size(20.dp), color = Brand.Text)
                } else {
                    Icon(AppIcons.Refresh, contentDescription = null, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text("Refresh", style = MaterialTheme.typography.labelMedium)
            }
        }

        Spacer(Modifier.width(28.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(formatClock(context, now), style = MaterialTheme.typography.headlineSmall)
            Text(
                SimpleDateFormat("EEEE d MMMM", Locale.getDefault()).format(Date(now)),
                style = MaterialTheme.typography.labelMedium,
                color = Brand.TextSecondary,
            )
        }

        Spacer(Modifier.width(24.dp))
        FocusCard(
            onClick = onAccounts,
            shape = Brand.PillShape,
            containerColor = Brand.Surface,
            focusedContainerColor = Brand.SurfaceHigh,
            focusedScale = 1.06f,
        ) {
            Row(Modifier.padding(start = 8.dp, end = 20.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(38.dp).background(Brand.LogoGradient, RoundedCornerShape(50)), contentAlignment = Alignment.Center) {
                    Icon(AppIcons.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(accountName, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(150.dp))
                    Text(
                        when {
                            isFree -> "No login needed"
                            expiresAt == null -> "No end date"
                            else -> "Expires on ${formatDate(expiresAt)}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (expiresAt != null && expiresAt - System.currentTimeMillis() < 7L * 86_400_000) Brand.Problem else Brand.TextSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun Banner(text: String, icon: ImageVector) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Brand.Problem.copy(alpha = 0.14f), Brand.CardShape)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = Brand.Problem, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(14.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = Brand.Text)
    }
}

@Composable
private fun BigTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    gradient: Brush,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FocusCard(
        onClick = onClick,
        shape = Brand.TileShape,
        containerColor = Color.Transparent,
        focusedScale = 1.06f,
        modifier = modifier.height(190.dp),
    ) {
        Box(Modifier.fillMaxSize().clip(Brand.TileShape).background(gradient)) {
            // Big faint icon in the corner for depth.
            Icon(
                icon,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.13f),
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 6.dp, bottom = 0.dp).size(150.dp),
            )
            Column(Modifier.fillMaxSize().padding(24.dp)) {
                Box(Modifier.size(58.dp).background(Color.White.copy(alpha = 0.2f), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(34.dp))
                }
                Spacer(Modifier.weight(1f))
                Text(title, style = MaterialTheme.typography.displaySmall, color = Color.White)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f), maxLines = 1)
            }
        }
    }
}

@Composable
private fun SmallTile(title: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FocusCard(
        onClick = onClick,
        shape = Brand.CardShape,
        containerColor = Brand.Surface,
        focusedContainerColor = Brand.Accent,
        focusedContentColor = Brand.OnAccent,
        focusedScale = 1.08f,
        modifier = modifier.height(66.dp),
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(12.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
        }
    }
}

@Composable
private fun ContinueChannelCard(name: String, logo: String?, nowTitle: String?, progress: Float?, onClick: () -> Unit) {
    FocusCard(onClick = onClick, shape = Brand.CardShape, containerColor = Brand.Surface, focusedContainerColor = Brand.SurfaceHigh, modifier = Modifier.width(400.dp).height(124.dp)) {
        Row(Modifier.fillMaxSize().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                ChannelLogo(logo, name, Modifier.size(width = 132.dp, height = 92.dp), RoundedCornerShape(12.dp))
                Box(
                    Modifier.align(Alignment.BottomEnd).padding(6.dp).size(32.dp).background(Color(0xB3000000), RoundedCornerShape(50)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(AppIcons.Play, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.background(Brand.Accent, RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 1.dp)) {
                        Text("LIVE", style = MaterialTheme.typography.labelSmall, color = Brand.OnAccent)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("Last channel", style = MaterialTheme.typography.labelMedium, color = Brand.TextSecondary)
                }
                Spacer(Modifier.height(6.dp))
                Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(nowTitle ?: "Press OK to watch", style = MaterialTheme.typography.bodySmall, color = Brand.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (progress != null) {
                    Spacer(Modifier.height(8.dp))
                    ProgressLine(progress, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun PosterRow(items: List<MediaItemEntity>, onClick: (MediaItemEntity) -> Unit) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        contentPadding = PaddingValues(vertical = 8.dp, horizontal = 4.dp),
    ) {
        items(items, key = { it.itemId }) { item ->
            PosterCard(
                title = item.name,
                poster = item.poster,
                caption = item.added?.let { "Added ${formatDate(it)}" },
                onClick = { onClick(item) },
                modifier = Modifier.width(112.dp),
            )
        }
    }
}

@Composable
private fun EmptyRow(icon: ImageVector, text: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(96.dp)
            .background(Brand.Surface.copy(alpha = 0.6f), Brand.CardShape)
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(52.dp).background(Brand.SurfaceHigh, RoundedCornerShape(50)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Brand.TextMuted, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.width(18.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = Brand.TextSecondary)
    }
}
