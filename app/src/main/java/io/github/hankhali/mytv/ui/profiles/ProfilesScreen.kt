package io.github.hankhali.mytv.ui.profiles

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.hankhali.mytv.ui.appViewModel
import io.github.hankhali.mytv.ui.components.AppButton
import io.github.hankhali.mytv.ui.components.ConfirmDialog
import io.github.hankhali.mytv.ui.components.EmptyState
import io.github.hankhali.mytv.ui.components.FocusCard
import io.github.hankhali.mytv.ui.components.LoadingView
import io.github.hankhali.mytv.ui.theme.AppIcons
import io.github.hankhali.mytv.ui.theme.Brand
import kotlinx.coroutines.delay

/** The provider logins saved on this box. */
@Composable
fun ProfilesScreen(
    onAdd: () -> Unit,
    onAddFree: () -> Unit,
    onSignInAgain: (Long) -> Unit,
    onSwitched: () -> Unit,
    vm: ProfilesViewModel = appViewModel { c, _ -> ProfilesViewModel(c.profiles) },
) {
    val rows by vm.rows.collectAsStateWithLifecycle()
    var toDelete by remember { mutableStateOf<ProfileRow?>(null) }
    val firstFocus = remember { FocusRequester() }
    val addFocus = remember { FocusRequester() }

    Column(Modifier.fillMaxSize().padding(horizontal = 96.dp, vertical = 40.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Your logins", style = MaterialTheme.typography.displaySmall)
                Text(
                    "Pick the one to watch with. You can keep logins from more than one provider.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Brand.TextSecondary,
                )
            }
            Spacer(Modifier.width(40.dp)) // room for the button to grow when focused
            AppButton("Add a login", onAdd, Modifier.focusRequester(addFocus), icon = AppIcons.Plus, primary = true, big = true)
            Spacer(Modifier.width(18.dp))
            AppButton("Free TV channels", onAddFree, icon = AppIcons.LiveTv, big = true)
        }
        Spacer(Modifier.height(28.dp))

        val list = rows
        when {
            list == null -> LoadingView("Loading…")
            list.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(AppIcons.Person, "No logins yet", "Choose Add a login and type the details from your provider.")
            }
            else -> LazyColumn(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(6.dp),
            ) {
                itemsIndexed(list, key = { _, row -> row.id }) { index, row ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FocusCard(
                            onClick = { if (row.readable) vm.select(row.id, onSwitched) else onSignInAgain(row.id) },
                            containerColor = if (row.active) Brand.SurfaceHigh else Brand.Surface,
                            focusedContainerColor = Brand.SurfaceHigh,
                            focusedScale = 1.03f,
                            modifier = Modifier
                                .weight(1f)
                                .then(if (index == 0) Modifier.focusRequester(firstFocus) else Modifier),
                        ) {
                            Row(Modifier.padding(horizontal = 22.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier.size(52.dp).background(Brand.LogoGradient, RoundedCornerShape(50)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(row.name.take(1).uppercase(), style = MaterialTheme.typography.headlineSmall, color = Color.White)
                                }
                                Spacer(Modifier.width(18.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(row.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(row.details, style = MaterialTheme.typography.bodyMedium, color = Brand.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (!row.readable) {
                                        Text(
                                            "Press OK to type the password again",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Brand.Problem,
                                        )
                                    }
                                }
                                if (row.active) {
                                    Row(
                                        Modifier.background(Brand.Good.copy(alpha = 0.16f), RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(AppIcons.Check, contentDescription = null, tint = Brand.Good, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Watching with this", style = MaterialTheme.typography.labelMedium, color = Brand.Good)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        AppButton("Remove", { toDelete = row }, icon = AppIcons.Trash)
                    }
                }
            }
        }
    }

    LaunchedEffect(rows != null) {
        val list = rows ?: return@LaunchedEffect
        delay(80)
        runCatching { if (list.isEmpty()) addFocus.requestFocus() else firstFocus.requestFocus() }
    }

    toDelete?.let { row ->
        ConfirmDialog(
            title = "Remove ${row.name}?",
            message = "This removes the login and its saved channel lists from this box. You can add it again later.",
            confirmLabel = "Remove",
            dismissLabel = "Keep it",
            onConfirm = {
                vm.delete(row.id)
                toDelete = null
            },
            onDismiss = { toDelete = null },
        )
    }
}
