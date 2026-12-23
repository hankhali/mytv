package io.github.hankhali.mytv.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.hankhali.mytv.ui.theme.Brand
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter

/**
 * Remembers whether a [TvTextField] is being typed in. Another field (or a button) can start
 * typing in this one with [startEditing], e.g. the keyboard's Next key.
 */
@Stable
class TvFieldState {
    internal val box = FocusRequester()
    internal val input = FocusRequester()
    var editing by mutableStateOf(false)
        internal set
    internal var startRequested by mutableStateOf(false)

    fun startEditing() {
        startRequested = true
    }

    fun focus() {
        runCatching { box.requestFocus() }
    }
}

@Composable
fun rememberTvFieldState(): TvFieldState = remember { TvFieldState() }

/**
 * A text box that works with a remote:
 *  - moving onto it only highlights it; the keyboard opens when you press OK
 *  - while typing, the screen scrolls so the box stays visible above the keyboard
 *  - closing the keyboard (Back) puts the cursor back on the box, ready to move on
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun TvTextField(
    state: TvFieldState,
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    example: String? = null,
    placeholder: String = "",
    icon: ImageVector? = null,
    hideText: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: () -> Unit = {},
    trailing: (@Composable () -> Unit)? = null,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val bringIntoView = remember { BringIntoViewRequester() }
    var boxFocused by remember { mutableStateOf(false) }
    var inputFocused by remember { mutableStateOf(false) }
    val active = boxFocused || inputFocused

    // OK on the box (or Next from the field above): move into the text and open the keyboard.
    // (Collected, not keyed on the flag: resetting a LaunchedEffect key would cancel this work.)
    LaunchedEffect(state) {
        snapshotFlow { state.startRequested }.filter { it }.collect {
            state.startRequested = false
            state.editing = true
            withFrameNanos { } // let the text become focusable first
            runCatching { state.input.requestFocus() }
            keyboard?.show()
        }
    }

    // The keyboard was closed with Back: stop typing and leave the cursor on this box.
    val imeVisible = WindowInsets.isImeVisible
    var keyboardSeen by remember { mutableStateOf(false) }
    // The keyboard blinks off for a moment while typing moves from one box to the next, so only
    // treat it as closed when it stays hidden for a little while.
    LaunchedEffect(imeVisible, state.editing, inputFocused) {
        if (!state.editing) {
            keyboardSeen = false
        } else if (imeVisible) {
            if (inputFocused) keyboardSeen = true
        } else if (keyboardSeen) {
            delay(400)
            keyboardSeen = false
            state.editing = false
            runCatching { state.box.requestFocus() }
        }
    }

    // Keep the box in view, also after the keyboard has slid up and made the screen smaller.
    val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)
    LaunchedEffect(active, imeBottom) {
        if (active) {
            delay(40)
            bringIntoView.bringIntoView()
        }
    }

    val borderColor by animateColorAsState(
        when {
            state.editing -> Brand.Accent
            active -> Color.White
            else -> Brand.Outline
        },
        label = "border",
    )
    val scale by animateFloatAsState(if (active && !state.editing) 1.02f else 1f, label = "scale")
    val textStyle = MaterialTheme.typography.titleLarge.copy(color = Brand.Text)

    Column(modifier.bringIntoViewRequester(bringIntoView)) {
        Text(
            label,
            style = MaterialTheme.typography.titleMedium,
            color = if (active) Brand.Text else Brand.TextSecondary,
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .weight(1f)
                    .scale(scale)
                    .focusRequester(state.box)
                    .onFocusChanged { boxFocused = it.isFocused }
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        state.startEditing()
                    }
                    .border(if (active) 3.dp else 1.5.dp, borderColor, Brand.FieldShape)
                    .background(if (active) Brand.SurfaceHigh else Brand.Surface, Brand.FieldShape)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (icon != null) {
                        Icon(
                            icon,
                            contentDescription = null,
                            tint = if (active) Brand.Accent else Brand.TextMuted,
                            modifier = Modifier.size(24.dp),
                        )
                        Spacer(Modifier.width(14.dp))
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        singleLine = true,
                        textStyle = textStyle,
                        cursorBrush = SolidColor(Brand.Accent),
                        visualTransformation = if (hideText) PasswordVisualTransformation() else VisualTransformation.None,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = if (hideText) KeyboardType.Password else keyboardType,
                            imeAction = imeAction,
                            autoCorrectEnabled = false,
                        ),
                        keyboardActions = KeyboardActions(onAny = {
                            // With Next the following box takes the focus (and so ends typing here);
                            // clearing it first would close the keyboard in between.
                            if (imeAction != ImeAction.Next) state.editing = false
                            onImeAction()
                        }),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(state.input)
                            .focusProperties { canFocus = state.editing }
                            .onFocusChanged { focus ->
                                inputFocused = focus.isFocused
                                if (!focus.isFocused && state.editing) state.editing = false
                            }
                            .onPreviewKeyEvent { event ->
                                // Back with the keyboard already closed: leave the text, stay on the box.
                                if (event.key == Key.Back && state.editing) {
                                    if (event.type == KeyEventType.KeyUp) {
                                        state.editing = false
                                        runCatching { state.box.requestFocus() }
                                    }
                                    true
                                } else {
                                    false
                                }
                            },
                        decorationBox = { inner ->
                            Box {
                                if (value.isEmpty()) {
                                    Text(
                                        if (active && !state.editing) "Press OK to type" else placeholder,
                                        style = textStyle,
                                        color = Brand.TextMuted,
                                        maxLines = 1,
                                    )
                                }
                                inner()
                            }
                        },
                    )
                }
            }
            if (trailing != null) {
                Spacer(Modifier.width(14.dp))
                trailing()
            }
        }
        if (example != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                example,
                style = MaterialTheme.typography.bodyMedium,
                color = Brand.TextMuted,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
}
