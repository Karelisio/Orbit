package io.karelisio.orbit.logic

import java.time.LocalDate
import java.time.temporal.ChronoUnit

// Résumé du cycle lu depuis l'API de Wenn (portage de src/lib/cycleSummary.ts) :
// phase recalculée hors ligne, pastilles de règles du calendrier et du widget.

/**
 * Réponse de GET /orbit/summary, champs tels que l'API les envoie (dates
 * « aaaa-mm-jj » en texte, null sans données). `phase` : "menstruation",
 * "folliculaire", "ovulation", "luteale", "retard" ou null.
 */
data class WennSummary(
    val today: String,
    val phase: String?,
    val cycleDay: Int?,
    val nextPeriodStart: String?,
    val daysUntilNextPeriod: Int?,
    val lastPeriodStart: String?,
    val averageCycleLength: Int,
    val averagePeriodLength: Int,
    val ovulationDate: String?,
    val fertileWindowStart: String?,
    val fertileWindowEnd: String?,
    val updatedAt: String?,
)

/** RETARD : la date prévue des règles est passée sans nouvelles règles. */
enum class CyclePhase { REGLES, RETARD, FERTILE, OVULATION, NORMAL, INCONNU }

data class CycleStatus(
    val available: Boolean,
    val phase: CyclePhase,
    /** Négatif en cas de retard (jours depuis la date prévue). */
    val daysUntilNextPeriod: Int?,
    val nextPeriodStart: LocalDate?,
    /** Jour du cycle en cours (1 = premier jour des dernières règles). */
    val currentCycleDay: Int?,
)

private val UNAVAILABLE = CycleStatus(false, CyclePhase.INCONNU, null, null, null)

private fun parseDay(value: String?): LocalDate? =
    value?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

private fun within(date: String, start: String?, end: String?): Boolean =
    start != null && end != null && date >= start && date <= end

/**
 * État du widget cycle à la date `today`. Le jour même du résumé, la phase
 * du serveur fait foi ; sinon elle est recalculée avec les règles de Wenn.
 * La période fertile se lit toujours dans la fenêtre.
 */
fun statusFromSummary(summary: WennSummary?, today: LocalDate): CycleStatus {
    if (summary == null) return UNAVAILABLE
    val last = parseDay(summary.lastPeriodStart) ?: return UNAVAILABLE
    val next = parseDay(summary.nextPeriodStart) ?: return UNAVAILABLE
    val todayStr = today.toString()
    val cycleDay = ChronoUnit.DAYS.between(last, today).toInt() + 1
    val daysUntil = ChronoUnit.DAYS.between(today, next).toInt()
    val fertile = within(todayStr, summary.fertileWindowStart, summary.fertileWindowEnd)

    val phase = if (summary.today == todayStr && summary.phase != null) {
        when (summary.phase) {
            "menstruation" -> CyclePhase.REGLES
            "retard" -> CyclePhase.RETARD
            "ovulation" -> CyclePhase.OVULATION
            else -> if (fertile) CyclePhase.FERTILE else CyclePhase.NORMAL
        }
    } else if (cycleDay >= 1 && cycleDay <= summary.averagePeriodLength) {
        CyclePhase.REGLES
    } else if (daysUntil < 0) {
        CyclePhase.RETARD
    } else if (summary.ovulationDate == todayStr) {
        CyclePhase.OVULATION
    } else if (fertile) {
        CyclePhase.FERTILE
    } else {
        CyclePhase.NORMAL
    }

    return CycleStatus(true, phase, daysUntil, next, cycleDay)
}

data class PeriodDays(
    /** Dernières règles (début enregistré + durée moyenne), jamais au-delà d'aujourd'hui. */
    val recorded: Set<LocalDate>,
    /** Règles prévues (projection du cycle moyen), hors jours déjà marqués. */
    val predicted: Set<LocalDate>,
)

val NO_PERIOD_DAYS = PeriodDays(emptySet(), emptySet())

/**
 * Jours de règles sur [start, end] : point plein pour les dernières règles,
 * contour pour les prochaines (projetées sur plusieurs cycles).
 */
fun periodDaysFromSummary(summary: WennSummary?, start: LocalDate, end: LocalDate, today: LocalDate): PeriodDays {
    if (summary == null) return NO_PERIOD_DAYS
    val next = parseDay(summary.nextPeriodStart) ?: return NO_PERIOD_DAYS
    val recorded = linkedSetOf<LocalDate>()
    parseDay(summary.lastPeriodStart)?.let { first ->
        for (i in 0 until summary.averagePeriodLength) {
            val date = first.plusDays(i.toLong())
            if (date.isAfter(today)) break
            if (!date.isBefore(start) && !date.isAfter(end)) recorded.add(date)
        }
    }
    val predicted = linkedSetOf<LocalDate>()
    val projection = predictedPeriodDatesUntil(next, summary.averageCycleLength, summary.averagePeriodLength, end)
    for (date in projection) {
        if (!date.isBefore(start) && !date.isAfter(end) && date !in recorded) predicted.add(date)
    }
    return PeriodDays(recorded, predicted)
}

/**
 * Jours de règles prédits, en projetant les cycles depuis `nextPeriodStart`
 * jusqu'à couvrir `until` (inclus) ; au plus 24 cycles (~2 ans).
 */
fun predictedPeriodDatesUntil(
    nextPeriodStart: LocalDate?,
    averageCycleLength: Int,
    averagePeriodLength: Int,
    until: LocalDate,
): Set<LocalDate> {
    val result = linkedSetOf<LocalDate>()
    if (nextPeriodStart == null) return result
    var cursor: LocalDate = nextPeriodStart
    var cycle = 0
    while (cycle < 24 && !cursor.isAfter(until)) {
        for (i in 0 until averagePeriodLength) result.add(cursor.plusDays(i.toLong()))
        cursor = cursor.plusDays(averageCycleLength.toLong())
        cycle++
    }
    return result
}
