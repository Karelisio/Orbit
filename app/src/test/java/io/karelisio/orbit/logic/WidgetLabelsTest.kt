package io.karelisio.orbit.logic

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetLabelsTest {
    @Test
    fun nextEventTodayTomorrowInNDaysDate() {
        val now = local(2026, 9, 29, 11, 0) // mardi 11:00
        assertEquals("Aujourd'hui à 18:30", eventTimeLabel(local(2026, 9, 29, 18, 30), false, now))
        assertEquals("Demain à 10:00", eventTimeLabel(local(2026, 9, 30, 10, 0), false, now))
        assertEquals("Demain", eventTimeLabel(local(2026, 9, 30, 9, 0), true, now))
        assertEquals("Dans 3 j", eventTimeLabel(local(2026, 10, 2, 9, 0), true, now))
        assertEquals("12 oct. à 20:15", eventTimeLabel(local(2026, 10, 12, 20, 15), false, now))
    }

    @Test
    fun labelFollowsCurrentTime() {
        val dentist = local(2026, 9, 30, 10, 0)
        assertEquals("Demain à 10:00", eventTimeLabel(dentist, false, local(2026, 9, 29, 11, 0)))
        assertEquals("Aujourd'hui à 10:00", eventTimeLabel(dentist, false, local(2026, 9, 30, 8, 0)))
    }

    @Test
    fun lastJournalNote() {
        val now = local(2026, 9, 30, 9, 0)
        assertEquals("Aujourd'hui", journalTimeLabel(local(2026, 9, 30, 0, 5), now))
        assertEquals("Hier", journalTimeLabel(local(2026, 9, 29, 23, 50), now))
        assertEquals("Il y a 4 j", journalTimeLabel(local(2026, 9, 26, 12, 0), now))
        assertEquals("5 févr.", journalTimeLabel(local(2026, 2, 5, 12, 0), now))
    }

    @Test
    fun frenchMonthAbbreviationsLikeDateFns() {
        val expected = listOf(
            "5 janv.", "5 févr.", "5 mars", "5 avr.", "5 mai", "5 juin",
            "5 juil.", "5 août", "5 sept.", "5 oct.", "5 nov.", "5 déc.",
        )
        val now = local(2027, 12, 31, 12, 0)
        assertEquals(expected, (1..12).map { journalTimeLabel(local(2026, it, 5, 12, 0), now) })
    }
}
