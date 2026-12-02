package io.karelisio.orbit.ui

import io.karelisio.orbit.data.model.OrbitEvent
import io.karelisio.orbit.logic.EventRecurrence
import io.karelisio.orbit.logic.day
import io.karelisio.orbit.logic.iso
import io.karelisio.orbit.logic.parseTimestamp
import io.karelisio.orbit.ui.calendar.BIRTHDAY_CATEGORY
import io.karelisio.orbit.ui.calendar.EventForm
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EventFormTest {
    private val form = EventForm.newOn(day(2026, 12, 2))

    @Test
    fun newFormStartsAtNineLocal() {
        assertEquals(LocalTime.of(9, 0), form.start.toLocalTime())
        assertFalse(form.yearly)
    }

    @Test
    fun birthdayChecksYearly() {
        assertTrue(form.selectCategory(BIRTHDAY_CATEGORY).yearly)
        // Revenir à une autre catégorie ne décoche pas.
        assertTrue(form.selectCategory(BIRTHDAY_CATEGORY).selectCategory("Sortie").yearly)
        assertFalse(form.selectCategory("Sortie").yearly)
    }

    @Test
    fun endDefaultsToOneHourAfterStart() {
        val withEnd = form.withHasEnd(true)
        assertEquals(form.start.plusHours(1), withEnd.end)
        assertEquals(withEnd.end, withEnd.withHasEnd(false).withHasEnd(true).end)
    }

    @Test
    fun reminders() {
        val f = form.toggleReminder(15).addReminder(4320).addReminder(4320).addReminder(60)
        assertEquals(listOf(15, 60, 4320), f.reminders)
        assertEquals(listOf(60, 4320), f.toggleReminder(15).reminders)
    }

    @Test
    fun validation() {
        assertEquals(EventForm.MISSING_FIELDS, form.toDraft({ null }).exceptionOrNull()?.message)
        val titled = form.copy(title = "  Ciné ")
        val badEnd = titled.withHasEnd(true).let { it.copy(end = it.start) }
        assertEquals(EventForm.END_BEFORE_START, badEnd.toDraft({ null }).exceptionOrNull()?.message)
        // Fin ignorée si l'option est décochée.
        assertTrue(badEnd.copy(hasEnd = false).toDraft({ null }).isSuccess)
    }

    @Test
    fun draftConvertsLocalTimesToUtcAndKeepsFields() {
        val draft = form.copy(title = " Ciné ", location = " ", description = "Avec pop-corn")
            .selectCategory(BIRTHDAY_CATEGORY)
            .withHasEnd(true)
            .toggleReminder(30)
            .toDraft({ if (it == BIRTHDAY_CATEGORY) "#b3261e" else null })
            .getOrThrow()
        assertEquals("Ciné", draft.title)
        assertNull(draft.location)
        assertEquals("Avec pop-corn", draft.description)
        assertEquals("#b3261e", draft.color)
        assertEquals(EventRecurrence.YEARLY, draft.recurrence)
        assertEquals(iso(2026, 12, 2, 9), parseTimestamp(draft.startsAt))
        assertEquals(iso(2026, 12, 2, 10), parseTimestamp(draft.endsAt))
        assertEquals(listOf(30), draft.reminderMinutesBefore)
    }

    @Test
    fun editRoundTrip() {
        val event = OrbitEvent(
            id = "e1", title = "Dentiste", category = "Autre",
            startsAt = "2026-12-02T09:30:00.000Z", endsAt = null, allDay = false,
            reminderMinutesBefore = listOf(60), assignedTo = "m1", recurrence = "none",
            createdAt = "2026-01-01T00:00:00.000Z", updatedAt = "2026-01-01T00:00:00.000Z"
        )
        val edit = EventForm.fromEvent(event)
        assertFalse(edit.hasEnd)
        assertEquals("m1", edit.assignedTo)
        val draft = edit.toDraft({ null }).getOrThrow()
        assertEquals(parseTimestamp(event.startsAt), parseTimestamp(draft.startsAt))
        assertEquals(listOf(60), draft.reminderMinutesBefore)
    }
}
