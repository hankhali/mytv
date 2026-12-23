package io.github.hankhali.mytv.util

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * When a remote button was last pressed, anywhere in the app. The app can't see whether anyone
 * is in front of the TV, so "nobody's watching" means "no button pressed for a long time".
 */
object UserActivity {
    private val _lastInput = MutableStateFlow(SystemClock.elapsedRealtime())

    /** [SystemClock.elapsedRealtime] of the last button press. */
    val lastInput: StateFlow<Long> = _lastInput.asStateFlow()

    fun touch() {
        _lastInput.value = SystemClock.elapsedRealtime()
    }
}
