package io.github.hankhali.mytv

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.github.hankhali.mytv.ui.AppNav
import io.github.hankhali.mytv.ui.theme.MyTvTheme
import io.github.hankhali.mytv.util.UserActivity

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // TV: use the whole screen. The on-screen keyboard still shows; screens move up for it.
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        setContent {
            MyTvTheme {
                AppNav()
            }
        }
    }

    /** Every remote button counts as someone watching (see Live TV's "Still watching?"). */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        UserActivity.touch()
        return super.dispatchKeyEvent(event)
    }

    override fun onResume() {
        super.onResume()
        UserActivity.touch()
    }
}
