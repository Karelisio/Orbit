package io.karelisio.orbit.logic

import io.karelisio.orbit.logic.TaskRecurrence.DAILY
import io.karelisio.orbit.logic.TaskRecurrence.MONTHLY
import io.karelisio.orbit.logic.TaskRecurrence.WEEKLY
import org.junit.Assert.assertEquals
import org.junit.Test

class TaskRecurrenceTest {
    private fun today(y: Int, m: Int, d: Int, h: Int = 0, min: Int = 0) = local(y, m, d, h, min).toLocalDate()

    @Test
    fun dueDateReadAsLocalDate() {
        assertEquals("2026-04-01", nextDueDate("2026-03-01", MONTHLY, 1, today(2026, 3, 1, 9)))
        assertEquals("2026-10-01", nextDueDate("2026-09-30", DAILY, 1, today(2026, 9, 30, 23, 30)))
    }

    @Test
    fun checkedOnTime_oneIntervalLater() {
        assertEquals("2026-10-07", nextDueDate("2026-09-30", WEEKLY, 1, today(2026, 9, 30, 9)))
        assertEquals("2026-10-14", nextDueDate("2026-09-30", WEEKLY, 2, today(2026, 9, 30, 9)))
        assertEquals("cochée en avance", "2026-10-06", nextDueDate("2026-10-05", DAILY, 1, today(2026, 9, 30, 9)))
        assertEquals("sans échéance", "2026-10-07", nextDueDate(null, WEEKLY, 1, today(2026, 9, 30, 9)))
    }

    @Test
    fun overdue_advancesAtLeastToToday() {
        assertEquals("2026-10-06", nextDueDate("2026-09-01", WEEKLY, 1, today(2026, 9, 30, 9)))
        assertEquals("2026-09-30", nextDueDate("2026-09-28", DAILY, 1, today(2026, 9, 30, 9)))
        assertEquals("2026-10-15", nextDueDate("2026-06-15", MONTHLY, 1, today(2026, 9, 30, 9)))
    }

    @Test
    fun monthlyAnchorDayHolds() {
        assertEquals("2026-02-28", nextDueDate("2026-01-31", MONTHLY, 1, today(2026, 1, 31, 9)))
        assertEquals("rattrapage en une fois", "2026-03-31", nextDueDate("2026-01-31", MONTHLY, 1, today(2026, 3, 15, 9)))
        val anchor = monthlyAnchorDay("2026-02-28", 31)
        assertEquals(31, anchor)
        assertEquals("2026-03-31", nextDueDate("2026-02-28", MONTHLY, 1, today(2026, 2, 28, 9), anchor))
        assertEquals(
            "2026-04-30",
            nextDueDate("2026-03-31", MONTHLY, 1, today(2026, 3, 31, 9), monthlyAnchorDay("2026-03-31", 31)),
        )
        assertEquals("2026-03-31", nextDueDate("2026-01-31", MONTHLY, 2, today(2026, 1, 31, 9)))
    }

    @Test
    fun anchorDaySafeFallback_staleAnchorIgnored() {
        assertEquals("sans la colonne : le jour de l'échéance", 28, monthlyAnchorDay("2026-02-28", null))
        assertEquals("vraie tâche du 28", 28, monthlyAnchorDay("2026-02-28", 28))
        assertEquals("échéance changée depuis : ancre ignorée", 15, monthlyAnchorDay("2026-06-15", 31))
        assertEquals("30 juin = fin de mois, ancre 31 conservée", 31, monthlyAnchorDay("2026-06-30", 31))
        assertEquals(30, monthlyAnchorDay("2028-02-29", 30))
    }
}
