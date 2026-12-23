package io.github.hankhali.mytv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import io.github.hankhali.mytv.ui.AppNav
import io.github.hankhali.mytv.ui.theme.MyTvTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MyTvTheme {
                AppNav()
            }
        }
    }
}
