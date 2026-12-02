package io.karelisio.orbit.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocalDatesTest {
    @Test
    fun validDateAcceptedAsIs() {
        assertEquals("2026-09-30", parseDateParam("2026-09-30"))
        assertEquals("2028-02-29", parseDateParam("2028-02-29"))
    }

    @Test
    fun invalidDateIgnored() {
        val bad = listOf("2026-02-30", "2027-02-29", "2026-13-01", "2026-9-30", "abc", "", " 2026-09-30", "2026-09-30T10:00", null)
        for (value in bad) assertNull(value.toString(), parseDateParam(value))
    }

    @Test
    fun workerTimestamps() {
        assertEquals(1790751600000L, parseTimestamp("2026-09-30T07:00:00.000Z")?.toEpochMilli())
        assertEquals(1790751600000L, parseTimestamp("2026-09-30T09:00:00+02:00")?.toEpochMilli())
        assertNull(parseTimestamp("pas une date"))
        assertNull(parseTimestamp(null))
    }
}
