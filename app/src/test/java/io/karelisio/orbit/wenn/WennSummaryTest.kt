package io.karelisio.orbit.wenn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WennSummaryTest {
    @Test
    fun parsesApiJson() {
        val summary = parseWennSummary(
            """{"today":"2026-12-02","phase":"luteale","cycle_day":20,"next_period_start":"2026-12-10",
               "days_until_next_period":8,"last_period_start":"2026-11-13","average_cycle_length":27,
               "average_period_length":5,"ovulation_date":null,"fertile_window_start":null,
               "fertile_window_end":null,"updated_at":"2026-12-01T10:00:00Z","extra":1}"""
        )!!
        assertEquals("luteale", summary.phase)
        assertEquals(20, summary.cycleDay)
        assertEquals("2026-12-10", summary.nextPeriodStart)
        assertEquals(27, summary.averageCycleLength)
        assertNull(summary.ovulationDate)
    }

    @Test
    fun decimalAveragesAreRounded() {
        val summary = parseWennSummary(
            """{"today":"2026-12-02","average_cycle_length":28.5,"average_period_length":4.49}"""
        )!!
        assertEquals(29, summary.averageCycleLength)
        assertEquals(4, summary.averagePeriodLength)
        val defaults = parseWennSummary("""{"today":"2026-12-02","average_cycle_length":null}""")!!
        assertEquals(28, defaults.averageCycleLength)
        assertEquals(5, defaults.averagePeriodLength)
    }

    @Test
    fun unreadableCacheIsIgnored() {
        assertNull(parseWennSummary(null))
        assertNull(parseWennSummary("pas du json"))
        assertNull(parseWennSummary("{}"))
    }
}
