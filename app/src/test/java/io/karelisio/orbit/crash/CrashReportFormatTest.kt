package io.karelisio.orbit.crash

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashReportFormatTest {
    @Test
    fun formatRoundTrips() {
        val report = CrashReport(
            1_796_000_000_000, "2.0.0", "main",
            "java.lang.IllegalStateException: boum\n\tat io.karelisio.orbit.X.y(X.kt:1)\n\nCaused by: z"
        )
        assertEquals(report, CrashReportFormat.parse(CrashReportFormat.format(report)))
    }

    @Test
    fun longTracesKeepHeadAndTail() {
        val trace = "HEAD" + "x".repeat(20_000) + "TAIL"
        val truncated = CrashReportFormat.truncate(trace)
        assertEquals(CrashReportFormat.MAX_TRACE_CHARS, truncated.length)
        assertTrue(truncated.startsWith("HEAD"))
        assertTrue(truncated.endsWith("TAIL"))
        assertTrue(truncated.contains("trace tronquée"))
        assertEquals("court", CrashReportFormat.truncate("court"))
    }

    @Test
    fun unreadableFilesAreIgnored() {
        assertNull(CrashReportFormat.parse(null))
        assertNull(CrashReportFormat.parse(""))
        assertNull(CrashReportFormat.parse("sans en-tête"))
        assertNull(CrashReportFormat.parse("version=1\n\ntrace"))
    }

    @Test
    fun dateIsFrench() {
        // 2026-12-02 13:03 UTC
        assertEquals("2 décembre 2026 à 14:03", CrashReportFormat.dateLabel(1_796_216_580_000, ZoneId.of("Europe/Paris")))
    }
}
