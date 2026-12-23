package io.github.hankhali.mytv.data.api

import android.net.Uri
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

object ServerUrl {
    /**
     * Turns what the user typed into "scheme://host[:port][/path]" with no trailing slash.
     * Accepts a missing scheme, a pasted player_api.php or get.php link, and stray spaces.
     */
    fun normalize(input: String): String? {
        var text = input.trim().replace(" ", "")
        if (text.isEmpty()) return null
        if (!text.startsWith("http://", ignoreCase = true) && !text.startsWith("https://", ignoreCase = true)) {
            text = "http://$text"
        }
        val url = text.toHttpUrlOrNull() ?: return null
        val segments = url.pathSegments.filter { it.isNotBlank() }.toMutableList()
        if (segments.lastOrNull()?.endsWith(".php", ignoreCase = true) == true) segments.removeAt(segments.lastIndex)
        val builder = HttpUrl.Builder().scheme(url.scheme).host(url.host).port(url.port)
        segments.forEach { builder.addPathSegment(it) }
        return builder.build().toString().trimEnd('/')
    }

    /** "host" or "host:port", for showing on screen. */
    fun displayHost(server: String): String {
        val url = server.toHttpUrlOrNull() ?: return server
        return if (url.port == HttpUrl.defaultPort(url.scheme)) url.host else "${url.host}:${url.port}"
    }
}

object StreamUrls {
    fun live(c: Credentials, streamId: Long, extension: String): String =
        "${c.server}/live/${segment(c.username)}/${segment(c.password)}/$streamId.$extension"

    private fun segment(value: String): String = Uri.encode(value)
}
