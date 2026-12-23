package io.github.hankhali.mytv.ui.login

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.hankhali.mytv.data.api.AccountInfo
import io.github.hankhali.mytv.ui.appViewModel
import io.github.hankhali.mytv.ui.components.AppButton
import io.github.hankhali.mytv.ui.components.ErrorPanel
import io.github.hankhali.mytv.ui.components.InfoLine
import io.github.hankhali.mytv.ui.components.LoadingView
import io.github.hankhali.mytv.ui.components.TvTextField
import io.github.hankhali.mytv.util.formatDate
import kotlinx.coroutines.delay

@Composable
fun LoginScreen(
    canCancel: Boolean,
    onCancel: () -> Unit,
    onSignedIn: () -> Unit,
    vm: LoginViewModel = appViewModel { c, handle ->
        LoginViewModel(c.profiles, handle.get<Long>("profileId")?.takeIf { it > 0 })
    },
) {
    when (val state = vm.state) {
        is LoginState.Editing -> LoginForm(vm, state.problem, canCancel, onCancel)
        LoginState.Checking -> LoadingView("Checking your login…")
        is LoginState.Failed -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            ErrorPanel(
                message = state.message,
                onRetry = vm::submit,
                retryLabel = "Try again",
                secondaryLabel = "Edit details",
                onSecondary = vm::backToEditing,
            )
        }
        is LoginState.Success -> AccountSummary(state.account, onContinue = onSignedIn)
    }
}

@Composable
private fun LoginForm(vm: LoginViewModel, problem: String?, canCancel: Boolean, onCancel: () -> Unit) {
    val focusManager = LocalFocusManager.current
    val serverFocus = remember { FocusRequester() }
    var showPassword by remember { mutableStateOf(false) }
    val next: () -> Unit = { focusManager.moveFocus(FocusDirection.Down) }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(Modifier.width(640.dp).verticalScroll(rememberScrollState())) {
            Text(
                if (vm.isEditing) "Sign in again" else "Add an IPTV account",
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                "Enter the Xtream Codes details from your provider. Press OK on a field to type.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))

            TvTextField(
                value = vm.server,
                onValueChange = { vm.server = it },
                label = "Server address",
                placeholder = "http://example.com:8080",
                keyboardType = KeyboardType.Uri,
                focusRequester = serverFocus,
                onImeAction = next,
            )
            Spacer(Modifier.height(16.dp))
            TvTextField(
                value = vm.username,
                onValueChange = { vm.username = it },
                label = "Username",
                onImeAction = next,
            )
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                TvTextField(
                    value = vm.password,
                    onValueChange = { vm.password = it },
                    label = "Password",
                    hideText = !showPassword,
                    onImeAction = next,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                AppButton(if (showPassword) "Hide" else "Show", { showPassword = !showPassword })
            }
            Spacer(Modifier.height(16.dp))
            TvTextField(
                value = vm.name,
                onValueChange = { vm.name = it },
                label = "Account name (optional)",
                placeholder = "e.g. Living room",
                imeAction = ImeAction.Done,
                onImeAction = vm::submit,
            )
            if (problem != null) {
                Spacer(Modifier.height(12.dp))
                Text(problem, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge)
            }
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                AppButton("Sign in", vm::submit)
                if (canCancel) AppButton("Cancel", onCancel)
            }
        }
    }

    LaunchedEffect(Unit) {
        delay(60)
        runCatching { serverFocus.requestFocus() }
    }
}

@Composable
private fun AccountSummary(account: AccountInfo, onContinue: () -> Unit) {
    val continueFocus = remember { FocusRequester() }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(Modifier.width(560.dp)) {
            Text("Signed in", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(16.dp))
            InfoLine("Status", account.status)
            InfoLine("Expires", account.expiresAt?.let { formatDate(it) } ?: "Never")
            InfoLine("Max connections", account.maxConnections?.toString() ?: "Not stated")
            account.activeConnections?.let { InfoLine("In use right now", it.toString()) }
            if (account.isTrial) InfoLine("Type", "Trial")
            Spacer(Modifier.height(24.dp))
            AppButton("Continue", onContinue, Modifier.fillMaxWidth().focusRequester(continueFocus))
        }
    }
    LaunchedEffect(Unit) {
        delay(60)
        runCatching { continueFocus.requestFocus() }
    }
}
