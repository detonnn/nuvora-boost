package com.nuvora.boost.core.util

import org.junit.Assert.assertEquals
import org.junit.Test

class FormattersTest {

    @Test
    fun `formats bytes signed deltas temperatures and durations accurately`() {
        assertEquals("0 B", Formatters.formatBytes(-50L))
        assertEquals("512 B", Formatters.formatBytes(512L))
        assertEquals("1.5 KB", Formatters.formatBytes(1536L))
        assertEquals("2.0 MB", Formatters.formatBytes(2L * 1024L * 1024L))
        assertEquals("1.50 GB", Formatters.formatBytes((1.5 * 1024 * 1024 * 1024).toLong()))

        assertEquals("+2.0 MB", Formatters.formatSignedBytes(2L * 1024L * 1024L))
        assertEquals("-1.0 KB", Formatters.formatSignedBytes(-1024L))
        assertEquals("0 B", Formatters.formatSignedBytes(0L))

        assertEquals("38.5°C", Formatters.formatTemperature(38.52f))
        assertEquals("Never scanned", Formatters.formatTimestamp(null))
        assertEquals("2h 15m", Formatters.formatDurationShort(135L * 60_000L))
    }
}
