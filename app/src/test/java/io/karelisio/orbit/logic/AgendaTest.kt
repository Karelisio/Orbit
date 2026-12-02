package io.karelisio.orbit.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgendaTest {
    private data class Item(val name: String, val timing: EventTiming?)

    @Test
    fun allDayEventStaysUpcomingUntilEvening() {
        val now = local(2026, 12, 2, 20, 0)
        val items = listOf(
            Item("passé", EventTiming(iso(2026, 12, 2, 9))),
            Item("journée", EventTiming(iso(2026, 12, 2, 9), allDay = true)),
            Item("demain", EventTiming(iso(2026, 12, 3, 10))),
        )
        val result = upcomingOccurrences(items, Item::timing, now)
        assertEquals(listOf("journée", "demain"), result.map { it.item.name })
    }

    @Test
    fun yearlyEventCountsEveryYearAndResultIsSortedAndLimited() {
        val now = local(2026, 12, 2, 12, 0)
        val items = listOf(
            Item("loin", EventTiming(iso(2027, 6, 1, 9))),
            Item("anniv", EventTiming(iso(1990, 12, 5, 9), allDay = true, recurrence = EventRecurrence.YEARLY)),
            Item("illisible", null),
            Item("bientôt", EventTiming(iso(2026, 12, 4, 9))),
            Item("ensuite", EventTiming(iso(2026, 12, 20, 9))),
        )
        val result = upcomingOccurrences(items, Item::timing, now)
        assertEquals(listOf("bientôt", "anniv", "ensuite"), result.map { it.item.name })
        assertEquals(day(2026, 12, 5), result[1].occursAt.toLocalDate())
    }

    @Test
    fun countdownUsesCalendarDays() {
        val now = local(2026, 12, 2, 23, 30)
        assertEquals("aujourd’hui", countdownLabel(local(2026, 12, 2, 23, 45), now))
        assertEquals("demain", countdownLabel(local(2026, 12, 3, 0, 10), now))
        assertEquals("dans 3 j", countdownLabel(local(2026, 12, 5, 8, 0), now))
    }

    @Test
    fun timeRangeLabels() {
        assertEquals("Toute la journée", eventTimeRange(iso(2026, 12, 2, 9), null, allDay = true))
        assertEquals("10:00", eventTimeRange(iso(2026, 12, 2, 10), null, allDay = false))
        assertEquals("10:00 – 11:30", eventTimeRange(iso(2026, 12, 2, 10), iso(2026, 12, 2, 11, 30), allDay = false))
    }

    @Test
    fun cycleLabels() {
        fun status(phase: CyclePhase, days: Int?, cycleDay: Int? = 10) = CycleStatus(true, phase, days, null, cycleDay)
        assertEquals("Jour 2 des règles", cycleDetailLabel(status(CyclePhase.REGLES, 26, 2)))
        assertEquals("Prévues hier", cycleDetailLabel(status(CyclePhase.RETARD, -1)))
        assertEquals("Prévues il y a 4 j", cycleDetailLabel(status(CyclePhase.RETARD, -4)))
        assertEquals("Prochaines règles dans 12 j", cycleDetailLabel(status(CyclePhase.NORMAL, 12)))
        assertEquals("Règles prévues aujourd’hui", cycleDetailLabel(status(CyclePhase.NORMAL, 0)))
        assertEquals("Prochaines règles : inconnu", cycleDetailLabel(status(CyclePhase.NORMAL, null)))
        assertTrue(CyclePhase.entries.all { cyclePhaseLabel(it).isNotBlank() })
        assertEquals("Période fertile", cyclePhaseLabel(CyclePhase.FERTILE))
    }
}
