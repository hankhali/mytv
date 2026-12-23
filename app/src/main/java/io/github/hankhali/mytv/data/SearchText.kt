package io.github.hankhali.mytv.data

/**
 * Matching names to what was typed. Case, dashes, dots and the like don't matter, and the words
 * can be in any order: "spider man" finds "Spider-Man: Homecoming" and "EN | The Spider Man".
 */
object SearchText {
    /** Anything that isn't a letter, a digit or an accent mark separates words. */
    private val separators = Regex("[^\\p{L}\\p{N}\\p{M}]+")

    fun normalize(text: String): String = text.lowercase().replace(separators, " ").trim()

    fun words(query: String): List<String> = normalize(query).split(' ').filter { it.isNotEmpty() }

    /** A LIKE pattern that finds [word] anywhere, with LIKE's own wildcards taken literally (ESCAPE '\'). */
    fun likePattern(word: String): String =
        "%" + word.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"

    fun matches(name: String, words: List<String>): Boolean {
        val n = normalize(name)
        return words.all { n.contains(it) }
    }

    /** Lower is better: the exact name, then names where the typed words start a word, then the rest. */
    fun rank(name: String, words: List<String>): Int {
        val n = normalize(name)
        val phrase = words.joinToString(" ")
        val tokens = n.split(' ')
        return when {
            n == phrase -> 0
            n.startsWith(phrase) || n.contains(" $phrase") -> 1
            words.all { w -> tokens.any { it.startsWith(w) } } -> 2
            else -> 3
        }
    }

    /**
     * Keeps the items whose name has every typed word, best matches first. Items that match
     * equally well keep their order (newest first, from the database).
     */
    fun <T> filter(items: List<T>, query: String, limit: Int, name: (T) -> String): List<T> {
        val w = words(query)
        if (w.isEmpty()) return emptyList()
        return items.asSequence()
            .filter { matches(name(it), w) }
            .map { it to rank(name(it), w) }
            .sortedBy { it.second }
            .map { it.first }
            .take(limit)
            .toList()
    }

    /** The word to look up in the database first: the longest narrows things down most. */
    fun lookupWord(query: String): String? = words(query).maxByOrNull { it.length }
}
