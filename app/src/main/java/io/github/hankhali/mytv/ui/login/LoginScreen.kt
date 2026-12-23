package io.github.hankhali.mytv.ui.login

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.hankhali.mytv.ui.appViewModel
import io.github.hankhali.mytv.ui.components.AppButton
import io.github.hankhali.mytv.ui.components.ErrorState
import io.github.hankhali.mytv.ui.components.KeyHint
import io.github.hankhali.mytv.ui.components.LoadingView
import io.github.hankhali.mytv.ui.components.Logo
import io.github.hankhali.mytv.ui.components.TvFieldState
import io.github.hankhali.mytv.ui.components.TvTextField
import io.github.hankhali.mytv.ui.components.rememberTvFieldState
import io.github.hankhali.mytv.ui.theme.AppIcons
import io.github.hankhali.mytv.ui.theme.Brand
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
        is LoginState.Editing -> LoginForm(vm, state, canCancel, onCancel)
        LoginState.Checking -> LoadingView("Checking your login with your provider…")
        is LoginState.Failed -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (state.detailsWrong) {
                ErrorState(
                    title = state.title,
                    message = state.message,
                    buttonLabel = "Change details",
                    onButton = { vm.backToEditing(state.focus) },
                    secondaryLabel = "Try again",
                    onSecondary = vm::submit,
                )
            } else {
                ErrorState(
                    title = state.title,
                    message = state.message,
                    icon = AppIcons.Wifi,
                    buttonLabel = "Try again",
                    onButton = vm::submit,
                    secondaryLabel = "Change details",
                    onSecondary = { vm.backToEditing(state.focus) },
                )
            }
        }
        LoginState.Success -> LaunchedEffect(Unit) { onSignedIn() }
    }
}

@Composable
private fun LoginForm(
    vm: LoginViewModel,
    state: LoginState.Editing,
    canCancel: Boolean,
    onCancel: () -> Unit,
) {
    val serverField = rememberTvFieldState()
    val userField = rememberTvFieldState()
    val passField = rememberTvFieldState()
    val nameField = rememberTvFieldState()
    val signInFocus = remember { FocusRequester() }
    var showPassword by remember { mutableStateOf(false) }

    Row(Modifier.fillMaxSize()) {
        // Left: what this is, in plain words.
        Column(
            Modifier
                .width(400.dp)
                .fillMaxHeight()
                .background(Brush.verticalGradient(listOf(Brand.Surface, Brand.Background)))
                .padding(horizontal = 40.dp, vertical = 44.dp),
        ) {
            val phoneAddress = vm.phoneAddress
            Logo(markSize = 44.dp)
            Spacer(Modifier.height(if (phoneAddress != null) 24.dp else 36.dp))
            Text(
                if (vm.isEditing) "Sign in again" else "Sign in with your provider login",
                style = if (phoneAddress != null) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineLarge,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                if (phoneAddress != null) {
                    "Use the details your TV provider sent you. You only need to do this once."
                } else {
                    "Use the details your TV provider sent you, usually by email or WhatsApp. You only need to do this once."
                },
                style = MaterialTheme.typography.bodyLarge,
                color = Brand.TextSecondary,
            )
            Spacer(Modifier.weight(1f))
            if (phoneAddress != null) {
                // Typing with the remote is slow: offer the phone.
                Column(
                    Modifier
                        .background(Brand.SurfaceHigh, RoundedCornerShape(16.dp))
                        .padding(18.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.Wifi, contentDescription = null, tint = Brand.AccentBright, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Easier: use your phone", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "On a phone on the same Wi-Fi, open the internet browser and type:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Brand.TextSecondary,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(phoneAddress, style = MaterialTheme.typography.titleMedium, color = Brand.AccentBright, maxLines = 1, softWrap = false)
                }
            } else {
                KeyHint("OK", "Start typing in a box")
                Spacer(Modifier.height(10.dp))
                KeyHint("▲ ▼", "Move between boxes")
                Spacer(Modifier.height(10.dp))
                KeyHint("BACK", "Close the keyboard")
            }
        }

        // Right: the form. It scrolls, and shrinks above the keyboard so the box being typed in stays visible.
        Column(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 48.dp, vertical = 40.dp),
        ) {
            TvTextField(
                state = serverField,
                value = vm.server,
                onValueChange = vm::onServerChange,
                label = "Server address",
                example = "Example: tv.myprovider.com:8080",
                icon = AppIcons.Wifi,
                keyboardType = KeyboardType.Uri,
                onImeAction = { userField.startEditing() },
            )
            vm.fixedServer?.let { fixed ->
                Row(Modifier.padding(start = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Check, contentDescription = null, tint = Brand.Good, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("We'll use $fixed", style = MaterialTheme.typography.bodyMedium, color = Brand.Good)
                }
            }
            Spacer(Modifier.height(26.dp))
            TvTextField(
                state = userField,
                value = vm.username,
                onValueChange = { vm.username = it },
                label = "Username",
                example = "Example: john123",
                icon = AppIcons.Person,
                onImeAction = { passField.startEditing() },
            )
            Spacer(Modifier.height(26.dp))
            TvTextField(
                state = passField,
                value = vm.password,
                onValueChange = { vm.password = it },
                label = "Password",
                example = "Capital and small letters must match exactly",
                icon = AppIcons.Key,
                hideText = !showPassword,
                onImeAction = { nameField.startEditing() },
                trailing = {
                    AppButton(if (showPassword) "Hide" else "Show", { showPassword = !showPassword })
                },
            )
            Spacer(Modifier.height(26.dp))
            TvTextField(
                state = nameField,
                value = vm.name,
                onValueChange = { vm.name = it },
                label = "Name for this login (you can skip this)",
                example = "Example: Living room. Handy if you have more than one provider.",
                icon = AppIcons.LiveTv,
                imeAction = ImeAction.Done,
                onImeAction = { runCatching { signInFocus.requestFocus() } },
            )

            state.problem?.let {
                Spacer(Modifier.height(20.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Warning, contentDescription = null, tint = Brand.Problem, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(it, style = MaterialTheme.typography.bodyLarge, color = Brand.Problem)
                }
            }
            Spacer(Modifier.height(30.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                AppButton("Sign in", vm::submit, Modifier.focusRequester(signInFocus), primary = true, big = true)
                if (canCancel) AppButton("Cancel", onCancel, big = true)
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    // Put the cursor on the first box (without opening the keyboard), or on the box with a problem.
    LaunchedEffect(state) {
        delay(80)
        fieldFor(state.focus, serverField, userField, passField).focus()
    }
}

private fun fieldFor(field: LoginField?, server: TvFieldState, user: TvFieldState, pass: TvFieldState): TvFieldState =
    when (field) {
        LoginField.USERNAME -> user
        LoginField.PASSWORD -> pass
        else -> server
    }

