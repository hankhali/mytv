package io.github.hankhali.mytv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTextTest {
    @Test
    fun ignoresCaseAndPunctuation() {
        val w = SearchText.words("spider man")
        assertTrue(SearchText.matches("Spider-Man: Homecoming", w))
        assertTrue(SearchText.matches("EN | The SPIDER MAN", w))
        assertTrue(SearchText.matches("Spiderman", w))
        assertFalse(SearchText.matches("Superman", w))
    }

    @Test
    fun wordsInAnyOrder() {
        assertTrue(SearchText.matches("The Last Heist", SearchText.words("heist last")))
    }

    @Test
    fun arabicNames() {
        assertTrue(SearchText.matches("AR | مسلسل الهيبة", SearchText.words("الهيبة")))
    }

    @Test
    fun bestMatchesFirstThenOriginalOrder() {
        val names = listOf("The Ocean Deep 2", "Deep Blue", "Ocean Deep", "Into the deepest sea", "Ocean Deep 3")
        val result = SearchText.filter(names, "ocean deep", 10) { it }
        assertEquals(listOf("Ocean Deep", "The Ocean Deep 2", "Ocean Deep 3"), result)
    }

    @Test
    fun likeWildcardsAreLiteral() {
        assertEquals("%50\\%\\_off%", SearchText.likePattern("50%_off"))
    }

    @Test
    fun emptyQueryFindsNothing() {
        assertTrue(SearchText.filter(listOf("a"), "  - ", 10) { it }.isEmpty())
        assertEquals("homecoming", SearchText.lookupWord("spider homecoming"))
    }
}
