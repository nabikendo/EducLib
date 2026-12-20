package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IsbnTest {
    @Test
    fun validIsbn13WithAndWithoutHyphens() {
        assertTrue(Isbn.isValid("978-85-359-0277-8"))
        assertTrue(Isbn.isValid("9788535902778"))
    }

    @Test
    fun validIsbn10WithCheckDigitX() {
        assertTrue(Isbn.isValid("0-8044-2957-X"))
        assertTrue(Isbn.isValid("080442957x"))
    }

    @Test
    fun wrongCheckDigitIsRefused() {
        assertFalse(Isbn.isValid("9788535902779"))
        assertFalse(Isbn.isValid("0804429570"))
    }

    @Test
    fun wrongLengthOrLettersAreRefused() {
        assertFalse(Isbn.isValid("12345"))
        assertFalse(Isbn.isValid("97885359027AB"))
        assertFalse(Isbn.isValid(""))
    }

    @Test
    fun isbn10ConvertsToIsbn13() {
        assertEquals("9780306406157", Isbn.toIsbn13("0-306-40615-2"))
    }

    @Test
    fun isbn13IsKeptAndInvalidReturnsNull() {
        assertEquals("9788535902778", Isbn.toIsbn13("978-85-359-0277-8"))
        assertNull(Isbn.toIsbn13("9788535902779"))
    }
}
