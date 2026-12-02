package io.karelisio.orbit.ui

import io.karelisio.orbit.data.model.OrbitTask
import io.karelisio.orbit.data.repo.editedTask
import io.karelisio.orbit.logic.TaskRecurrence
import io.karelisio.orbit.logic.day
import io.karelisio.orbit.ui.tasks.TaskForm
import io.karelisio.orbit.ui.tasks.assigneeLabel
import io.karelisio.orbit.ui.tasks.isOverdue
import io.karelisio.orbit.ui.tasks.splitTasks
import io.karelisio.orbit.ui.tasks.taskDetailLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskFormTest {
    private fun task(
        id: String,
        due: String? = null,
        done: Boolean = false,
        createdAt: String = "2026-11-01T10:00:00.000Z",
        recurrence: String = "none",
        interval: Int = 1,
        notes: String? = null,
    ) = OrbitTask(
        id = id, title = "Tâche $id", notes = notes, dueDate = due, done = done, recurrence = recurrence,
        recurrenceInterval = interval, createdAt = createdAt, updatedAt = createdAt
    )

    private val today = day(2026, 12, 2)

    @Test
    fun titleIsRequiredAndTrimmed() {
        assertEquals(TaskForm.MISSING_TITLE, TaskForm(title = "  ").toDraft().exceptionOrNull()?.message)
        val draft = TaskForm(title = "  Courses ", notes = "  lait  ", dueDate = day(2026, 12, 24)).toDraft().getOrThrow()
        assertEquals("Courses", draft.title)
        assertEquals("lait", draft.notes)
        assertEquals("2026-12-24", draft.dueDate)
        assertNull(TaskForm(title = "x", notes = "   ").toDraft().getOrThrow().notes)
    }

    @Test
    fun intervalOnlyCountsForRecurringTasks() {
        assertEquals(1, TaskForm(title = "x", interval = 5).toDraft().getOrThrow().recurrenceInterval)
        val weekly = TaskForm(title = "x", recurrence = TaskRecurrence.WEEKLY, interval = 3).toDraft().getOrThrow()
        assertEquals(3, weekly.recurrenceInterval)
        assertEquals("Toutes les 3 semaines", TaskForm(recurrence = TaskRecurrence.WEEKLY, interval = 3).recurrenceLabel)
    }

    @Test
    fun intervalInputKeepsDigitsBetweenOneAndNinetyNine() {
        val form = TaskForm()
        assertEquals(12, form.withIntervalText("1a2").interval)
        assertEquals(1, form.withIntervalText("").interval)
        assertEquals(1, form.withIntervalText("0").interval)
        assertEquals(99, form.withIntervalText("250").interval)
    }

    @Test
    fun formReadsAnExistingTask() {
        val form = TaskForm.fromTask(task("a", due = "2026-12-05", recurrence = "monthly", interval = 2, notes = "n"))
        assertEquals(day(2026, 12, 5), form.dueDate)
        assertEquals(TaskRecurrence.MONTHLY, form.recurrence)
        assertEquals(2, form.interval)
        assertEquals("n", form.notes)
        assertNull(TaskForm.fromTask(task("b", due = "pas une date")).dueDate)
    }

    @Test
    fun editingKeepsOrClearsNotes() {
        val original = task("a", notes = "ancienne")
        val edited = editedTask(original, TaskForm.fromTask(original).copy(notes = "nouvelle").toDraft().getOrThrow(), "now")
        assertEquals("nouvelle", edited.notes)
        val cleared = editedTask(original, TaskForm.fromTask(original).copy(notes = "").toDraft().getOrThrow(), "now")
        assertNull(cleared.notes)
    }

    @Test
    fun listIsPendingByDueDateThenNewestThenDone() {
        val tasks = listOf(
            task("done", due = "2026-01-01", done = true),
            task("noDueOld", createdAt = "2026-10-01T00:00:00.000Z"),
            task("late", due = "2026-12-10"),
            task("noDueNew", createdAt = "2026-11-20T00:00:00.000Z"),
            task("soon", due = "2026-12-03"),
            task("doneNoDue", done = true),
        )
        val lists = splitTasks(tasks)
        assertEquals(listOf("soon", "late", "noDueNew", "noDueOld"), lists.pending.map { it.id })
        assertEquals(listOf("done", "doneNoDue"), lists.done.map { it.id })
    }

    @Test
    fun overdueMeansDueBeforeTodayAndNotDone() {
        assertTrue(isOverdue(task("a", due = "2026-12-01"), today))
        assertFalse(isOverdue(task("b", due = "2026-12-02"), today))
        assertFalse(isOverdue(task("c", due = "2026-11-01", done = true), today))
        assertFalse(isOverdue(task("d"), today))
    }

    @Test
    fun detailLabelShowsLatenessDateAndRecurrence() {
        assertNull(taskDetailLabel(task("a"), today))
        assertEquals("24 déc.", taskDetailLabel(task("b", due = "2026-12-24"), today))
        assertEquals("En retard · 1 déc.", taskDetailLabel(task("c", due = "2026-12-01"), today))
        assertEquals(
            "🔁 5 déc. · Tous les 2 jours",
            taskDetailLabel(task("d", due = "2026-12-05", recurrence = "daily", interval = 2), today)
        )
        assertEquals("🔁 Tous les mois", taskDetailLabel(task("e", recurrence = "monthly"), today))
    }

    @Test
    fun assigneeIsMeOrPartnerOrTogether() {
        assertNull(assigneeLabel(null, "me"))
        assertEquals("Moi", assigneeLabel("me", "me"))
        assertEquals("Partenaire", assigneeLabel("other", "me"))
    }
}
