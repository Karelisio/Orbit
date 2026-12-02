package io.karelisio.orbit.data

import io.karelisio.orbit.data.model.OrbitEventCategory
import io.karelisio.orbit.data.model.OrbitJournalEntry
import io.karelisio.orbit.data.model.OrbitTask
import io.karelisio.orbit.data.repo.TaskDraft
import io.karelisio.orbit.data.repo.canEditJournalEntry
import io.karelisio.orbit.data.repo.editedTask
import io.karelisio.orbit.data.repo.isDuplicateCategoryName
import io.karelisio.orbit.data.repo.toggledTask
import io.karelisio.orbit.logic.TaskRecurrence
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesTest {
    private val now = "2026-02-10T08:00:00.000Z"

    private fun task(
        dueDate: String? = null,
        recurrence: TaskRecurrence = TaskRecurrence.NONE,
        interval: Int = 1,
        recurrenceDay: Int? = null,
        done: Boolean = false
    ) = OrbitTask(
        id = "t1",
        coupleId = "h1",
        title = "Plantes",
        dueDate = dueDate,
        recurrence = recurrence.wire,
        recurrenceInterval = interval,
        recurrenceDay = recurrenceDay,
        done = done,
        doneAt = if (done) "2026-01-01T00:00:00.000Z" else null,
        createdAt = "2026-01-01T00:00:00.000Z",
        updatedAt = "2026-01-01T00:00:00.000Z"
    )

    @Test
    fun simpleTaskTogglesDoneAndDoneAt() {
        val checked = toggledTask(task(), now, LocalDate.of(2026, 2, 10))
        assertTrue(checked.done)
        assertEquals(now, checked.doneAt)
        assertEquals(now, checked.updatedAt)

        val unchecked = toggledTask(checked, "2026-02-11T08:00:00.000Z", LocalDate.of(2026, 2, 11))
        assertFalse(unchecked.done)
        assertNull(unchecked.doneAt)
    }

    @Test
    fun recurringTaskAdvancesInsteadOfBeingDone() {
        val weekly = task(dueDate = "2026-02-03", recurrence = TaskRecurrence.WEEKLY)
        val next = toggledTask(weekly, now, LocalDate.of(2026, 2, 10))
        assertFalse(next.done)
        assertNull(next.doneAt)
        assertEquals("2026-02-10", next.dueDate)
        assertNull(next.recurrenceDay)
        assertEquals(now, next.updatedAt)
    }

    @Test
    fun monthlyTaskKeepsItsAnchorDayAcrossShortMonths() {
        val jan31 = task(dueDate = "2026-01-31", recurrence = TaskRecurrence.MONTHLY)
        val feb = toggledTask(jan31, now, LocalDate.of(2026, 1, 31))
        assertEquals("2026-02-28", feb.dueDate)
        assertEquals(31, feb.recurrenceDay)

        val mar = toggledTask(feb, now, LocalDate.of(2026, 2, 28))
        assertEquals("2026-03-31", mar.dueDate)
        assertEquals(31, mar.recurrenceDay)
    }

    @Test
    fun recurringTaskWithoutDueDateStartsFromToday() {
        val daily = task(recurrence = TaskRecurrence.DAILY, interval = 2)
        assertEquals("2026-02-12", toggledTask(daily, now, LocalDate.of(2026, 2, 10)).dueDate)
    }

    @Test
    fun editingDueDateOrRecurrenceResetsTheAnchor() {
        val anchored = task(dueDate = "2026-02-28", recurrence = TaskRecurrence.MONTHLY, recurrenceDay = 31)
        val same = TaskDraft("Arroser", null, "2026-02-28", TaskRecurrence.MONTHLY, 1)

        val renamed = editedTask(anchored, same, now)
        assertEquals("Arroser", renamed.title)
        assertEquals(31, renamed.recurrenceDay)

        assertNull(editedTask(anchored, same.copy(dueDate = "2026-03-15"), now).recurrenceDay)
        assertNull(editedTask(anchored, same.copy(recurrence = TaskRecurrence.WEEKLY), now).recurrenceDay)
    }

    @Test
    fun categoryNamesAreUniqueIgnoringCase() {
        fun cat(name: String, deleted: String? = null) = OrbitEventCategory(
            id = name, name = name, color = "#6750a4",
            createdAt = now, updatedAt = now, deletedAt = deleted
        )
        val existing = listOf(cat("Sortie"), cat("Voyage", deleted = now))
        assertTrue(isDuplicateCategoryName("sortie", existing))
        assertTrue(isDuplicateCategoryName("  SORTIE ", existing))
        assertFalse(isDuplicateCategoryName("Voyage", existing))
        assertFalse(isDuplicateCategoryName("Sport", existing))
    }

    @Test
    fun onlyTheAuthorEditsAJournalEntry() {
        val entry = OrbitJournalEntry(id = "j1", authorId = "m1", content = "Coucou", createdAt = now, updatedAt = now)
        assertTrue(canEditJournalEntry(entry, "m1"))
        assertFalse(canEditJournalEntry(entry, "m2"))
        assertFalse(canEditJournalEntry(entry, null))
        assertFalse(canEditJournalEntry(entry.copy(authorId = null), "m1"))
    }
}
