package io.karelisio.orbit.logic

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

// Accueil et calendrier (portage de src/pages/Home.tsx, Calendar.tsx et
// src/components/CycleWidget.tsx) : choix des prochaines occurrences et libellés.

/** Occurrence à venir d'un élément (événement) : l'élément et sa date effective. */
data class Upcoming<T>(val item: T, val occursAt: ZonedDateTime)

/**
 * Les [limit] prochaines occurrences à `now` : une journée entière reste « à
 * venir » jusqu'au soir, un annuel compte chaque année sans recréation
 * (nextEventOccurrence). Tri par date, ordre d'origine gardé à égalité.
 * Un élément sans dates lisibles ([timing] null) est ignoré.
 */
fun <T> upcomingOccurrences(
    items: List<T>,
    timing: (T) -> EventTiming?,
    now: ZonedDateTime,
    limit: Int = HOME_EVENT_COUNT,
): List<Upcoming<T>> =
    items.mapNotNull { item ->
        val t = timing(item) ?: return@mapNotNull null
        val occursAt = nextEventOccurrence(t, now)
        if (isOccurrenceUpcoming(t.allDay, occursAt, now)) Upcoming(item, occursAt) else null
    }
        .sortedBy { it.occursAt.toInstant() }
        .take(limit)

/** Événements affichés sur l'accueil. */
const val HOME_EVENT_COUNT = 3

/** Tâches en attente affichées sur l'accueil. */
const val HOME_TASK_COUNT = 4

/** Compte à rebours de l'accueil : « aujourd'hui », « demain », « dans 3 j » (jours calendaires locaux). */
fun countdownLabel(occursAt: ZonedDateTime, now: ZonedDateTime): String {
    val days = ChronoUnit.DAYS.between(now.toLocalDate(), occursAt.withZoneSameInstant(now.zone).toLocalDate())
    return when {
        days <= 0 -> "aujourd’hui"
        days == 1L -> "demain"
        else -> "dans $days j"
    }
}

private val HOUR_MINUTE: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** Horaire d'un événement dans la liste du jour : « Toute la journée », « 10:00 » ou « 10:00 – 11:30 ». */
fun eventTimeRange(start: Instant, end: Instant?, allDay: Boolean, zone: ZoneId = ZoneId.systemDefault()): String {
    if (allDay) return "Toute la journée"
    val from = HOUR_MINUTE.format(start.atZone(zone))
    if (end == null) return from
    return "$from – ${HOUR_MINUTE.format(end.atZone(zone))}"
}

/** Titre de la carte cycle selon la phase. */
fun cyclePhaseLabel(phase: CyclePhase): String = when (phase) {
    CyclePhase.REGLES -> "Règles en cours"
    CyclePhase.RETARD -> "Règles en retard"
    CyclePhase.FERTILE -> "Période fertile"
    CyclePhase.OVULATION -> "Jour d’ovulation"
    CyclePhase.NORMAL -> "Cycle en cours"
    CyclePhase.INCONNU -> "Cycle"
}

/** Détail de la carte cycle : compte à rebours des prochaines règles (ou du retard). */
fun cycleDetailLabel(status: CycleStatus): String {
    val days = status.daysUntilNextPeriod ?: return "Prochaines règles : inconnu"
    if (status.phase == CyclePhase.REGLES && status.currentCycleDay != null && status.currentCycleDay > 0) {
        return "Jour ${status.currentCycleDay} des règles"
    }
    if (status.phase == CyclePhase.RETARD) return if (days == -1) "Prévues hier" else "Prévues il y a ${-days} j"
    if (days > 0) return "Prochaines règles dans $days j"
    return "Règles prévues aujourd’hui"
}
