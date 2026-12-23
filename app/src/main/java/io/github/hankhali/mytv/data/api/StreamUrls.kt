package io.github.hankhali.mytv.data.api

import android.net.Uri
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** What we understood from the "server address" box. */
data class ServerInput(
    /** "scheme://host[:port][/path]", no trailing slash. */
    val server: String,
    /** False when no port was typed, so other common ports are worth trying. */
    val hasPort: Boolean,
    /** Filled when a full provider link with the login in it was pasted. */
    val username: String? = null,
    val password: String? = null,
)

object ServerUrl {
    /** Ports IPTV providers commonly use, tried in this order when none was typed and the first try fails. */
    val COMMON_PORTS = listOf(8080, 25461, 8000, 80)

    private val brokenScheme = Regex("^(?i)h?t{1,2}p{1,2}(s?)(?:[:;]+/*|/+)")

    /**
     * Turns what someone typed into a usable address, fixing common slips:
     * spaces, capital letters, a missing or mistyped "http://" ("htp:/", "http//"), commas instead
     * of dots, ";" instead of ":" before the port, a trailing slash, and pasted links that end in
     * player_api.php or get.php (their username and password are picked up too).
     */
    fun parse(input: String): ServerInput? {
        var text = input.trim()
            .replace(Regex("\\s+"), "")
            .replace('\\', '/')
            .replace('，', ',')
            .replace('。', '.')
        if (text.isEmpty()) return null

        val scheme = brokenScheme.find(text)
        text = if (scheme != null) {
            "http${scheme.groupValues[1].lowercase()}://" + text.substring(scheme.range.last + 1)
        } else {
            "http://$text"
        }
        val schemeEnd = text.indexOf("://") + 3
        val rest = text.substring(schemeEnd)
        val authorityEnd = rest.indexOfAny(charArrayOf('/', '?', '#')).let { if (it < 0) rest.length else it }
        var authority = rest.substring(0, authorityEnd).replace(',', '.').replace(';', ':').trim('.').lowercase()
        if (authority.endsWith(":")) authority = authority.dropLast(1)
        text = text.substring(0, schemeEnd) + authority + rest.substring(authorityEnd)

        val url = text.toHttpUrlOrNull() ?: return null
        if (url.host.isBlank() || (!url.host.contains('.') && url.host != "localhost")) return null
        val hasPort = Regex(":\\d+$").containsMatchIn(authority)

        val segments = url.pathSegments.filter { it.isNotBlank() }.toMutableList()
        if (segments.lastOrNull()?.endsWith(".php", ignoreCase = true) == true) segments.removeAt(segments.lastIndex)
        val builder = HttpUrl.Builder().scheme(url.scheme).host(url.host).port(url.port)
        segments.forEach { builder.addPathSegment(it) }
        return ServerInput(
            server = builder.build().toString().trimEnd('/'),
            hasPort = hasPort,
            username = url.queryParameter("username")?.takeIf { it.isNotBlank() },
            password = url.queryParameter("password")?.takeIf { it.isNotBlank() },
        )
    }

    fun normalize(input: String): String? = parse(input)?.server

    /** The same address on another port. */
    fun withPort(server: String, port: Int): String {
        val url = server.toHttpUrlOrNull() ?: return server
        return url.newBuilder().port(port).build().toString().trimEnd('/')
    }

    /** The same address over plain http (some providers' https certificates are broken). */
    fun asHttp(server: String): String {
        val url = server.toHttpUrlOrNull() ?: return server
        val port = if (url.port == 443) 80 else url.port
        return url.newBuilder().scheme("http").port(port).build().toString().trimEnd('/')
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

    fun movie(c: Credentials, streamId: Long, extension: String?): String =
        "${c.server}/movie/${segment(c.username)}/${segment(c.password)}/$streamId.${extension.orDefault()}"

    fun episode(c: Credentials, episodeId: Long, extension: String?): String =
        "${c.server}/series/${segment(c.username)}/${segment(c.password)}/$episodeId.${extension.orDefault()}"

    private fun String?.orDefault(): String = this?.trim()?.trimStart('.')?.takeIf { it.isNotEmpty() } ?: "mp4"

    private fun segment(value: String): String = Uri.encode(value)
}
