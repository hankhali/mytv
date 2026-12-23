package io.github.hankhali.mytv.ui.live

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import io.github.hankhali.mytv.R

/**
 * The video picture. [preview] uses a TextureView so it can have rounded corners and scale with
 * focus; full screen uses the default SurfaceView. Neither ever takes focus from the remote.
 */
@OptIn(UnstableApi::class)
@Composable
fun PlayerSurface(player: ExoPlayer, preview: Boolean, modifier: Modifier = Modifier) {
    AndroidView(
        factory = { context ->
            val view = if (preview) {
                LayoutInflater.from(context).inflate(R.layout.player_preview, null) as PlayerView
            } else {
                PlayerView(context).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                }
            }
            view.apply {
                keepScreenOn = true
                isFocusable = false
                isFocusableInTouchMode = false
                descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                this.player = player
            }
        },
        update = { it.player = player },
        onRelease = { it.player = null },
        modifier = modifier,
    )
}
