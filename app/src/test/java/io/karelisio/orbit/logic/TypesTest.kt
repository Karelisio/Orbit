package io.karelisio.orbit.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TypesTest {
    // reminderLabel

    @Test
    fun presetsUnchanged() {
        assertEquals("15 min avant", reminderLabel(15))
        assertEquals("1 jour avant", reminderLabel(24 * 60))
    }

    @Test
    fun customRemindersReadable() {
        assertEquals("3 jours avant", reminderLabel(3 * 24 * 60))
        assertEquals("2 semaines avant", reminderLabel(2 * 7 * 24 * 60))
        assertEquals("3 h avant", reminderLabel(3 * 60))
        assertEquals("7 min avant", reminderLabel(7))
    }

    // Événements récurrents

    private val birthday = EventTiming(iso(2019, 9, 8), recurrence = EventRecurrence.YEARLY)
    private val oneOff = EventTiming(iso(2026, 9, 25), recurrence = EventRecurrence.NONE)

    @Test
    fun pastBirthdayPointsToThisYear() {
        val next = nextEventOccurrence(birthday, local(2026, 3, 1, 12))
        assertEquals(2026, next.year)
        assertEquals(9, next.monthValue) // septembre
    }

    @Test
    fun thisYearsOccurrencePast_nextYear() {
        assertEquals(2027, nextEventOccurrence(birthday, local(2026, 10, 1, 12)).year)
    }

    @Test
    fun oneOffKeepsItsDate() {
        assertEquals(oneOff.startsAt, nextEventOccurrence(oneOff, local(2026, 1, 1)).toInstant())
    }

    @Test
    fun birthdayFallsOnTheRightDayAnyYear() {
        assertTrue(eventOccursOnDay(birthday, day(2030, 9, 8)))
        assertFalse(eventOccursOnDay(birthday, day(2030, 9, 9)))
    }

    @Test
    fun oneOffOnlyItsYear() {
        assertTrue(eventOccursOnDay(oneOff, day(2026, 9, 25)))
        assertFalse(eventOccursOnDay(oneOff, day(2027, 9, 25)))
    }

    // Journées entières, anniversaires, 29 février (heure locale)

    private val allDayToday = EventTiming(iso(2026, 9, 30), allDay = true)
    private val birthdayAllDay = EventTiming(iso(1990, 9, 30), allDay = true, recurrence = EventRecurrence.YEARLY)
    private val dentist = EventTiming(iso(2026, 9, 30, 9, 0), allDay = false)

    @Test
    fun allDayStaysUpcomingUntilEvening() {
        val at15h = local(2026, 9, 30, 15)
        assertTrue(isOccurrenceUpcoming(true, nextEventOccurrence(allDayToday, at15h), at15h))
        val at2359 = local(2026, 9, 30, 23, 59)
        assertTrue(isOccurrenceUpcoming(true, nextEventOccurrence(allDayToday, at2359), at2359))
        val tomorrow = local(2026, 10, 1, 0, 1)
        assertFalse(isOccurrenceUpcoming(true, nextEventOccurrence(allDayToday, tomorrow), tomorrow))
    }

    @Test
    fun timedEventNotUpcomingOnceStarted() {
        val at10h = local(2026, 9, 30, 10)
        assertFalse(isOccurrenceUpcoming(false, nextEventOccurrence(dentist, at10h), at10h))
        val at8h = local(2026, 9, 30, 8)
        assertTrue(isOccurrenceUpcoming(false, nextEventOccurrence(dentist, at8h), at8h))
    }

    @Test
    fun allDayBirthdayIsTodayAllDay() {
        assertEquals("2026-09-30", nextEventOccurrence(birthdayAllDay, local(2026, 9, 30, 15)).fmt("yyyy-MM-dd"))
        assertEquals("2027-09-30", nextEventOccurrence(birthdayAllDay, local(2026, 10, 1, 0, 1)).fmt("yyyy-MM-dd"))
    }

    @Test
    fun remindersTargetOccurrenceNotYetStarted() {
        assertEquals("2026-09-30 09:00", nextEventStart(birthdayAllDay, local(2026, 9, 30, 8)).fmt("yyyy-MM-dd HH:mm"))
        assertEquals("2027-09-30 09:00", nextEventStart(birthdayAllDay, local(2026, 9, 30, 15)).fmt("yyyy-MM-dd HH:mm"))
        assertEquals(iso(2026, 9, 30, 9, 0), nextEventStart(dentist, local(2026, 9, 30, 15)).toInstant())
    }

    @Test
    fun feb29FallsOnFeb28InNonLeapYears() {
        val leapBirthday = EventTiming(iso(2024, 2, 29), allDay = true, recurrence = EventRecurrence.YEARLY)
        assertEquals("2027-02-28", nextEventOccurrence(leapBirthday, local(2027, 1, 10)).fmt("yyyy-MM-dd"))
        assertEquals("2027-02-28", nextEventStart(leapBirthday, local(2027, 1, 10)).fmt("yyyy-MM-dd"))
        assertTrue(eventOccursOnDay(leapBirthday, day(2027, 2, 28)))
        assertFalse(eventOccursOnDay(leapBirthday, day(2027, 3, 1)))
        assertTrue(eventOccursOnDay(leapBirthday, day(2028, 2, 29)))
        assertFalse(eventOccursOnDay(leapBirthday, day(2028, 2, 28)))
        assertEquals("2028-02-29", nextEventOccurrence(leapBirthday, local(2027, 3, 1)).fmt("yyyy-MM-dd"))
    }

    @Test
    fun neverAYearlyOccurrenceBeforeOrigin() {
        val future = EventTiming(iso(2027, 3, 10), allDay = false, recurrence = EventRecurrence.YEARLY)
        assertEquals("2027-03-10", nextEventOccurrence(future, local(2026, 1, 1)).fmt("yyyy-MM-dd"))
        assertEquals("2027-03-10", nextEventStart(future, local(2026, 9, 30)).fmt("yyyy-MM-dd"))
        assertFalse(eventOccursOnDay(future, day(2026, 3, 10)))
        assertTrue(eventOccursOnDay(future, day(2027, 3, 10)))
        assertTrue(eventOccursOnDay(future, day(2029, 3, 10)))
    }

    @Test
    fun birthdayKeepsLocalTimeAcrossDst() {
        val winter = EventTiming(iso(2020, 1, 15, 9, 30), allDay = false, recurrence = EventRecurrence.YEARLY)
        assertEquals("2027-01-15 09:30", nextEventOccurrence(winter, local(2026, 7, 1)).fmt("yyyy-MM-dd HH:mm"))
    }

    // Récurrence des tâches : libellés

    @Test
    fun taskRecurrenceLabels() {
        assertEquals("Ne se répète pas", taskRecurrenceLabel(TaskRecurrence.NONE, 1))
        assertEquals("Tous les jours", taskRecurrenceLabel(TaskRecurrence.DAILY, 1))
        assertEquals("Toutes les 2 semaines", taskRecurrenceLabel(TaskRecurrence.WEEKLY, 2))
        assertEquals("Tous les 3 mois", taskRecurrenceLabel(TaskRecurrence.MONTHLY, 3))
    }

    // Ajouts (non présents dans le smoke-test)

    @Test
    fun displayColorByRoleThenCategory() {
        assertEquals(OWNER_EVENT_COLOR, eventDisplayColor("o", "#b3261e", "o", "p"))
        assertEquals(PARTNER_EVENT_COLOR, eventDisplayColor("p", "#b3261e", "o", "p"))
        assertEquals("#b3261e", eventDisplayColor(null, "#b3261e", "o", null))
        assertEquals(FALLBACK_EVENT_COLOR, eventDisplayColor(null, null, null, null))
        assertEquals("#b3261e", eventDisplayColor("o", "#b3261e", null, null))
    }

    @Test
    fun wireValues() {
        assertEquals(EventRecurrence.YEARLY, EventRecurrence.fromWire("yearly"))
        assertEquals(EventRecurrence.NONE, EventRecurrence.fromWire(null))
        assertEquals(TaskRecurrence.MONTHLY, TaskRecurrence.fromWire("monthly"))
        assertEquals(TaskRecurrence.NONE, TaskRecurrence.fromWire("???"))
    }
}
