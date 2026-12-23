package io.github.hankhali.mytv.data.playlist

import io.github.hankhali.mytv.data.AppError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

/**
 * The free channels mytv opens with. mytv doesn't host any of them: each list is kept by its own
 * public project and downloaded fresh, so dead links get fixed there rather than in the app.
 * Both lists are merged, so a channel whose link is dead in one list can still play from the other.
 */
object FreeSources {
    /** The "address" saved for the built-in free channels login. */
    const val ALL = "mytv-free://all"
    const val NAME = "Free channels"

    /** Official broadcaster streams, checked by hand. Tried first. */
    const val FREE_TV = "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8"
    /** The largest public list, grouped by country. Adds channels and backup links. */
    const val IPTV_ORG = "https://iptv-org.github.io/iptv/index.country.m3u"

    /** Countries listed first in Live TV (after the box's own country). */
    val PINNED_GROUPS = listOf("Lebanon")

    /** Addresses used by 0.3.0's separate channel packs; those logins are folded into [ALL]. */
    val OLD_PACKS = setOf(
        FREE_TV,
        "$FREE_TV#group=Lebanon",
        "https://iptv-org.github.io/iptv/languages/ara.m3u",
        IPTV_ORG,
    )
}

/** Downloads and reads channel lists. */
class PlaylistApi(private val client: OkHttpClient) {

    /** Every channel behind [url]; for [FreeSources.ALL], the merged free lists. */
    suspend fun channels(url: String): List<FreeChannel> = withContext(Dispatchers.IO) {
        if (url == FreeSources.ALL) {
            val lists = coroutineScope {
                listOf(FreeSources.FREE_TV, FreeSources.IPTV_ORG).map { source ->
                    async { fetchOrNull(source) }
                }.awaitAll()
            }.filterNotNull()
            if (lists.isEmpty()) throw AppError.FreeListUnavailable()
            M3u.merge(lists)
        } else {
            // A link ending in "#group=Name" keeps only that group (the part after # is never sent).
            val onlyGroup = url.substringAfter("#group=", "").takeIf { it.isNotEmpty() }
            val list = fetch(url.substringBefore('#'))
                .filter { onlyGroup == null || it.group.equals(onlyGroup, ignoreCase = true) }
            if (list.isEmpty()) throw AppError.FreeListUnavailable()
            M3u.merge(listOf(list))
        }
    }

    private fun fetchOrNull(url: String): List<M3uChannel>? = try {
        fetch(url).takeIf { it.isNotEmpty() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private fun fetch(url: String): List<M3uChannel> {
        val request = Request.Builder().url(url).get().build()
        val text = try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw AppError.FreeListUnavailable()
                response.body?.string() ?: throw AppError.FreeListUnavailable()
            }
        } catch (e: IOException) {
            throw AppError.FreeListUnavailable()
        }
        return M3u.parse(text)
    }
}
