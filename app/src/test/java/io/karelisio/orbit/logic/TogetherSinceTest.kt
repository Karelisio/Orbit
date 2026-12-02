package io.karelisio.orbit.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TogetherSinceTest {
    private fun together(since: String, y: Int, m: Int, d: Int, h: Int = 0, min: Int = 0) =
        formatTogetherDuration(togetherDuration(since, local(y, m, d, h, min).toLocalDate()))

    @Test
    fun fullDurationsNotCalendarChanges() {
        assertEquals("9 mois, 15 jours", together("2025-12-15", 2026, 9, 30, 15, 0))
    }

    @Test
    fun exactAnniversary_oneFullYear() {
        assertEquals("1 an", together("2025-09-30", 2026, 9, 30, 8, 0))
        assertEquals("11 mois, 30 jours", together("2025-09-30", 2026, 9, 29, 23, 59))
    }

    @Test
    fun firstDay_zeroDay_oneInTotal() {
        val d = togetherDuration("2026-09-30", day(2026, 9, 30))
        assertEquals("0 jour", formatTogetherDuration(d))
        assertEquals(1, d.totalDays)
    }

    @Test
    fun totalDaysIncludingFirst() {
        assertEquals(290, togetherDuration("2025-12-15", day(2026, 9, 30)).totalDays)
    }

    @Test
    fun monthEndsAndFeb29() {
        assertEquals("1 mois, 1 jour", together("2026-01-31", 2026, 3, 1))
        assertEquals("1 an", together("2024-02-29", 2025, 2, 28))
        assertEquals("3 ans, 3 mois, 2 jours", together("2023-06-10", 2026, 9, 12))
    }

    @Test
    fun futureDate_nothingNegative() {
        assertEquals(TogetherDuration(0, 0, 0, 0), togetherDuration("2027-01-01", day(2026, 9, 30)))
    }

    @Test
    fun alwaysConsistent_bruteForce() {
        for (s in 0 until 800 step 7) {
            val since = day(2023, 1, 1).plusDays(s.toLong())
            val sinceStr = since.toString()
            for (n in 0 until 1200 step 13) {
                val now = since.plusDays(n.toLong())
                val d = togetherDuration(sinceStr, now)
                assertTrue("$sinceStr + $n j", d.months in 0..11 && d.days >= 0)
                val rebuilt = since.plusYears(d.years.toLong()).plusMonths(d.months.toLong()).plusDays(d.days.toLong())
                assertEquals("$sinceStr + $n j", now, rebuilt)
            }
        }
    }
}
