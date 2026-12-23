package io.github.hankhali.mytv.ui.theme

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme

/**
 * mytv's own look: a near-black blue background, one warm coral accent for everything that is
 * focused or important, and a coloured gradient per section so the big Home tiles are easy to
 * tell apart from the sofa.
 */
object Brand {
    val Accent = Color(0xFFFF6B4A)
    val AccentBright = Color(0xFFFF8A6B)
    val OnAccent = Color(0xFF1A0A05)

    val Background = Color(0xFF0B0E14)
    val Surface = Color(0xFF151A23)
    val SurfaceHigh = Color(0xFF1F2632)
    val Outline = Color(0xFF2E3644)

    val Text = Color(0xFFF4F6FA)
    val TextSecondary = Color(0xFFA9B1BF)
    val TextMuted = Color(0xFF717B8C)

    val Good = Color(0xFF3DD68C)
    val Problem = Color(0xFFFF8F8F)

    val LiveGradient = Brush.linearGradient(listOf(Color(0xFFFF7A50), Color(0xFFE0336F)))
    val MoviesGradient = Brush.linearGradient(listOf(Color(0xFF8B5CF6), Color(0xFF4338CA)))
    val SeriesGradient = Brush.linearGradient(listOf(Color(0xFF14B8A6), Color(0xFF0369A1)))
    val LogoGradient = Brush.linearGradient(listOf(Color(0xFFFF8A5B), Color(0xFFE5336F)))

    /** Dark fade used behind text on top of video and pictures. */
    val ScrimBottom = Brush.verticalGradient(listOf(Color.Transparent, Color(0xF2000000)))
    val ScrimLeft = Brush.horizontalGradient(listOf(Color(0xF00B0E14), Color(0xC00B0E14), Color.Transparent))

    val CardShape = RoundedCornerShape(16.dp)
    val TileShape = RoundedCornerShape(22.dp)
    val PillShape = RoundedCornerShape(50)
    val FieldShape = RoundedCornerShape(14.dp)
}

private val AppColors = darkColorScheme(
    primary = Brand.Accent,
    onPrimary = Brand.OnAccent,
    secondary = Brand.AccentBright,
    onSecondary = Brand.OnAccent,
    background = Brand.Background,
    onBackground = Brand.Text,
    surface = Brand.Surface,
    onSurface = Brand.Text,
    surfaceVariant = Brand.SurfaceHigh,
    onSurfaceVariant = Brand.TextSecondary,
    error = Brand.Problem,
    onError = Color(0xFF2A0505),
    border = Brand.Outline,
)

/** Sized for reading from a sofa 2–3 m away: nothing important is smaller than 16sp. */
private val AppType = Typography(
    displayLarge = TextStyle(fontSize = 52.sp, lineHeight = 60.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp),
    displayMedium = TextStyle(fontSize = 42.sp, lineHeight = 50.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    displaySmall = TextStyle(fontSize = 34.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold),
    headlineLarge = TextStyle(fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.SemiBold),
    headlineMedium = TextStyle(fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold),
    headlineSmall = TextStyle(fontSize = 23.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 19.sp, lineHeight = 25.sp, fontWeight = FontWeight.Medium),
    titleSmall = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 18.sp, lineHeight = 26.sp),
    bodyMedium = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
    bodySmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun MyTvTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = AppColors, typography = AppType) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            colors = SurfaceDefaults.colors(containerColor = Brand.Background, contentColor = Brand.Text),
        ) {
            content()
        }
    }
}
