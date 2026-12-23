package io.github.hankhali.mytv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import io.github.hankhali.mytv.ui.theme.AppIcons
import io.github.hankhali.mytv.ui.theme.Brand

private val PosterShape = RoundedCornerShape(12.dp)

/** Poster artwork, or the title on a coloured card when there is no picture (or it fails to load). */
@Composable
fun PosterImage(url: String?, title: String, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop) {
    var loaded by remember(url) { mutableStateOf(false) }
    Box(modifier.background(Brand.SurfaceHigh), contentAlignment = Alignment.Center) {
        if (!loaded) {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.linearGradient(listOf(Color(0xFF2A3242), Color(0xFF161B25))),
                ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Brand.TextSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(10.dp),
                )
            }
        }
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = contentScale,
                onState = { loaded = it is AsyncImagePainter.State.Success },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** A movie or show in a grid or row: poster, then the name under it. */
@Composable
fun PosterCard(
    title: String,
    poster: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    favourite: Boolean = false,
    progress: Float? = null,
    caption: String? = null,
    cardModifier: Modifier = Modifier,
) {
    Column(modifier) {
        FocusCard(
            onClick = onClick,
            onLongClick = onLongClick,
            shape = PosterShape,
            focusedScale = 1.07f,
            modifier = cardModifier.fillMaxWidth().aspectRatio(2f / 3f),
        ) {
            PosterImage(poster, title, Modifier.fillMaxSize().clip(PosterShape))
            if (favourite) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(6.dp).size(26.dp).background(Color(0xB0000000), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(AppIcons.HeartFilled, contentDescription = "In Favourites", tint = Brand.Accent, modifier = Modifier.size(15.dp))
                }
            }
            if (progress != null && progress > 0f) {
                ProgressLine(progress, Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(8.dp))
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            color = Brand.Text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
        if (caption != null) {
            Text(
                caption,
                style = MaterialTheme.typography.labelSmall,
                color = Brand.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
    }
}

/** "1h 52m" or "45 min". */
fun formatRuntime(seconds: Long?): String? {
    if (seconds == null || seconds <= 0) return null
    val minutes = (seconds + 30) / 60
    return if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "$minutes min"
}

/** "1:02:05" or "12:30", for positions in a video. */
fun formatPosition(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** "★ 7.4" when the provider gave a rating. */
fun formatRating(rating: Double?): String? =
    rating?.takeIf { it > 0 }?.let { "★ " + ("%.1f".format(if (it > 10) it / 10 else it)) }
