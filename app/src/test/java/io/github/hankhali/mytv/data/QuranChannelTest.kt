package io.github.hankhali.mytv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuranChannelTest {
    private fun pick(vararg names: String) = QuranChannel.best(names.toList()) { it }

    @Test
    fun prefersSaudiTvOverOthers() {
        assertEquals("KSA | Saudi Quran TV", pick("Quran Radio", "Sharjah Quran", "KSA | Saudi Quran TV", "Sunnah TV"))
        assertEquals("AR| Al Quran Al Kareem (SA)", pick("Quran Kids", "AR| Al Quran Al Kareem (SA)"))
        assertEquals("قناة القرآن الكريم - السعودية", pick("قناة السنة النبوية", "قناة القرآن الكريم - السعودية"))
    }

    @Test
    fun tvBeforeRadio() {
        assertEquals("Saudi Quran TV", pick("Saudi Quran Radio", "Saudi Quran TV"))
    }

    @Test
    fun anyQuranChannelIfNoSaudiOne() {
        assertEquals("Qur'an TV", pick("Sports 1", "Qur'an TV"))
    }

    @Test
    fun noneWhenMissing() {
        assertNull(pick("News 24", "Sports"))
    }
}
