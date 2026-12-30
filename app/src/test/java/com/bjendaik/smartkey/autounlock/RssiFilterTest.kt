package com.bjendaik.smartkey.autounlock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RssiFilterTest {

    @Test
    fun `empty filter returns null`() {
        assertNull(RssiFilter(4).average())
    }

    @Test
    fun `moving average smooths readings within window`() {
        val f = RssiFilter(3)
        assertEquals(-70, f.push(-70))
        assertEquals(-68, f.push(-66))
        assertEquals(-66, f.push(-62))
        assertEquals(-63, f.push(-61))
    }

    @Test
    fun `spike is clamped to reduce pocket jitter`() {
        val f = RssiFilter(4)
        f.push(-72)
        f.push(-72)
        val afterSpike = f.push(-30)
        assertTrue("Spike should be clamped, got $afterSpike", afterSpike < -58)
    }
}
