package io.karelisio.orbit.ui.tasks

import io.karelisio.orbit.data.model.OrbitTask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Règles de la tâche cochée : coche affichée, repli, place gardée. */
class TaskSettleTest {
    private fun task(id: String, done: Boolean = false, recurrence: String = "none", due: String? = null) = OrbitTask(
        id = id, title = "Tâche $id", dueDate = due, done = done, recurrence = recurrence,
        createdAt = "2026-11-01T10:00:00.000Z", updatedAt = "2026-11-01T10:00:00.000Z"
    )

    @Test
    fun checkingAPlainTaskShowsTheCheckAndCollapses() {
        val held = holdOnToggle(emptyMap(), task("a"))
        val hold = held.getValue("a")
        assertTrue(hold.checked)
        assertFalse(hold.leaving)
        assertTrue(collapsesOnToggle(hold))
    }

    @Test
    fun uncheckingADoneTaskCollapsesToo() {
        val hold = holdOnToggle(emptyMap(), task("a", done = true)).getValue("a")
        assertFalse(hold.checked)
        assertTrue(collapsesOnToggle(hold))
    }

    @Test
    fun recurringTaskShowsTheCheckButStaysInPlace() {
        val hold = holdOnToggle(emptyMap(), task("r", recurrence = "weekly", due = "2026-12-01")).getValue("r")
        assertTrue(hold.checked)
        assertFalse(collapsesOnToggle(hold))
    }

    @Test
    fun quickSecondTapRevertsTheCheckAndCancelsTheCollapse() {
        val original = task("a")
        val first = holdOnToggle(emptyMap(), original)
        val leaving = first + ("a" to first.getValue("a").copy(leaving = true))
        val second = holdOnToggle(leaving, original.copy(done = true))
        val hold = second.getValue("a")
        assertFalse(hold.checked)
        assertFalse(hold.leaving)
        assertEquals(original, hold.snapshot)
        assertFalse(collapsesOnToggle(hold))
    }

    @Test
    fun heldTaskKeepsItsSnapshotAndPlace() {
        val before = task("r", recurrence = "daily", due = "2026-12-01")
        val held = holdOnToggle(emptyMap(), before)
        // Écrit en base : prochaine échéance.
        val written = listOf(task("x", due = "2026-12-02"), before.copy(dueDate = "2026-12-03"))
        val shown = applyHolds(written, held)
        assertEquals("2026-12-01", shown.single { it.id == "r" }.dueDate)
        assertEquals(listOf("r", "x"), splitTasks(shown).pending.map { it.id })
        assertTrue(displayedChecked(before, held))
        assertFalse(displayedChecked(task("x"), held))
    }

    @Test
    fun checkedTaskStaysInPendingUntilReleased() {
        val a = task("a", due = "2026-12-01")
        val held = holdOnToggle(emptyMap(), a)
        val written = listOf(a.copy(done = true), task("b", due = "2026-12-05"))
        assertEquals(listOf("a", "b"), splitTasks(applyHolds(written, held)).pending.map { it.id })
        // Relâchée : elle passe dans « Terminées ».
        val released = splitTasks(applyHolds(written, emptyMap()))
        assertEquals(listOf("b"), released.pending.map { it.id })
        assertEquals(listOf("a"), released.done.map { it.id })
    }

    @Test
    fun shortListsKeepTheHeldRowWithItsCheckAndCollapse() {
        val a = task("a")
        val held = holdOnToggle(emptyMap(), a).mapValues { it.value.copy(leaving = true) }
        val rows = pendingTaskRows(listOf(a.copy(done = true), task("b")), held)
        assertEquals(listOf("a", "b"), rows.map { it.task.id })
        assertTrue(rows[0].checked && rows[0].leaving)
        assertFalse(rows[1].checked || rows[1].leaving)
        assertEquals(listOf("b"), pendingTaskRows(listOf(a.copy(done = true), task("b")), emptyMap()).map { it.task.id })
    }

    @Test
    fun deletedTaskIsNotResurrectedByItsHold() {
        val held = holdOnToggle(emptyMap(), task("a"))
        assertTrue(applyHolds(listOf(task("b")), held).none { it.id == "a" })
    }
}
