package io.karelisio.orbit.ui.calendar

import io.karelisio.orbit.data.model.OrbitTask
import io.karelisio.orbit.logic.FALLBACK_EVENT_COLOR
import io.karelisio.orbit.logic.OWNER_EVENT_COLOR
import io.karelisio.orbit.logic.PARTNER_EVENT_COLOR
import io.karelisio.orbit.ui.tasks.TaskRowUi
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarTaskDotsTest {
    private fun row(id: String, due: String?, assignedTo: String? = null, done: Boolean = false, checked: Boolean = done) =
        TaskRowUi(
            OrbitTask(id = id, title = id, assignedTo = assignedTo, dueDate = due, done = done, createdAt = "", updatedAt = ""),
            checked = checked
        )

    @Test
    fun `une pastille par tache non faite, a la couleur de la personne assignee`() {
        val rows = listOf(
            row("a", "2026-12-03", assignedTo = "owner"),
            row("b", "2026-12-03", assignedTo = "partner"),
            row("c", "2026-12-03"),
            row("d", "2026-12-04", assignedTo = "partner"),
            row("e", null, assignedTo = "owner"),
        )
        val dots = taskDotColorsByDay(rows, ownerId = "owner", partnerId = "partner")
        assertEquals(
            mapOf(
                LocalDate.of(2026, 12, 3) to listOf(OWNER_EVENT_COLOR, PARTNER_EVENT_COLOR, FALLBACK_EVENT_COLOR),
                LocalDate.of(2026, 12, 4) to listOf(PARTNER_EVENT_COLOR),
            ),
            dots
        )
    }

    @Test
    fun `tache cochee ou echeance illisible sans pastille, jour local inchange`() {
        val rows = listOf(
            row("a", "2026-12-31", checked = true),
            row("b", "31/12/2026"),
            row("c", "2027-01-01"),
        )
        // Jour du 1er janvier quel que soit le fuseau (pas de passage par un instant UTC).
        assertEquals(mapOf(LocalDate.of(2027, 1, 1) to listOf(FALLBACK_EVENT_COLOR)), taskDotColorsByDay(rows, null, null))
        val byDay = tasksByDueDay(rows)
        assertEquals(setOf(LocalDate.of(2026, 12, 31), LocalDate.of(2027, 1, 1)), byDay.keys)
        assertTrue(byDay.values.flatten().none { it.task.id == "b" })
    }
}
