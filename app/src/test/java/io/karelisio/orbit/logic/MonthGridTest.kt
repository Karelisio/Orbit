package io.karelisio.orbit.logic

import java.time.DayOfWeek
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MonthGridTest {
    @Test
    fun gridStartsOnMondayAndCoversSixWeeks() {
        // Décembre 2026 commence un mardi : la grille part du lundi 30 novembre.
        val days = monthGridDays(YearMonth.of(2026, 12))
        assertEquals(MONTH_GRID_DAYS, days.size)
        assertEquals(day(2026, 11, 30), days.first())
        assertEquals(day(2027, 1, 10), days.last())
        assertTrue(days.withIndex().all { (i, d) -> d.dayOfWeek == DayOfWeek.of(i % 7 + 1) })
    }

    @Test
    fun monthStartingOnMondayHasNoLeadingDays() {
        val days = monthGridDays(YearMonth.of(2027, 2))
        assertEquals(day(2027, 2, 1), days.first())
    }

    @Test
    fun pagesMapToMonthsBothWays() {
        val origin = YearMonth.of(2026, 12)
        assertEquals(origin, monthForPage(MONTH_PAGE_ORIGIN, origin))
        assertEquals(YearMonth.of(2027, 1), monthForPage(MONTH_PAGE_ORIGIN + 1, origin))
        assertEquals(YearMonth.of(2025, 12), monthForPage(MONTH_PAGE_ORIGIN - 12, origin))
        for (offset in listOf(-30, -1, 0, 5, 240)) {
            val month = origin.plusMonths(offset.toLong())
            assertEquals(month, monthForPage(pageForMonth(month, origin), origin))
        }
        // Hors plage : borné aux pages existantes.
        assertEquals(MONTH_PAGE_COUNT - 1, pageForMonth(origin.plusYears(500), origin))
        assertEquals(0, pageForMonth(origin.minusYears(500), origin))
    }
}
