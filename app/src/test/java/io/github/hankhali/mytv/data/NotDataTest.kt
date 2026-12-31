package io.github.hankhali.mytv.data

import io.github.hankhali.mytv.data.api.NotDataException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotDataTest {
    @Test
    fun webPageShowsItsTitle() {
        val page = "<html><head><title>\n  Access &amp; Denied </title></head><body>x</body></html>"
        assertEquals("Access & Denied", NotDataException.from(page).shown)
    }

    @Test
    fun plainTextShowsFirstLine() {
        assertEquals("Unsupported player", NotDataException.from("\n Unsupported player \nmore").shown)
    }

    @Test
    fun pageWithoutTitleShowsNothing() {
        assertNull(NotDataException.from("<html><body><p>hi</p></body></html>").shown)
    }

    @Test
    fun longTextIsCut() {
        val shown = NotDataException.from("a".repeat(200)).shown!!
        assertEquals(80, shown.length)
    }
}
