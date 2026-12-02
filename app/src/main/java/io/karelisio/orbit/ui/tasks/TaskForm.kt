package io.karelisio.orbit.ui.tasks

import io.karelisio.orbit.data.model.OrbitTask
import io.karelisio.orbit.data.model.recurrenceKind
import io.karelisio.orbit.data.repo.TaskDraft
import io.karelisio.orbit.logic.TaskRecurrence
import io.karelisio.orbit.logic.taskRecurrenceLabel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

// Tâches (portage de src/pages/Tasks.tsx, src/components/TaskSheet.tsx et
// useTasks.ts) : saisie, ordre et libellés. Kotlin pur, testé.

/** Saisie de la TaskSheet ; l'échéance est une date locale. */
data class TaskForm(
    val title: String = "",
    val notes: String = "",
    /** Id du membre assigné ; null = Ensemble. */
    val assignedTo: String? = null,
    val dueDate: LocalDate? = null,
    val recurrence: TaskRecurrence = TaskRecurrence.NONE,
    val interval: Int = 1,
) {
    /** « Tous les 2 jours »… (rien à afficher sans récurrence). */
    val recurrenceLabel: String get() = taskRecurrenceLabel(recurrence, interval)

    /** Intervalle saisi : chiffres seulement, entre 1 et [MAX_INTERVAL] (comme le web). */
    fun withIntervalText(text: String): TaskForm =
        copy(interval = text.filter(Char::isDigit).take(3).toIntOrNull()?.coerceIn(1, MAX_INTERVAL) ?: 1)

    /** Brouillon prêt pour OrbitRepository, ou le message d'erreur à afficher. */
    fun toDraft(): Result<TaskDraft> {
        if (title.isBlank()) return Result.failure(IllegalArgumentException(MISSING_TITLE))
        return Result.success(
            TaskDraft(
                title = title.trim(),
                assignedTo = assignedTo,
                dueDate = dueDate?.toString(),
                recurrence = recurrence,
                recurrenceInterval = if (recurrence == TaskRecurrence.NONE) 1 else interval.coerceIn(1, MAX_INTERVAL),
                notes = notes.trim().ifEmpty { null }
            )
        )
    }

    companion object {
        const val MISSING_TITLE = "Le titre est obligatoire"
        const val MAX_INTERVAL = 99

        fun fromTask(task: OrbitTask): TaskForm = TaskForm(
            title = task.title,
            notes = task.notes.orEmpty(),
            assignedTo = task.assignedTo,
            dueDate = task.dueDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            recurrence = task.recurrenceKind,
            interval = task.recurrenceInterval.coerceIn(1, MAX_INTERVAL),
        )
    }
}

/**
 * Ordre de la liste (sortTasks de useTasks.ts) : à faire d'abord, puis
 * échéance croissante (sans échéance après), puis les plus récentes.
 */
val TASK_ORDER: Comparator<OrbitTask> = Comparator { a, b ->
    val dueA = a.dueDate
    val dueB = b.dueDate
    when {
        a.done != b.done -> if (a.done) 1 else -1
        dueA != null && dueB != null && dueA != dueB -> dueA.compareTo(dueB)
        dueA != null && dueB == null -> -1
        dueA == null && dueB != null -> 1
        else -> b.createdAt.compareTo(a.createdAt)
    }
}

/** Tâches à faire puis terminées, chacune dans l'ordre de [TASK_ORDER]. */
data class TaskLists<T>(val pending: List<T>, val done: List<T>)

fun splitTasks(tasks: List<OrbitTask>): TaskLists<OrbitTask> {
    val (done, pending) = tasks.sortedWith(TASK_ORDER).partition { it.done }
    return TaskLists(pending, done)
}

/** Échéance dépassée (veille ou avant) d'une tâche pas encore faite. */
fun isOverdue(task: OrbitTask, today: LocalDate): Boolean {
    if (task.done) return false
    val due = task.dueDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return false
    return due.isBefore(today)
}

private val DUE_LABEL: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.FRENCH)

/** « En retard · 🔁 3 déc. · Tous les jours » ; null sans échéance ni récurrence. */
fun taskDetailLabel(task: OrbitTask, today: LocalDate): String? {
    val recurrence = task.recurrenceKind
    val due = task.dueDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val parts = buildList {
        if (isOverdue(task, today)) add("En retard")
        val schedule = listOfNotNull(
            due?.let(DUE_LABEL::format),
            if (recurrence != TaskRecurrence.NONE) taskRecurrenceLabel(recurrence, task.recurrenceInterval) else null
        ).joinToString(" · ")
        if (schedule.isNotEmpty()) add(if (recurrence != TaskRecurrence.NONE) "🔁 $schedule" else schedule)
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

/** « Moi » / « Partenaire » ; null pour Ensemble. */
fun assigneeLabel(assignedTo: String?, memberId: String?): String? = when (assignedTo) {
    null -> null
    memberId -> "Moi"
    else -> "Partenaire"
}
