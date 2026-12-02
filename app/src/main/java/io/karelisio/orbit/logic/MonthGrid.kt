package io.karelisio.orbit.logic

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

// Grille du calendrier (portage de la grille de src/pages/Calendar.tsx) :
// semaines du lundi au dimanche, toujours 6 semaines pour que les pages du
// balayage horizontal gardent la même hauteur.

/** Nombre de cases d'une page (6 semaines). */
const val MONTH_GRID_DAYS = 42

/** Initiales des jours, lundi d'abord. */
val WEEKDAY_INITIALS: List<String> = listOf("L", "M", "M", "J", "V", "S", "D")

/** Les 42 jours affichés pour [month] : du lundi de la semaine du 1er, sur 6 semaines. */
fun monthGridDays(month: YearMonth): List<LocalDate> {
    val start = month.atDay(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    return List(MONTH_GRID_DAYS) { start.plusDays(it.toLong()) }
}

/**
 * Pages du balayage des mois : [MONTH_PAGE_COUNT] pages (±100 ans), la page
 * [MONTH_PAGE_ORIGIN] étant le mois [origin] (le mois courant au lancement).
 */
const val MONTH_PAGE_COUNT = 2401
const val MONTH_PAGE_ORIGIN = 1200

fun monthForPage(page: Int, origin: YearMonth): YearMonth = origin.plusMonths((page - MONTH_PAGE_ORIGIN).toLong())

fun pageForMonth(month: YearMonth, origin: YearMonth): Int {
    val offset = (month.year - origin.year) * 12 + (month.monthValue - origin.monthValue)
    return (MONTH_PAGE_ORIGIN + offset).coerceIn(0, MONTH_PAGE_COUNT - 1)
}
