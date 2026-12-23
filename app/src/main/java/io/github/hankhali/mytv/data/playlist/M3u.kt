package io.github.hankhali.mytv.data.playlist

/** One channel from an M3U playlist. */
data class M3uChannel(
    val name: String,
    val group: String,
    val logo: String?,
    val url: String,
)

/**
 * Reads M3U / M3U8 channel lists (the "#EXTINF" format almost every free list uses).
 * Forgiving: unknown lines are skipped and a broken entry never stops the rest being read.
 */
object M3u {
    private val attribute = Regex("""([A-Za-z0-9_-]+)="([^"]*)"""")
    /** Letters in circles (Ⓖ, Ⓨ, Ⓢ…) that some lists put in names as markers. */
    private val circledLetters = Regex("[Ⓐ-ⓩ]")

    /** Hosts whose streams only work inside their own apps, so they never play here. */
    private val appOnlyHosts = listOf("youtube.com", "youtu.be", "pluto.tv", "twitch.tv", "dailymotion.com/video")

    fun parse(text: String): List<M3uChannel> {
        val channels = ArrayList<M3uChannel>()
        var info: String? = null
        var groupFromTag: String? = null
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            when {
                line.isEmpty() -> Unit
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    info = line
                    groupFromTag = null
                }
                line.startsWith("#EXTGRP:", ignoreCase = true) -> groupFromTag = line.substringAfter(':').trim()
                line.startsWith("#") -> Unit
                info != null -> {
                    toChannel(info, groupFromTag, line)?.let { channels += it }
                    info = null
                }
            }
        }
        return channels
    }

    private fun toChannel(info: String, groupFromTag: String?, url: String): M3uChannel? {
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) return null
        val lowerUrl = url.lowercase()
        if (appOnlyHosts.any { it in lowerUrl }) return null

        val attrs = attribute.findAll(info).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
        // The name follows the first comma after the last quoted attribute (names may contain commas).
        val lastQuote = info.lastIndexOf('"')
        val comma = info.indexOf(',', startIndex = if (lastQuote >= 0) lastQuote else 0)
        val title = if (comma >= 0) info.substring(comma + 1) else ""
        val name = clean(title).ifEmpty { clean(attrs["tvg-name"].orEmpty()) }.ifEmpty { return null }

        val group = (attrs["group-title"] ?: groupFromTag).orEmpty()
            .split(';').firstOrNull { it.isNotBlank() }?.trim()
            ?.takeUnless { it.equals("Undefined", ignoreCase = true) }
            ?: "Other"
        val logo = attrs["tvg-logo"]?.trim()?.takeIf { it.startsWith("http", ignoreCase = true) }
        return M3uChannel(name, group, logo, url)
    }

    private fun clean(text: String): String =
        circledLetters.replace(text, "").replace(Regex("\\s+"), " ").trim()

    /** A stable number for a channel, so favourites and "last channel" survive list updates. */
    fun idFor(group: String, url: String): Long {
        var hash = -0x340d631b7bdddcdbL // FNV-1a 64-bit offset basis
        for (ch in "$group|$url") {
            hash = hash xor ch.code.toLong()
            hash *= 0x100000001b3L
        }
        return hash and Long.MAX_VALUE
    }
}
