package io.github.hankhali.mytv.data.playlist

import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

/** One channel from an M3U playlist. [link] is a [StreamLink] (address plus any headers it needs). */
data class M3uChannel(
    val name: String,
    val group: String,
    val logo: String?,
    val link: String,
)

/** A channel after merging several lists: every working-looking link we know for it, best first. */
data class FreeChannel(
    val name: String,
    val group: String,
    val logo: String?,
    val links: List<String>,
)

/**
 * A stream address with the request headers it needs, written the way Kodi and most IPTV apps
 * do: "https://host/live.m3u8|User-Agent=VLC%2F3.0&Referer=https%3A%2F%2Fsite%2F".
 */
object StreamLink {
    fun encode(url: String, headers: Map<String, String>): String =
        if (headers.isEmpty()) {
            url
        } else {
            url + "|" + headers.entries.joinToString("&") { (k, v) -> k + "=" + URLEncoder.encode(v, "UTF-8") }
        }

    fun decode(link: String): Pair<String, Map<String, String>> {
        val bar = link.indexOf('|')
        if (bar < 0) return link to emptyMap()
        val headers = link.substring(bar + 1).split('&').mapNotNull { part ->
            val eq = part.indexOf('=')
            if (eq <= 0) return@mapNotNull null
            val name = part.substring(0, eq).trim()
            val value = runCatching { URLDecoder.decode(part.substring(eq + 1), "UTF-8") }.getOrDefault(part.substring(eq + 1))
            canonicalHeader(name) to value
        }.toMap()
        return link.substring(0, bar) to headers
    }

    private fun canonicalHeader(name: String): String = when (name.lowercase(Locale.ROOT)) {
        "user-agent", "useragent" -> "User-Agent"
        "referer", "referrer" -> "Referer"
        "origin" -> "Origin"
        else -> name
    }
}

/**
 * Reads M3U / M3U8 channel lists (the "#EXTINF" format almost every free list uses).
 * Forgiving: unknown lines are skipped and a broken entry never stops the rest being read.
 * Picks up the headers some streams need (#EXTVLCOPT http-user-agent / http-referrer).
 */
object M3u {
    private val attribute = Regex("""([A-Za-z0-9_-]+)="([^"]*)"""")
    /** Letters in circles (Ⓖ, Ⓨ, Ⓢ…) that some lists put in names as markers. */
    private val circledLetters = Regex("[Ⓐ-ⓩ]")
    /** "(1080p)", "[Geo-blocked]", "[Not 24/7]" and the like. */
    private val nameNoise = Regex("""\s*(\(\d{3,4}[pi]\)|\[[^\]]*\])""")

    /** Hosts whose streams only work inside their own apps, so they never play here. */
    private val appOnlyHosts = listOf("youtube.com", "youtu.be", "pluto.tv", "twitch.tv", "dailymotion.com/video")

    fun parse(text: String): List<M3uChannel> {
        val channels = ArrayList<M3uChannel>()
        var info: String? = null
        var groupFromTag: String? = null
        val headers = LinkedHashMap<String, String>()
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            when {
                line.isEmpty() -> Unit
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    info = line
                    groupFromTag = null
                    headers.clear()
                }
                line.startsWith("#EXTGRP:", ignoreCase = true) -> groupFromTag = line.substringAfter(':').trim()
                line.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                    val option = line.substringAfter(':')
                    val value = option.substringAfter('=', "").trim()
                    when (option.substringBefore('=').trim().lowercase(Locale.ROOT)) {
                        "http-user-agent" -> if (value.isNotEmpty()) headers["User-Agent"] = value
                        "http-referrer", "http-referer" -> if (value.isNotEmpty()) headers["Referer"] = value
                    }
                }
                line.startsWith("#") -> Unit
                info != null -> {
                    toChannel(info, groupFromTag, line, headers)?.let { channels += it }
                    info = null
                    headers.clear()
                }
            }
        }
        return channels
    }

    private fun toChannel(info: String, groupFromTag: String?, rawUrl: String, headers: Map<String, String>): M3uChannel? {
        val (url, inlineHeaders) = StreamLink.decode(rawUrl)
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) return null
        val lowerUrl = url.lowercase(Locale.ROOT)
        if (appOnlyHosts.any { it in lowerUrl }) return null

        val attrs = attribute.findAll(info).associate { it.groupValues[1].lowercase(Locale.ROOT) to it.groupValues[2] }
        // The name follows the first comma after the last quoted attribute (names may contain commas).
        val lastQuote = info.lastIndexOf('"')
        val comma = info.indexOf(',', startIndex = if (lastQuote >= 0) lastQuote else 0)
        val title = if (comma >= 0) info.substring(comma + 1) else ""
        val name = cleanName(title).ifEmpty { cleanName(attrs["tvg-name"].orEmpty()) }.ifEmpty { return null }

        val group = (attrs["group-title"] ?: groupFromTag).orEmpty()
            .split(';').firstOrNull { it.isNotBlank() }?.trim()
            ?.takeUnless { it.equals("Undefined", ignoreCase = true) }
            ?: "Other"
        val logo = attrs["tvg-logo"]?.trim()?.takeIf { it.startsWith("http", ignoreCase = true) }
        val allHeaders = LinkedHashMap(headers).apply { putAll(inlineHeaders) }
        return M3uChannel(name, canonicalGroup(group), logo, StreamLink.encode(url, allHeaders))
    }

    fun cleanName(text: String): String =
        nameNoise.replace(circledLetters.replace(text, ""), "").replace(Regex("\\s+"), " ").trim()

    /** Different lists spell some countries differently; use one spelling so they merge. */
    fun canonicalGroup(group: String): String = when (group.trim().lowercase(Locale.ROOT)) {
        "uk", "great britain" -> "United Kingdom"
        "usa", "us" -> "United States"
        "uae" -> "United Arab Emirates"
        "ksa" -> "Saudi Arabia"
        else -> group.trim()
    }

    /** Name used to spot the same channel in two lists: "MTV Lebanon HD" and "MTV Lebanon" match. */
    fun matchKey(name: String): String =
        name.lowercase(Locale.ROOT)
            .replace(Regex("[^\\p{L}\\p{Nd}]"), "")
            .removeSuffix("hd")
            .removeSuffix("tv")

    /**
     * Joins lists: the same channel (same country, same name) becomes one entry with every
     * different link, the first list's links first. Order follows the first list, then new
     * channels from the others.
     */
    fun merge(lists: List<List<M3uChannel>>): List<FreeChannel> {
        val merged = LinkedHashMap<String, FreeChannelBuilder>()
        for (list in lists) {
            for (c in list) {
                val key = c.group.lowercase(Locale.ROOT) + "|" + matchKey(c.name)
                val entry = merged.getOrPut(key) { FreeChannelBuilder(c.name, c.group, c.logo) }
                if (entry.logo == null) entry.logo = c.logo
                if (entry.links.none { sameAddress(it, c.link) }) entry.links += c.link
            }
        }
        return merged.values.map { FreeChannel(it.name, it.group, it.logo, it.links.toList()) }
    }

    private fun sameAddress(a: String, b: String) = a.substringBefore('|') == b.substringBefore('|')

    private class FreeChannelBuilder(val name: String, val group: String, var logo: String?) {
        val links = ArrayList<String>()
    }

    /** A stable number for a channel, so favourites and "last channel" survive list updates. */
    fun idFor(group: String, name: String): Long {
        var hash = -0x340d631b7bdddcdbL // FNV-1a 64-bit offset basis
        for (ch in group.lowercase(Locale.ROOT) + "|" + matchKey(name)) {
            hash = hash xor ch.code.toLong()
            hash *= 0x100000001b3L
        }
        return hash and Long.MAX_VALUE
    }
}
