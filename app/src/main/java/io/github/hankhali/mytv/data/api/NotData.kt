package io.github.hankhali.mytv.data.api

import kotlinx.serialization.SerializationException

/**
 * The provider answered, but with something that isn't data: usually a web page from the provider,
 * a block page from the internet company, or a short refusal. [shown] is that page's title or text,
 * short enough to put on screen; null when there's nothing readable.
 */
class NotDataException(val shown: String?) : SerializationException("Not data: ${shown ?: "unreadable"}") {
    companion object {
        private val TITLE = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        private val TAG = Regex("<[^>]+>")
        private const val MAX = 80

        fun from(text: String): NotDataException {
            val title = TITLE.find(text)?.groupValues?.get(1)?.let(::clean)
            val plain = if (title == null && !text.trimStart().startsWith("<")) {
                text.lineSequence().map(::clean).firstOrNull { it.isNotEmpty() }
            } else {
                null
            }
            return NotDataException((title ?: plain)?.takeIf { it.isNotEmpty() }?.let {
                if (it.length > MAX) it.take(MAX - 1).trimEnd() + "…" else it
            })
        }

        private fun clean(s: String): String =
            TAG.replace(s, " ").replace("&amp;", "&").replace("&nbsp;", " ").replace(Regex("\\s+"), " ").trim()
    }
}
