package io.github.hankhali.mytv.ui.login

import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneSignInTest {
    @Test
    fun readsFormFieldsWithSpecialCharacters() {
        val form = PhoneSignIn.parseForm("server=http%3A%2F%2Ftv.example.com%3A8080&username=Ab+c&password=p%26%3Dx&name=")
        assertEquals("http://tv.example.com:8080", form["server"])
        assertEquals("Ab c", form["username"])
        assertEquals("p&=x", form["password"])
        assertEquals("", form["name"])
    }
}
