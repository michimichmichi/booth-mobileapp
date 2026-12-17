package org.umn.booth.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RegistrationValidationTest {
    @Test
    fun passwordRequiresLengthAndNumberOrSymbol() {
        assertFalse(isValidRegistrationPassword("short1!"))
        assertFalse(isValidRegistrationPassword("onlyletters"))
        assertTrue(isValidRegistrationPassword("password1"))
        assertTrue(isValidRegistrationPassword("password!"))
        assertFalse(isValidRegistrationPassword("        "))
        assertFalse(isValidRegistrationPassword("password "))
    }

    @Test
    fun validatesEmailFormat() {
        assertTrue(isValidEmail("user@example.com"))
        assertFalse(isValidEmail("a@@b.com"))
        assertFalse(isValidEmail("a@b."))
        assertFalse(isValidEmail("no-at-sign"))
    }

    @Test
    fun normalizesIndonesianPhoneNumbers() {
        assertEquals("+6281234567890", normalizeIndonesianPhone("0812-3456-7890"))
        assertEquals("+6281234567890", normalizeIndonesianPhone("6281234567890"))
        assertEquals("+6281234567890", normalizeIndonesianPhone("812 3456 7890"))
        assertNull(normalizeIndonesianPhone("12345"))
        assertNull(normalizeIndonesianPhone("7123456789"))
    }
}
