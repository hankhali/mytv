package io.github.hankhali.mytv.ui.free

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.hankhali.mytv.data.appCatching
import io.github.hankhali.mytv.data.playlist.FreePack
import io.github.hankhali.mytv.data.repo.ProfileRepository
import io.github.hankhali.mytv.ui.appViewModel
import io.github.hankhali.mytv.ui.components.ErrorState
import io.github.hankhali.mytv.ui.components.FocusCard
import io.github.hankhali.mytv.ui.components.KeyHint
import io.github.hankhali.mytv.ui.components.LoadingView
import io.github.hankhali.mytv.ui.theme.AppIcons
import io.github.hankhali.mytv.ui.theme.Brand
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface FreeState {
    data object Choosing : FreeState
    data class Loading(val pack: FreePack) : FreeState
    data class Failed(val pack: FreePack, val title: String, val message: String) : FreeState
    data object Done : FreeState
}

class FreeChannelsViewModel(private val profiles: ProfileRepository) : ViewModel() {
    var state by mutableStateOf<FreeState>(FreeState.Choosing)
        private set

    /** Packs already added on this box. */
    val added: StateFlow<Set<FreePack>> = profiles.profiles
        .map { list -> list.filter { it.isPlaylist }.mapNotNull { FreePack.forUrl(it.server) }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun add(pack: FreePack) {
        state = FreeState.Loading(pack)
        viewModelScope.launch {
            appCatching { profiles.addFreePack(pack) }
                .onSuccess { state = FreeState.Done }
                .onFailure { e ->
                    val error = e as? io.github.hankhali.mytv.data.AppError
                    state = FreeState.Failed(pack, error?.title ?: "Something's not right", e.message ?: "Try again.")
                }
        }
    }

    fun back() {
        state = FreeState.Choosing
    }
}

/** Ready-made free channel lists: pick one with OK, nothing to type. */
@Composable
fun FreeChannelsScreen(
    onDone: () -> Unit,
    vm: FreeChannelsViewModel = appViewModel { c, _ -> FreeChannelsViewModel(c.profiles) },
) {
    when (val state = vm.state) {
        FreeState.Choosing -> PackList(vm)
        is FreeState.Loading -> LoadingView("Getting ${state.pack.title}… this can take up to a minute.")
        is FreeState.Failed -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            ErrorState(
                title = state.title,
                message = state.message,
                icon = AppIcons.Wifi,
                buttonLabel = "Try again",
                onButton = { vm.add(state.pack) },
                secondaryLabel = "Back",
                onSecondary = vm::back,
            )
        }
        FreeState.Done -> LaunchedEffect(Unit) { onDone() }
    }
}

@Composable
private fun PackList(vm: FreeChannelsViewModel) {
    val added by vm.added.collectAsStateWithLifecycle()
    val firstFocus = remember { FocusRequester() }

    Column(Modifier.fillMaxSize().padding(horizontal = 96.dp, vertical = 40.dp)) {
        Text("Free TV channels", style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(6.dp))
        Text(
            "Pick a channel pack and press OK. There's nothing to type: mytv loads the channels for you.",
            style = MaterialTheme.typography.bodyLarge,
            color = Brand.TextSecondary,
        )
        Spacer(Modifier.height(20.dp))
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(6.dp),
            modifier = Modifier.weight(1f),
        ) {
            itemsIndexed(FreePack.entries) { index, pack ->
                FocusCard(
                    onClick = { vm.add(pack) },
                    focusedContainerColor = Brand.SurfaceHigh,
                    focusedScale = 1.03f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (index == 0) Modifier.focusRequester(firstFocus) else Modifier),
                ) {
                    Row(Modifier.padding(horizontal = 24.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(52.dp).background(Brand.LogoGradient, RoundedCornerShape(16.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(AppIcons.LiveTv, contentDescription = null, tint = Brand.Text, modifier = Modifier.size(28.dp))
                        }
                        Spacer(Modifier.width(20.dp))
                        Column(Modifier.weight(1f)) {
                            Text(pack.title, style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                pack.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Brand.TextSecondary,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                        }
                        if (pack in added) {
                            Spacer(Modifier.width(16.dp))
                            Row(
                                Modifier.background(Brand.Good.copy(alpha = 0.16f), RoundedCornerShape(50))
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(AppIcons.Check, contentDescription = null, tint = Brand.Good, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Added", style = MaterialTheme.typography.labelLarge, color = Brand.Good)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "These lists come from free public projects. Channels that won't play are hidden for you.",
            style = MaterialTheme.typography.bodyMedium,
            color = Brand.TextSecondary,
        )
        Spacer(Modifier.height(12.dp))
        KeyHint("BACK", "Go back")
    }

    LaunchedEffect(Unit) {
        delay(80)
        runCatching { firstFocus.requestFocus() }
    }
}
