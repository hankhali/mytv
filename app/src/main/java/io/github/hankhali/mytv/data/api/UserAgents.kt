package io.github.hankhali.mytv.data.api

import android.content.Context
import android.content.SharedPreferences

/**
 * The name mytv gives itself to providers. Some providers only answer apps they recognise and send
 * anything else a web page or a refusal. When that happens [XtreamApi] tries the other names here,
 * and the one that works is kept for every later request, video streams included.
 */
object UserAgents {
    private const val PREFS = "network"
    private const val KEY = "user_agent"

    const val VLC = "VLC/3.0.20 LibVLC/3.0.20"
    const val OKHTTP = "okhttp/4.12.0"
    const val BROWSER =
        "Mozilla/5.0 (Linux; Android 11) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

    private var prefs: SharedPreferences? = null

    var own: String = "mytv"
        private set

    @Volatile
    var current: String = own
        private set

    fun init(context: Context, own: String) {
        this.own = own
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        current = prefs?.getString(KEY, null)?.takeIf { it in candidates() } ?: own
    }

    fun candidates(): List<String> = listOf(own, VLC, OKHTTP, BROWSER)

    /** [current] first, then the others. */
    fun tryOrder(): List<String> = listOf(current) + candidates().filter { it != current }

    fun use(agent: String) {
        if (agent == current) return
        current = agent
        prefs?.edit()?.putString(KEY, agent)?.apply()
    }
}
