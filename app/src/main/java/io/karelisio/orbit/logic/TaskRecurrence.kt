package io.karelisio.orbit.logic

import java.time.LocalDate

// Tâches récurrentes (portage de src/lib/taskRecurrence.ts). Une échéance
// « aaaa-mm-jj » se lit toujours en LocalDate (jamais à minuit UTC).

/** Garde-fou : une échéance vieille de plusieurs siècles ne bloque pas l'app. */
private const val MAX_STEPS = 100_000

/**
 * Jour du mois visé par une tâche mensuelle (« le 31 »). `storedDay`
 * (colonne orbit_tasks.recurrence_day) le garde quand l'échéance a été
 * ramenée au dernier jour d'un mois trop court ; ignoré s'il ne correspond
 * plus à l'échéance.
 */
fun monthlyAnchorDay(dueDate: String, storedDay: Int?): Int {
    val due = LocalDate.parse(dueDate)
    val day = due.dayOfMonth
    if (storedDay != null && storedDay in 1..31) {
        if (storedDay == day) return storedDay
        if (day == due.lengthOfMonth() && storedDay > day) return storedDay
    }
    return day
}

/**
 * Prochaine échéance d'une tâche récurrente qu'on coche : le premier multiple
 * de l'intervalle, compté depuis l'échéance (ou aujourd'hui sans échéance),
 * qui tombe aujourd'hui ou plus tard. Les mensuelles repartent du jour
 * d'ancrage, ramené au dernier jour des mois trop courts.
 */
fun nextDueDate(
    dueDate: String?,
    recurrence: TaskRecurrence,
    interval: Int,
    today: LocalDate = LocalDate.now(),
    anchorDay: Int? = null,
): String {
    val base = if (dueDate != null) LocalDate.parse(dueDate) else today
    if (recurrence == TaskRecurrence.NONE) return base.toString()
    val step = maxOf(1, interval).toLong()
    val day = anchorDay ?: base.dayOfMonth
    val firstOfBaseMonth = base.withDayOfMonth(1)

    for (k in 1..MAX_STEPS) {
        val candidate = when (recurrence) {
            TaskRecurrence.DAILY -> base.plusDays(step * k)
            TaskRecurrence.WEEKLY -> base.plusWeeks(step * k)
            else -> {
                val month = firstOfBaseMonth.plusMonths(step * k)
                month.withDayOfMonth(day.coerceIn(1, month.lengthOfMonth()))
            }
        }
        if (!candidate.isBefore(today)) return candidate.toString()
    }
    return today.toString()
}
