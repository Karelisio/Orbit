package io.karelisio.orbit.logic

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationsTest {
    @Test
    fun idMatchesOriginalHash() {
        // Valeurs calculées avec la fonction TypeScript d'origine.
        assertEquals(573637654, reminderNotificationId("evt-1", 15, Instant.parse("2026-09-30T07:00:00Z")))
        assertEquals(
            673759516,
            reminderNotificationId("3f2b8c1e-0000-4000-8000-000000000abc", 1440, Instant.parse("2027-02-28T08:00:00.000Z")),
        )
        assertEquals(1244818330, reminderNotificationId("é🎂", 5, Instant.parse("2026-01-01T00:00:00Z")))
    }

    @Test
    fun relativeLabels() {
        assertEquals("dans 5 min", reminderRelativeLabel(5))
        assertEquals("dans 1 h", reminderRelativeLabel(60))
        assertEquals("dans 2 h", reminderRelativeLabel(90))
        assertEquals("demain", reminderRelativeLabel(24 * 60))
        assertEquals("dans 3 jours", reminderRelativeLabel(3 * 24 * 60))
        assertEquals("dans 7 jours", reminderRelativeLabel(7 * 24 * 60))
    }

    @Test
    fun planSkipsImminentAndTooFar_sortsByTime() {
        val now = local(2026, 9, 29, 11, 0)
        val dentist = ReminderEvent("d", "Dentiste", EventTiming(iso(2026, 9, 30, 10, 0)), listOf(24 * 60, 15, 23 * 60 + 1))
        val far = ReminderEvent("f", "Loin", EventTiming(iso(2027, 12, 1, 10, 0)), listOf(15))
        val none = ReminderEvent("n", "Sans rappel", EventTiming(iso(2026, 9, 30, 10, 0)), emptyList())
        val plan = planReminders(listOf(far, dentist, none), now)

        assertEquals(listOf(iso(2026, 9, 30, 9, 45)), plan.reminders.map { it.triggerAt })
        val reminder = plan.reminders.single()
        assertEquals("Orbit", reminder.title)
        assertEquals("Dentiste — dans 15 min", reminder.body)
        assertEquals("d", reminder.eventId)
        assertEquals(reminderNotificationId("d", 15, iso(2026, 9, 30, 10, 0)), reminder.id)
        // 1 jour avant = 10:00 la veille, 23 h 01 avant = 10:59 : déjà passé ou à moins de 5 s, gardés.
        assertEquals(
            setOf(reminderNotificationId("d", 24 * 60, iso(2026, 9, 30, 10, 0)), reminderNotificationId("d", 23 * 60 + 1, iso(2026, 9, 30, 10, 0))),
            plan.imminentIds,
        )
    }

    @Test
    fun yearlyEventTargetsNextStart() {
        val birthday = ReminderEvent("b", "Anniv", EventTiming(iso(1990, 9, 30), allDay = true, recurrence = EventRecurrence.YEARLY), listOf(60))
        val plan = planReminders(listOf(birthday), local(2026, 9, 30, 15))
        assertEquals(listOf(iso(2027, 9, 30, 8, 0)), plan.reminders.map { it.triggerAt })
        assertEquals(reminderNotificationId("b", 60, iso(2027, 9, 30)), plan.reminders.single().id)
    }

    @Test
    fun atMost400Kept_closestFirst() {
        val now = local(2026, 1, 1, 12)
        val events = (0 until 450).map { i ->
            ReminderEvent("e$i", "E$i", EventTiming(now.plusHours(1L + i).toInstant()), listOf(5))
        }
        val plan = planReminders(events, now)
        assertEquals(MAX_SCHEDULED_REMINDERS, plan.reminders.size)
        assertEquals(plan.reminders.sortedBy { it.triggerAt }, plan.reminders)
        assertTrue(plan.reminders.none { it.eventId == "e449" }) // les plus lointains écartés
        assertEquals("e0", plan.reminders.first().eventId)
        assertEquals("e399", plan.reminders.last().eventId)
    }
}
