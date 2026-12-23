package io.github.hankhali.mytv.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import io.github.hankhali.mytv.data.api.EpgEntry
import io.github.hankhali.mytv.ui.theme.AppIcons
import io.github.hankhali.mytv.ui.theme.Brand
import io.github.hankhali.mytv.util.formatUpdated
import kotlinx.coroutines.delay

/**
 * Everything you can move to with the remote is built on this. When focused it grows a little,
 * gets a white outline and a warm glow, so it is always obvious where you are.
 */
@Composable
fun FocusCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    shape: Shape = Brand.CardShape,
    containerColor: Color = Brand.Surface,
    focusedContainerColor: Color = containerColor,
    contentColor: Color = Brand.Text,
    focusedContentColor: Color = contentColor,
    focusedScale: Float = 1.05f,
    borderWidth: Dp = 3.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = containerColor,
            contentColor = contentColor,
            focusedContainerColor = focusedContainerColor,
            focusedContentColor = focusedContentColor,
            pressedContainerColor = focusedContainerColor,
            pressedContentColor = focusedContentColor,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = focusedScale, pressedScale = focusedScale * 0.98f),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(border = BorderStroke(borderWidth, Color.White), shape = shape),
            pressedBorder = Border(border = BorderStroke(borderWidth, Color.White), shape = shape),
        ),
        glow = ClickableSurfaceDefaults.glow(
            focusedGlow = Glow(elevationColor = Brand.Accent.copy(alpha = 0.55f), elevation = 18.dp),
            pressedGlow = Glow(elevationColor = Brand.Accent.copy(alpha = 0.4f), elevation = 10.dp),
        ),
        content = content,
    )
}

/**
 * A list row (category, channel, setting). Unfocused it is flat; focused it fills with the accent
 * colour so the cursor stands out even in long lists.
 */
@Composable
fun ListItemCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    FocusCard(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        containerColor = if (selected) Brand.SurfaceHigh else Color.Transparent,
        focusedContainerColor = Brand.Accent,
        contentColor = if (selected) Brand.Text else Brand.TextSecondary,
        focusedContentColor = Brand.OnAccent,
        focusedScale = 1.03f,
        borderWidth = 2.dp,
        content = content,
    )
}

/** Big rounded button. [primary] is the main action of the screen (filled with the accent colour). */
@Composable
fun AppButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    primary: Boolean = false,
    big: Boolean = false,
) {
    FocusCard(
        onClick = onClick,
        modifier = modifier,
        shape = Brand.PillShape,
        containerColor = if (primary) Brand.Accent else Brand.SurfaceHigh,
        focusedContainerColor = if (primary) Brand.AccentBright else Brand.Accent,
        contentColor = if (primary) Brand.OnAccent else Brand.Text,
        focusedContentColor = Brand.OnAccent,
        focusedScale = 1.08f,
    ) {
        Row(
            Modifier.padding(horizontal = if (big) 34.dp else 24.dp, vertical = if (big) 15.dp else 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(if (big) 26.dp else 22.dp))
                Spacer(Modifier.width(10.dp))
            }
            Text(
                text,
                style = if (big) MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelLarge,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/** Spinning ring. */
@Composable
fun Spinner(modifier: Modifier = Modifier.size(52.dp), color: Color = Brand.Accent) {
    val transition = rememberInfiniteTransition(label = "spinner")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 900, easing = LinearEasing)),
        label = "angle",
    )
    Canvas(modifier) {
        drawArc(color = color.copy(alpha = 0.18f), startAngle = 0f, sweepAngle = 360f, useCenter = false, style = Stroke(5.dp.toPx()))
        drawArc(
            color = color,
            startAngle = angle,
            sweepAngle = 100f,
            useCenter = false,
            style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

@Composable
fun LoadingView(message: String, modifier: Modifier = Modifier.fillMaxSize()) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Spinner()
            Spacer(Modifier.height(20.dp))
            Text(message, style = MaterialTheme.typography.titleMedium, color = Brand.TextSecondary)
        }
    }
}

/** Grey placeholder with a soft moving shine, shown where content is still loading. */
fun Modifier.shimmer(shape: Shape = RoundedCornerShape(12.dp)): Modifier = composed {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val x by transition.animateFloat(
        initialValue = -1f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 1300, easing = LinearEasing)),
        label = "x",
    )
    clip(shape).background(Brand.Surface).drawWithContent {
        drawContent()
        val width = size.width
        drawRect(
            Brush.linearGradient(
                colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.07f), Color.Transparent),
                start = Offset(width * x - width * 0.5f, 0f),
                end = Offset(width * x, size.height),
            ),
        )
    }
}

/** A friendly message in the middle of an empty screen or row. */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Column(modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(84.dp).background(Brand.SurfaceHigh, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Brand.Accent, modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            message,
            style = MaterialTheme.typography.bodyLarge,
            color = Brand.TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 560.dp),
        )
        if (action != null) {
            Spacer(Modifier.height(26.dp))
            action()
        }
    }
}

/**
 * Something went wrong: the problem in plain words and one clear button that gets focus
 * straight away. An optional second, quieter button can sit next to it.
 */
@Composable
fun ErrorState(
    message: String,
    buttonLabel: String,
    onButton: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = "Something's not right",
    icon: ImageVector = AppIcons.Warning,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
    focusRequester: FocusRequester = remember { FocusRequester() },
    autoFocus: Boolean = true,
) {
    EmptyState(icon = icon, title = title, message = message, modifier = modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            AppButton(buttonLabel, onButton, Modifier.focusRequester(focusRequester), primary = true, big = true)
            if (secondaryLabel != null && onSecondary != null) AppButton(secondaryLabel, onSecondary, big = true)
        }
    }
    if (autoFocus) {
        LaunchedEffect(message) {
            delay(80)
            runCatching { focusRequester.requestFocus() }
        }
    }
}

/** "Updated 14:05" so you can see how fresh the lists are. */
@Composable
fun UpdatedLabel(lastSync: Long?, refreshing: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (refreshing) {
            Spinner(Modifier.size(14.dp), color = Brand.TextSecondary)
            Spacer(Modifier.width(8.dp))
        }
        val text = when {
            refreshing -> "Updating…"
            lastSync == null -> "Not updated yet"
            else -> "Updated ${formatUpdated(context, lastSync)}"
        }
        Text(text, style = MaterialTheme.typography.labelMedium, color = Brand.TextSecondary)
    }
}

/** A small "[OK] Watch" style hint. */
@Composable
fun KeyHint(key: String, text: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .background(Brand.SurfaceHigh, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 2.dp),
        ) {
            Text(key, style = MaterialTheme.typography.labelSmall, color = Brand.Text, fontWeight = FontWeight.Bold, softWrap = false)
        }
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = Brand.TextSecondary, maxLines = 1)
    }
}

/** How far into a programme we are. */
@Composable
fun ProgressLine(fraction: Float, modifier: Modifier = Modifier, color: Color = Brand.Accent) {
    Box(modifier.height(5.dp).background(Color.White.copy(alpha = 0.16f), RoundedCornerShape(3.dp))) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .background(color, RoundedCornerShape(3.dp)),
        )
    }
}

fun EpgEntry.progress(now: Long = System.currentTimeMillis()): Float =
    ((now - start).toFloat() / (end - start).coerceAtLeast(1)).coerceIn(0f, 1f)

/** The current time, updated every [periodMs]. */
@Composable
fun rememberNow(periodMs: Long = 15_000): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(periodMs) {
        while (true) {
            delay(periodMs - System.currentTimeMillis() % periodMs)
            now = System.currentTimeMillis()
        }
    }
    return now
}

/**
 * A channel's logo, or its initials on a coloured square when the provider has no logo (or it
 * doesn't load), so the list never has holes in it.
 */
@Composable
fun ChannelLogo(url: String?, name: String, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(10.dp)) {
    var loaded by remember(url) { mutableStateOf(false) }
    Box(modifier.clip(shape).background(Brand.SurfaceHigh), contentAlignment = Alignment.Center) {
        if (!loaded) {
            Box(Modifier.fillMaxSize().background(placeholderColor(name)), contentAlignment = Alignment.Center) {
                Text(initials(name), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1)
            }
        }
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                onState = { loaded = it is AsyncImagePainter.State.Success },
                modifier = Modifier.fillMaxSize().padding(4.dp),
            )
        }
    }
}

private fun initials(name: String): String {
    val words = name.replace(Regex("[^\\p{L}\\p{N} ]"), " ").split(' ').filter { it.isNotBlank() }
    return when {
        words.isEmpty() -> "TV"
        words.size == 1 -> words[0].take(2).uppercase()
        else -> (words[0].take(1) + words[1].take(1)).uppercase()
    }
}

private val placeholderColors = listOf(
    Color(0xFF7C3AED), Color(0xFF2563EB), Color(0xFF0D9488), Color(0xFFDB2777),
    Color(0xFFEA580C), Color(0xFF4F46E5), Color(0xFF059669), Color(0xFFB45309),
)

private fun placeholderColor(name: String): Color = placeholderColors[(name.hashCode() and 0x7fffffff) % placeholderColors.size]

/** A yes/no question. The safe choice has focus first, so pressing OK by accident does no harm. */
@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissLabel: String = "Cancel",
) {
    Dialog(onDismissRequest = onDismiss) {
        val safeFocus = remember { FocusRequester() }
        Surface(
            shape = RoundedCornerShape(24.dp),
            colors = SurfaceDefaults.colors(containerColor = Brand.Surface),
        ) {
            Column(Modifier.width(520.dp).padding(36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                if (message.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(message, style = MaterialTheme.typography.bodyLarge, color = Brand.TextSecondary, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(30.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    AppButton(dismissLabel, onDismiss, Modifier.focusRequester(safeFocus), primary = true, big = true)
                    AppButton(confirmLabel, onConfirm, big = true)
                }
            }
        }
        LaunchedEffect(Unit) {
            delay(80)
            runCatching { safeFocus.requestFocus() }
        }
    }
}

/** Section heading used above rows and lists. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

/** Shared padding for full screens. */
val ScreenPadding = PaddingValues(horizontal = 48.dp, vertical = 32.dp)

/** One line of "label: value" in summaries. */
@Composable
fun InfoLine(label: String, value: String) {
    Row(Modifier.padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = Brand.TextSecondary, modifier = Modifier.width(200.dp))
        Text(value, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
