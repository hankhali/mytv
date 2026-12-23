package io.github.hankhali.mytv.ui.profiles

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.hankhali.mytv.ui.appViewModel
import io.github.hankhali.mytv.ui.components.AppButton
import io.github.hankhali.mytv.ui.components.ConfirmDialog
import io.github.hankhali.mytv.ui.components.FocusItem
import io.github.hankhali.mytv.ui.components.LoadingView
import kotlinx.coroutines.delay

@Composable
fun ProfilesScreen(
    onAdd: () -> Unit,
    onSignInAgain: (Long) -> Unit,
    onSwitched: () -> Unit,
    vm: ProfilesViewModel = appViewModel { c, _ -> ProfilesViewModel(c.profiles) },
) {
    val rows by vm.rows.collectAsStateWithLifecycle()
    var toDelete by remember { mutableStateOf<ProfileRow?>(null) }
    val firstFocus = remember { FocusRequester() }
    val addFocus = remember { FocusRequester() }

    Column(Modifier.fillMaxSize().padding(horizontal = 56.dp, vertical = 40.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Accounts", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            AppButton("Add account", onAdd, Modifier.focusRequester(addFocus))
        }
        Spacer(Modifier.height(24.dp))

        val list = rows
        when {
            list == null -> LoadingView("Loading accounts…")
            list.isEmpty() -> Text(
                "No accounts yet. Choose Add account to sign in.",
                style = MaterialTheme.typography.bodyLarge,
            )
            else -> LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(4.dp),
            ) {
                itemsIndexed(list, key = { _, row -> row.id }) { index, row ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FocusItem(
                            onClick = { if (row.readable) vm.select(row.id, onSwitched) else onSignInAgain(row.id) },
                            selected = row.active,
                            modifier = Modifier
                                .weight(1f)
                                .then(if (index == 0) Modifier.focusRequester(firstFocus) else Modifier),
                        ) {
                            Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                                Text(
                                    row.name + if (row.active) "   •  in use" else "",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(row.details, style = MaterialTheme.typography.bodyMedium)
                                if (!row.readable) {
                                    Text(
                                        "The saved login can't be read. Select to sign in again.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        FocusItem(onClick = { toDelete = row }) {
                            Text("Delete", modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp))
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(rows != null) {
        val list = rows ?: return@LaunchedEffect
        delay(60)
        runCatching { if (list.isEmpty()) addFocus.requestFocus() else firstFocus.requestFocus() }
    }

    toDelete?.let { row ->
        ConfirmDialog(
            title = "Delete ${row.name}?",
            message = "This removes the account and its saved lists from this box. You can add it again later.",
            confirmLabel = "Delete",
            onConfirm = {
                vm.delete(row.id)
                toDelete = null
            },
            onDismiss = { toDelete = null },
        )
    }
}
