package io.github.hankhali.mytv.ui.profiles

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.hankhali.mytv.data.api.ServerUrl
import io.github.hankhali.mytv.data.repo.ProfileRepository
import io.github.hankhali.mytv.util.formatExpiry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ProfileRow(
    val id: Long,
    val name: String,
    val details: String,
    val active: Boolean,
    /** False when the saved login can't be decrypted any more; the user must sign in again. */
    val readable: Boolean,
)

class ProfilesViewModel(private val repo: ProfileRepository) : ViewModel() {

    val rows: StateFlow<List<ProfileRow>?> = combine(repo.profiles, repo.activeId) { list, activeId ->
        list.map { p ->
            val status = p.status?.takeIf { !it.equals("Active", ignoreCase = true) }
            ProfileRow(
                id = p.id,
                name = p.name,
                details = if (p.isPlaylist) {
                    "Free channels  ·  no login needed"
                } else {
                    listOfNotNull(
                        ServerUrl.displayHost(p.server),
                        status,
                        formatExpiry(p.expiresAt),
                    ).joinToString("  ·  ")
                },
                active = p.id == activeId,
                readable = repo.credentialsOf(p) != null,
            )
        }
    }.flowOn(Dispatchers.Default)
        .stateIn<List<ProfileRow>?>(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun select(id: Long, onDone: () -> Unit) {
        viewModelScope.launch {
            repo.switchTo(id)
            onDone()
        }
    }

    fun delete(id: Long) {
        viewModelScope.launch { repo.delete(id) }
    }
}
