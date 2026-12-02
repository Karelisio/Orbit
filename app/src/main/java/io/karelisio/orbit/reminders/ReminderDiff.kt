package io.karelisio.orbit.reminders

import io.karelisio.orbit.logic.PlannedReminder
import io.karelisio.orbit.logic.ReminderPlan

// Écart entre les alarmes déjà programmées (mémorisées) et le plan voulu :
// logique pure, testée sans Android.

/**
 * Empreinte mémorisée d'une alarme programmée : id, heure et texte. Un
 * événement renommé garde le même id mais change d'empreinte, son alarme est
 * donc reprogrammée avec le nouveau texte.
 */
fun reminderEntry(reminder: PlannedReminder): String =
    "${reminder.id}|${reminder.triggerAt.toEpochMilli()}|${reminder.body.hashCode()}"

/** Id d'une empreinte mémorisée ; null si elle est illisible. */
fun reminderEntryId(entry: String): Int? = entry.substringBefore('|').toIntOrNull()

data class ReminderChanges(
    /** Alarmes programmées qui ne sont plus voulues. */
    val toCancel: Set<Int>,
    /** Alarmes à (re)programmer. */
    val toSchedule: List<PlannedReminder>,
    /** Empreintes à mémoriser après application. */
    val remembered: Set<String>,
)

/**
 * Annule ce qui n'est plus voulu (jamais un rappel imminent, qui garde son
 * empreinte), programme ce qui manque ou a changé, ou tout le plan si [full]
 * (premier passage du processus, redémarrage du téléphone : Android a pu
 * effacer les alarmes sans prévenir).
 */
fun diffReminders(remembered: Set<String>, plan: ReminderPlan, full: Boolean): ReminderChanges {
    val wanted = plan.reminders.associateBy(::reminderEntry)
    val wantedIds = plan.reminders.mapTo(HashSet()) { it.id }
    val rememberedIds = remembered.mapNotNullTo(HashSet(), ::reminderEntryId)
    val toCancel = rememberedIds - wantedIds - plan.imminentIds
    val toSchedule = if (full) plan.reminders else plan.reminders.filter { reminderEntry(it) !in remembered }
    val keptImminent = remembered.filter { entry ->
        val id = reminderEntryId(entry)
        id != null && id in plan.imminentIds && id !in wantedIds
    }
    return ReminderChanges(toCancel, toSchedule, wanted.keys + keptImminent)
}
