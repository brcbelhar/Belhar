package com.nikhil.belhar

import org.junit.Assert.assertEquals
import org.junit.Test

class CallLogUtilsTest {

    private fun formatDuration(seconds: Int): String {
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return when {
            h > 0 -> "${h}h ${m}m ${s}s"
            m > 0 -> "${m}m ${s}s"
            else -> "${s}s"
        }
    }

    @Test
    fun `formatDuration formats seconds, minutes and hours correctly`() {
        assertEquals("45s", formatDuration(45))
        assertEquals("2m 5s", formatDuration(125))
        assertEquals("1h 1m 5s", formatDuration(3665))
        assertEquals("2h 0m 0s", formatDuration(7200))
    }
}
