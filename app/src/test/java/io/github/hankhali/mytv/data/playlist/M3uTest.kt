package io.github.hankhali.mytv.data.playlist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class M3uTest {

    private val freeTv = """
        #EXTM3U
        #EXTINF:-1 tvg-logo="https://logo/mtv.png" group-title="Lebanon",MTV Lebanon Ⓖ
        https://dead.example/mtv.m3u8
        #EXTINF:-1 group-title="Lebanon",Some YouTube channel
        https://www.youtube.com/watch?v=abc
        #EXTINF:-1 group-title="UK",BBC One
        https://bbc.example/one.m3u8
    """.trimIndent()

    private val iptvOrg = """
        #EXTM3U
        #EXTINF:-1 tvg-id="MTV.lb" group-title="Lebanon",MTV Lebanon HD (720p) [Geo-blocked]
        #EXTVLCOPT:http-referrer=https://www.mtv.com.lb/
        #EXTVLCOPT:http-user-agent=Mozilla/5.0 (Test)
        https://good.example/mtv/index.m3u8
        #EXTINF:-1 group-title="Lebanon",Al Jadeed (1080p)
        https://jadeed.example/live.m3u8|User-Agent=VLC%2F3.0
        #EXTINF:-1 group-title="United Kingdom",BBC One (1080p)
        https://bbc2.example/one.m3u8
    """.trimIndent()

    @Test
    fun readsNamesGroupsAndHeaders() {
        val list = M3u.parse(iptvOrg)
        assertEquals(3, list.size)
        val mtv = list[0]
        assertEquals("MTV Lebanon HD", mtv.name)
        assertEquals("Lebanon", mtv.group)
        val (url, headers) = StreamLink.decode(mtv.link)
        assertEquals("https://good.example/mtv/index.m3u8", url)
        assertEquals("https://www.mtv.com.lb/", headers["Referer"])
        assertEquals("Mozilla/5.0 (Test)", headers["User-Agent"])
        assertEquals("VLC/3.0", StreamLink.decode(list[1].link).second["User-Agent"])
        assertEquals("United Kingdom", list[2].group)
    }

    @Test
    fun skipsAppOnlyLinksAndCleansMarkers() {
        val list = M3u.parse(freeTv)
        assertEquals(listOf("MTV Lebanon", "BBC One"), list.map { it.name })
        assertEquals("United Kingdom", list[1].group) // "UK" spelled the same way as the other list
    }

    @Test
    fun mergesTheSameChannelIntoBackupLinks() {
        val merged = M3u.merge(listOf(M3u.parse(freeTv), M3u.parse(iptvOrg)))
        val mtv = merged.single { it.name == "MTV Lebanon" }
        assertEquals(2, mtv.links.size)
        assertTrue(mtv.links[0].startsWith("https://dead.example/")) // first list's link first
        assertTrue(mtv.links[1].startsWith("https://good.example/")) // backup from the second list
        val bbc = merged.single { it.name == "BBC One" }
        assertEquals(2, bbc.links.size)
        assertEquals(4 - 1, merged.size) // MTV, BBC One, Al Jadeed
    }

    @Test
    fun channelIdIgnoresLinkChanges() {
        assertEquals(M3u.idFor("Lebanon", "MTV Lebanon"), M3u.idFor("Lebanon", "MTV Lebanon HD"))
    }
}
