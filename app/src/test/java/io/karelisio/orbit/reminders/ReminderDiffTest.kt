package io.karelisio.orbit.reminders

import io.karelisio.orbit.logic.PlannedReminder
import io.karelisio.orbit.logic.ReminderPlan
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderDiffTest {
    private fun reminder(id: Int, at: Long = 1_000L * id, body: String = "Dentiste — dans 15 min") =
        PlannedReminder(id, Instant.ofEpochMilli(at), "Orbit", body, "evt-$id", Instant.ofEpochMilli(at + 900_000))

    @Test
    fun firstPassSchedulesEverything() {
        val plan = ReminderPlan(listOf(reminder(1), reminder(2)), emptySet())
        val changes = diffReminders(emptySet(), plan, full = false)
        assertEquals(listOf(1, 2), changes.toSchedule.map { it.id })
        assertTrue(changes.toCancel.isEmpty())
        assertEquals(setOf(reminderEntry(reminder(1)), reminderEntry(reminder(2))), changes.remembered)
    }

    @Test
    fun onlyMissingOrChangedAreRescheduled() {
        val remembered = setOf(reminderEntry(reminder(1)), reminderEntry(reminder(2)), reminderEntry(reminder(3)))
        val renamed = reminder(2, body = "Dentiste (Paris) — dans 15 min")
        val plan = ReminderPlan(listOf(reminder(1), renamed, reminder(4)), emptySet())
        val changes = diffReminders(remembered, plan, full = false)
        assertEquals(listOf(2, 4), changes.toSchedule.map { it.id })
        assertEquals(setOf(3), changes.toCancel)
        assertEquals(setOf(reminderEntry(reminder(1)), reminderEntry(renamed), reminderEntry(reminder(4))), changes.remembered)
    }

    @Test
    fun fullPassReschedulesAll() {
        val remembered = setOf(reminderEntry(reminder(1)))
        val plan = ReminderPlan(listOf(reminder(1), reminder(2)), emptySet())
        assertEquals(listOf(1, 2), diffReminders(remembered, plan, full = true).toSchedule.map { it.id })
    }

    @Test
    fun imminentRemindersAreNeverCancelled() {
        val remembered = setOf(reminderEntry(reminder(7)), reminderEntry(reminder(8)), "illisible")
        val plan = ReminderPlan(emptyList(), imminentIds = setOf(7))
        val changes = diffReminders(remembered, plan, full = false)
        assertEquals(setOf(8), changes.toCancel)
        assertTrue(changes.toSchedule.isEmpty())
        assertEquals(setOf(reminderEntry(reminder(7))), changes.remembered)
    }

    @Test
    fun entryIdIsReadBack() {
        assertEquals(123, reminderEntryId(reminderEntry(reminder(123))))
        assertEquals(null, reminderEntryId("x|1|2"))
    }
}
