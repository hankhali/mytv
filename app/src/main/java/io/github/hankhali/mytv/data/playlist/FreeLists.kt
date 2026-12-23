package io.github.hankhali.mytv.data.playlist

import io.github.hankhali.mytv.data.AppError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * Ready-made free channel lists, so nobody has to type a link with the remote.
 * mytv doesn't host any of these channels: each list is kept by its own public project and
 * downloaded fresh, so dead links are fixed there rather than in the app.
 */
enum class FreePack(val title: String, val description: String, val url: String) {
    FREE_TV(
        "Free TV",
        "Official free channels from TV stations worldwide, by country. About 2,000.",
        FREE_TV_URL,
    ),
    LEBANON(
        "Lebanese channels",
        "MTV, Tele Liban, Al Mayadeen, Voice of Lebanon, NourSAT and more.",
        "$FREE_TV_URL#group=Lebanon",
    ),
    ARABIC(
        "Arabic channels",
        "Free Arabic channels: news, kids, sport, religion and more.",
        "https://iptv-org.github.io/iptv/languages/ara.m3u",
    ),
    WORLD(
        "World channels",
        "The biggest free list: about 10,000 channels, sorted by country. Takes longer to load.",
        "https://iptv-org.github.io/iptv/index.country.m3u",
    ),
    ;

    companion object {
        fun forUrl(url: String): FreePack? = entries.firstOrNull { it.url == url }
    }
}

private const val FREE_TV_URL = "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8"

/**
 * Downloads and reads a channel list. A link ending in "#group=Name" keeps only that group
 * (the part after # is never sent to the server).
 */
class PlaylistApi(private val client: OkHttpClient) {
    suspend fun channels(url: String): List<M3uChannel> = withContext(Dispatchers.IO) {
        val onlyGroup = url.substringAfter("#group=", "").takeIf { it.isNotEmpty() }
        val request = Request.Builder().url(url.substringBefore('#')).get().build()
        val text = try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw AppError.FreeListUnavailable()
                response.body?.string() ?: throw AppError.FreeListUnavailable()
            }
        } catch (e: IOException) {
            throw AppError.FreeListUnavailable()
        }
        val channels = M3u.parse(text).filter { onlyGroup == null || it.group.equals(onlyGroup, ignoreCase = true) }
        if (channels.isEmpty()) throw AppError.FreeListUnavailable()
        channels
    }
}
