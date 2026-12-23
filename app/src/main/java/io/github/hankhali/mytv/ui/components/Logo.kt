package io.github.hankhali.mytv.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.hankhali.mytv.ui.theme.Brand

/** The mytv mark: a rounded square with a play button and a small "on air" wave. */
@Composable
fun LogoMark(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(size)
            .background(Brand.LogoGradient, RoundedCornerShape(size * 0.28f)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size)) {
            val s = this.size.width
            val play = Path().apply {
                moveTo(s * 0.36f, s * 0.27f)
                lineTo(s * 0.74f, s * 0.5f)
                lineTo(s * 0.36f, s * 0.73f)
                close()
            }
            drawPath(play, Color.White)
            drawArc(
                color = Color.White.copy(alpha = 0.55f),
                startAngle = -50f,
                sweepAngle = 100f,
                useCenter = false,
                topLeft = Offset(s * 0.62f, s * 0.3f),
                size = androidx.compose.ui.geometry.Size(s * 0.24f, s * 0.4f),
                style = Stroke(width = s * 0.05f, cap = StrokeCap.Round),
            )
        }
    }
}

/** Mark plus the "mytv" word, with "tv" in the accent colour. */
@Composable
fun Logo(modifier: Modifier = Modifier, markSize: Dp = 40.dp) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        LogoMark(markSize)
        Spacer(Modifier.width(markSize * 0.28f))
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = Brand.Text)) { append("my") }
                withStyle(SpanStyle(color = Brand.Accent)) { append("tv") }
            },
            fontSize = (markSize.value * 0.78f).sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.5).sp,
        )
    }
}
