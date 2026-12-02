package io.karelisio.orbit.logic

import java.time.Instant
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

// Rappels d'événements (portage de la logique pure de src/lib/notifications.ts) :
// ids stables et choix des alarmes à programmer. La programmation elle-même
// (AlarmManager) reste côté Android.

/** Titre fixe de chaque rappel. */
const val REMINDER_TITLE = "Orbit"

/** Plus tôt que ça, trop tard pour programmer. */
const val MIN_LEAD_MS = 5_000L
const val MAX_HORIZON_MS = 400L * 24 * 60 * 60_000
/** Android refuse au-delà de 500 alarmes par app : on garde de la marge. */
const val MAX_SCHEDULED_REMINDERS = 400

/** ISO UTC avec millisecondes, comme Date.toISOString() (« 2026-09-30T07:00:00.000Z »). */
private val ISO_MILLIS: DateTimeFormatter =
    DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)

/**
 * Id de notification (entier positif sur 31 bits) stable pour un événement,
 * un rappel et une occurrence : même hash que l'appli d'origine, pour que
 * l'événement déplacé ou l'occurrence suivante donne un nouvel id.
 */
fun reminderNotificationId(eventId: String, minutesBefore: Int, occurrence: Instant): Int {
    val key = "$eventId|$minutesBefore|${ISO_MILLIS.format(occurrence)}"
    var hash = 0
    for (c in key) hash = hash * 31 + c.code
    val id = hash and 0x7fffffff
    return if (id == 0) 1 else id
}

/** « demain », « dans 3 jours », « dans 2 h », « dans 15 min ». */
fun reminderRelativeLabel(minutesBefore: Int): String {
    if (minutesBefore >= 24 * 60) {
        val days = Math.round(minutesBefore / (24.0 * 60))
        return if (days == 1L) "demain" else "dans $days jours"
    }
    if (minutesBefore >= 60) return "dans ${Math.round(minutesBefore / 60.0)} h"
    return "dans $minutesBefore min"
}

/** Ce qu'il faut d'un événement pour ses rappels. */
data class ReminderEvent(
    val id: String,
    val title: String,
    val timing: EventTiming,
    val reminderMinutesBefore: List<Int>,
)

data class PlannedReminder(
    val id: Int,
    val triggerAt: Instant,
    val title: String,
    val body: String,
    val eventId: String,
    /** Début de l'occurrence visée (jour ouvert par un tap sur la notification). */
    val occurrence: Instant,
)

data class ReminderPlan(
    /** Alarmes voulues, triées par heure, au plus MAX_SCHEDULED_REMINDERS. */
    val reminders: List<PlannedReminder>,
    /**
     * Rappels encore valables mais trop proches pour être reprogrammés (ou
     * en retard sans avoir sonné) : à ne jamais annuler.
     */
    val imminentIds: Set<Int>,
)

/**
 * Rappels que CE téléphone doit avoir programmés à `now` : chaque rappel vise
 * la prochaine occurrence pas encore commencée (nextEventStart) ; rien à
 * moins de 5 s ni au-delà de 400 jours ; les 400 plus proches.
 */
fun planReminders(events: List<ReminderEvent>, now: ZonedDateTime = ZonedDateTime.now()): ReminderPlan {
    val nowMs = now.toInstant().toEpochMilli()
    val upcoming = mutableListOf<PlannedReminder>()
    val imminentIds = linkedSetOf<Int>()

    for (event in events) {
        if (event.reminderMinutesBefore.isEmpty()) continue
        val occurrence = nextEventStart(event.timing, now).toInstant()
        for (minutesBefore in event.reminderMinutesBefore) {
            val at = occurrence.toEpochMilli() - minutesBefore * 60_000L
            val id = reminderNotificationId(event.id, minutesBefore, occurrence)
            if (at <= nowMs + MIN_LEAD_MS) {
                imminentIds.add(id)
                continue
            }
            if (at >= nowMs + MAX_HORIZON_MS) continue
            upcoming.add(
                PlannedReminder(
                    id = id,
                    triggerAt = Instant.ofEpochMilli(at),
                    title = REMINDER_TITLE,
                    body = "${event.title} — ${reminderRelativeLabel(minutesBefore)}",
                    eventId = event.id,
                    occurrence = occurrence,
                ),
            )
        }
    }

    // Un même id en double garde sa première place et la dernière valeur (comme une Map JS).
    val wanted = linkedMapOf<Int, PlannedReminder>()
    for (reminder in upcoming.sortedBy { it.triggerAt }.take(MAX_SCHEDULED_REMINDERS)) {
        wanted[reminder.id] = reminder
    }
    return ReminderPlan(wanted.values.toList(), imminentIds)
}
