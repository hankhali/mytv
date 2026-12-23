package io.github.hankhali.mytv.data

/**
 * Finds the channel Live TV switches to when nobody has pressed a button for a long time:
 * a Quran channel, preferring the Saudi one (Makkah), and a TV channel over a radio one.
 */
object QuranChannel {
    /** Looked up in the channel names (any one is enough). */
    val lookups = listOf("quran", "qur'an", "koran", "قرآن", "قران")

    private val quranWords = listOf("quran", "qur an", "koran", "قرآن", "قران")
    private val saudiWords = setOf("saudi", "ksa", "sa", "makkah", "makka", "mecca", "السعودية", "السعوديه", "السعودي", "مكة", "مكه")
    private val radioWords = listOf("radio", "اذاعة", "إذاعة", "اذاعه", "إذاعه")

    /** Null when [name] isn't a Quran channel; otherwise higher is a better pick. */
    fun score(name: String): Int? {
        val n = SearchText.normalize(name)
        if (quranWords.none { n.contains(it) }) return null
        val tokens = n.split(' ')
        var score = 0
        if (tokens.any { it in saudiWords } || n.contains("saudi") || n.contains("السعودي")) score += 10
        if (radioWords.any { n.contains(it) }) score -= 5
        return score
    }

    /** The best Quran channel in [items] (the first one wins a tie); null if there is none. */
    fun <T> best(items: List<T>, name: (T) -> String): T? {
        var best: T? = null
        var bestScore = Int.MIN_VALUE
        for (item in items) {
            val s = score(name(item)) ?: continue
            if (s > bestScore) {
                best = item
                bestScore = s
            }
        }
        return best
    }
}
