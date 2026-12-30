package com.bjendaik.smartkey.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogRedactorTest {

    @Test
    fun `redacts passwords pins tokens and long hex`() {
        val raw = "login password=MySecret123 pin:4567 token=abcDEF99 hex=0123456789abcdef0123"
        val clean = LogRedactor.sanitize(raw)
        assertFalse(clean.contains("MySecret123"))
        assertFalse(clean.contains("4567"))
        assertFalse(clean.contains("abcDEF99"))
        assertFalse(clean.contains("0123456789abcdef0123"))
        assertTrue(clean.contains("[REDACTED]"))
    }
}
