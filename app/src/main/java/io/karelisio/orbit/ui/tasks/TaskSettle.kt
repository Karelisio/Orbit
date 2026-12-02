package io.karelisio.orbit.ui.tasks

import io.karelisio.orbit.data.model.OrbitTask
import io.karelisio.orbit.data.model.recurrenceKind
import io.karelisio.orbit.logic.TaskRecurrence
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// Cocher une tâche : la coche se trace sur la carte restée en place, la
// carte se replie (ressort), puis seulement la tâche passe dans « Terminées »
// (ou quitte l'Accueil / le jour du calendrier). L'écriture, elle, part tout
// de suite (Room, file de sync, widgets) ; seul l'affichage est retenu.

/** Temps laissé à la coche (tracé + un temps d'arrêt) avant le repli. */
const val TASK_CHECK_SETTLE_MS = 380L

/** Durée du repli de la carte avant qu'elle change de section. */
const val TASK_COLLAPSE_MS = 420L

/**
 * Tâche tout juste (dé)cochée, gardée affichée telle qu'avant l'écriture
 * ([snapshot] : même place, même échéance) avec la coche [checked] ;
 * [leaving] : la carte se replie.
 */
data class HeldTask(val snapshot: OrbitTask, val checked: Boolean, val leaving: Boolean = false)

/**
 * Coche affichée juste après l'appui : une récurrente montre la coche (elle
 * repassera ensuite à sa prochaine échéance, décochée), les autres changent
 * d'état.
 */
fun checkedAfterToggle(task: OrbitTask): Boolean = task.recurrenceKind != TaskRecurrence.NONE || !task.done

/**
 * La tâche quitte-t-elle sa section (et la carte se replie-t-elle) ? Oui
 * quand sa coche affichée diffère de son état d'origine et qu'elle n'est pas
 * récurrente (une récurrente reste à faire, à sa nouvelle échéance).
 */
fun collapsesOnToggle(held: HeldTask): Boolean =
    held.snapshot.recurrenceKind == TaskRecurrence.NONE && held.checked != held.snapshot.done

/**
 * Nouvel ensemble de tâches retenues après un appui sur [task]. Second appui
 * pendant l'animation : la tâche garde sa place d'origine, seule la coche
 * s'inverse (et le repli s'annule).
 */
fun holdOnToggle(held: Map<String, HeldTask>, task: OrbitTask): Map<String, HeldTask> {
    val current = held[task.id]
    return if (current != null) {
        held + (task.id to current.copy(checked = !current.checked, leaving = false))
    } else {
        held + (task.id to HeldTask(task, checkedAfterToggle(task)))
    }
}

/** Tâches à afficher : une tâche retenue garde son instantané (place et échéance d'avant l'appui). */
fun applyHolds(tasks: List<OrbitTask>, held: Map<String, HeldTask>): List<OrbitTask> =
    if (held.isEmpty()) tasks else tasks.map { held[it.id]?.snapshot ?: it }

/** Coche affichée d'une tâche (retenue ou non). */
fun displayedChecked(task: OrbitTask, held: Map<String, HeldTask>): Boolean = held[task.id]?.checked ?: task.done

/** Carte en train de se replier. */
fun isLeaving(task: OrbitTask, held: Map<String, HeldTask>): Boolean = held[task.id]?.leaving == true

/**
 * Minuterie des tâches retenues d'un écran (dans le scope de son
 * ViewModel) : coche, puis repli s'il y a changement de section, puis
 * affichage réel.
 */
class TaskSettler(private val scope: CoroutineScope) {
    private val _held = MutableStateFlow<Map<String, HeldTask>>(emptyMap())
    val held: StateFlow<Map<String, HeldTask>> = _held.asStateFlow()
    private val jobs = mutableMapOf<String, Job>()

    /** Retient [task] le temps de l'animation (rien si [animate] est faux : déplacement immédiat). */
    fun hold(task: OrbitTask, animate: Boolean) {
        if (!animate) return
        _held.update { holdOnToggle(it, task) }
        jobs.remove(task.id)?.cancel()
        jobs[task.id] = scope.launch {
            delay(TASK_CHECK_SETTLE_MS)
            val current = _held.value[task.id]
            if (current != null && collapsesOnToggle(current)) {
                _held.update { map -> map[task.id]?.let { map + (task.id to it.copy(leaving = true)) } ?: map }
                delay(TASK_COLLAPSE_MS)
            }
            _held.update { it - task.id }
            jobs.remove(task.id)
        }
    }
}

/** Ligne de tâche d'une liste courte (Accueil, jour du calendrier). */
data class TaskRowUi(val task: OrbitTask, val checked: Boolean = task.done, val leaving: Boolean = false)

/** Tâches à faire d'une liste courte, tâches retenues comprises (avec leur coche et leur repli). */
fun pendingTaskRows(tasks: List<OrbitTask>, held: Map<String, HeldTask>): List<TaskRowUi> =
    applyHolds(tasks, held).filter { !it.done }.map { TaskRowUi(it, displayedChecked(it, held), isLeaving(it, held)) }
