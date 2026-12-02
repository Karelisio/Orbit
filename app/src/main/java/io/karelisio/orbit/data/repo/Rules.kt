package io.karelisio.orbit.data.repo

import io.karelisio.orbit.data.model.OrbitEventCategory
import io.karelisio.orbit.data.model.OrbitJournalEntry
import io.karelisio.orbit.data.model.OrbitTask
import io.karelisio.orbit.data.model.recurrenceKind
import io.karelisio.orbit.logic.TaskRecurrence
import io.karelisio.orbit.logic.monthlyAnchorDay
import io.karelisio.orbit.logic.nextDueDate
import java.time.LocalDate
import java.util.Locale

// Règles d’écriture pures (testées sans Android), reprises des hooks de l’appli web (src/hooks).

/** Champs saisis d'une tâche (création ou modification). */
data class TaskDraft(
    val title: String,
    val assignedTo: String?,
    /** « aaaa-mm-jj » ou null. */
    val dueDate: String?,
    val recurrence: TaskRecurrence,
    val recurrenceInterval: Int,
    /** Notes libres (null ou vide = aucune). */
    val notes: String? = null
)

/**
 * Cocher / décocher (useTasks.toggleTask) : une tâche récurrente ne se
 * termine jamais, son échéance avance à la prochaine occurrence (aujourd'hui
 * ou plus tard) ; une mensuelle garde son jour d'ancrage dans
 * `recurrence_day` (31/01 -> 28/02 -> 31/03). Sinon `done` bascule.
 */
fun toggledTask(task: OrbitTask, nowIso: String, today: LocalDate): OrbitTask {
    val recurrence = task.recurrenceKind
    if (recurrence != TaskRecurrence.NONE) {
        val anchorDay = if (recurrence == TaskRecurrence.MONTHLY && task.dueDate != null) {
            monthlyAnchorDay(task.dueDate, task.recurrenceDay)
        } else {
            null
        }
        val due = nextDueDate(task.dueDate, recurrence, task.recurrenceInterval, today, anchorDay)
        return task.copy(dueDate = due, recurrenceDay = anchorDay ?: task.recurrenceDay, updatedAt = nowIso)
    }
    val done = !task.done
    return task.copy(done = done, doneAt = if (done) nowIso else null, updatedAt = nowIso)
}

/**
 * Modification (useTasks.updateTask) : nouvelle échéance ou nouvelle
 * récurrence → l'ancien jour d'ancrage ne vaut plus, le prochain coche le
 * reprendra de la nouvelle échéance.
 */
fun editedTask(task: OrbitTask, draft: TaskDraft, nowIso: String): OrbitTask {
    val resetAnchor = draft.dueDate != task.dueDate || draft.recurrence.wire != task.recurrence
    return task.copy(
        title = draft.title,
        notes = draft.notes?.trim()?.takeIf { it.isNotEmpty() },
        assignedTo = draft.assignedTo,
        dueDate = draft.dueDate,
        recurrence = draft.recurrence.wire,
        recurrenceInterval = draft.recurrenceInterval,
        recurrenceDay = if (resetAnchor) null else task.recurrenceDay,
        updatedAt = nowIso
    )
}

/** Nom de catégorie déjà pris parmi les catégories vivantes (casse ignorée, comme le Worker). */
fun isDuplicateCategoryName(name: String, existing: List<OrbitEventCategory>): Boolean {
    val key = name.trim().lowercase(Locale.ROOT)
    return existing.any { it.deletedAt == null && it.name.trim().lowercase(Locale.ROOT) == key }
}

/** Seul·e l'auteur·ice modifie ou supprime une note du journal (vérifié aussi par le Worker). */
fun canEditJournalEntry(entry: OrbitJournalEntry, memberId: String?): Boolean =
    memberId != null && entry.authorId == memberId
