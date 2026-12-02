package io.karelisio.orbit.logic

import java.time.LocalDate
import java.time.temporal.ChronoUnit

// Compteur « Ensemble depuis » (portage de src/lib/togetherSince.ts). Les
// différences en années/mois reprennent exactement celles de date-fns 3
// (differenceInYears/differenceInMonths), y compris leurs cas de fin de mois.

data class TogetherDuration(
    val years: Int,
    val months: Int,
    val days: Int,
    /** Jours ensemble, le premier jour compris. */
    val totalDays: Int,
)

/** Date à la façon de `new Date(année, moisIndex, jour)` : débordements reportés, jamais d'erreur. */
private fun overflowDate(year: Int, monthIndex: Int, day: Int): LocalDate =
    LocalDate.of(year, 1, 1).plusMonths(monthIndex.toLong()).plusDays(day - 1L)

/** differenceInYears de date-fns (années pleines). */
private fun fullYearsBetween(left: LocalDate, right: LocalDate): Int {
    val sign = left.compareTo(right).coerceIn(-1, 1)
    val difference = kotlin.math.abs(left.year - right.year)
    // Comparaison sur une même année bissextile (1584), pour le 29 février.
    val l = left.withYear(1584)
    val r = right.withYear(1584)
    val lastYearNotFull = l.compareTo(r).coerceIn(-1, 1) == -sign
    return sign * (difference - if (lastYearNotFull) 1 else 0)
}

/** differenceInMonths de date-fns (mois pleins). */
private fun fullMonthsBetween(left: LocalDate, right: LocalDate): Int {
    val sign = left.compareTo(right).coerceIn(-1, 1)
    val difference = kotlin.math.abs((left.year - right.year) * 12 + (left.monthValue - right.monthValue))
    if (difference < 1) return 0
    var l = left
    // Fin février : comparée comme un « 30 » (débordement façon JS).
    if (l.monthValue == 2 && l.dayOfMonth > 27) l = overflowDate(l.year, 1, 30)
    l = overflowDate(l.year, l.monthValue - 1 - sign * difference, l.dayOfMonth)
    var lastMonthNotFull = l.compareTo(right).coerceIn(-1, 1) == -sign
    if (left.dayOfMonth == left.lengthOfMonth() && difference == 1 && left.isAfter(right)) {
        lastMonthNotFull = false
    }
    return sign * (difference - if (lastMonthNotFull) 1 else 0)
}

/**
 * Durée écoulée depuis `since` (« aaaa-mm-jj », date locale) en années,
 * mois et jours PLEINS, jusqu'au jour `today`.
 */
fun togetherDuration(since: String, today: LocalDate = LocalDate.now()): TogetherDuration {
    val start = LocalDate.parse(since)
    if (today.isBefore(start)) return TogetherDuration(0, 0, 0, 0)

    var years = fullYearsBetween(today, start)
    var months = fullMonthsBetween(today, start.plusYears(years.toLong()))
    // Du 29 février au 28 février suivant : 0 année mais 12 mois, on replie.
    years += months / 12
    months %= 12
    fun daysAfter(m: Int) =
        ChronoUnit.DAYS.between(start.plusYears(years.toLong()).plusMonths(m.toLong()), today).toInt()
    var days = daysAfter(months)
    // Garde-fou (fins de mois) : jamais de jours négatifs.
    while (days < 0 && months > 0) {
        months--
        days = daysAfter(months)
    }
    return TogetherDuration(years, months, maxOf(0, days), ChronoUnit.DAYS.between(start, today).toInt() + 1)
}

/** « 1 an, 2 mois, 3 jours » — parties nulles omises (« 0 jour » le premier jour). */
fun formatTogetherDuration(duration: TogetherDuration): String {
    val (years, months, days) = duration
    val parts = mutableListOf<String>()
    if (years > 0) parts.add("$years an${if (years > 1) "s" else ""}")
    if (months > 0) parts.add("$months mois")
    if (days > 0 || parts.isEmpty()) parts.add("$days jour${if (days > 1) "s" else ""}")
    return parts.joinToString(", ")
}
