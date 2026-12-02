package io.karelisio.orbit.logic

import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

// Libellés relatifs des widgets (portage de src/lib/widgetLabels.ts), à
// recalculer à chaque rendu : jamais stockés une fois pour toutes.

/** Mois abrégés comme date-fns (locale fr, motif « MMM »). */
private val FRENCH_SHORT_MONTHS = listOf(
    "janv.", "févr.", "mars", "avr.", "mai", "juin",
    "juil.", "août", "sept.", "oct.", "nov.", "déc.",
)

/** « 12 oct. », « 5 févr. »... */
private fun dayMonth(date: ZonedDateTime): String = "${date.dayOfMonth} ${FRENCH_SHORT_MONTHS[date.monthValue - 1]}"

private fun hourMinute(date: ZonedDateTime): String = "${date.hour.toString().padStart(2, '0')}:${date.minute.toString().padStart(2, '0')}"

/** « Aujourd'hui à 10:00 », « Demain », « Dans 3 j à 18:30 », « 12 oct. »... */
fun eventTimeLabel(start: ZonedDateTime, allDay: Boolean, now: ZonedDateTime = ZonedDateTime.now()): String {
    val local = start.withZoneSameInstant(now.zone)
    val days = ChronoUnit.DAYS.between(now.toLocalDate(), local.toLocalDate())
    val time = if (allDay) "" else " à ${hourMinute(local)}"
    return when {
        days <= 0 -> "Aujourd'hui$time"
        days == 1L -> "Demain$time"
        days < 7 -> "Dans $days j$time"
        else -> dayMonth(local) + time
    }
}

/** Symétrique pour une date passée (dernière note du journal) : « Hier », « Il y a 3 j »... */
fun journalTimeLabel(createdAt: ZonedDateTime, now: ZonedDateTime = ZonedDateTime.now()): String {
    val local = createdAt.withZoneSameInstant(now.zone)
    val days = ChronoUnit.DAYS.between(local.toLocalDate(), now.toLocalDate())
    return when {
        days <= 0 -> "Aujourd'hui"
        days == 1L -> "Hier"
        days < 7 -> "Il y a $days j"
        else -> dayMonth(local)
    }
}
