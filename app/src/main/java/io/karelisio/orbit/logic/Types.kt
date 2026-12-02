package io.karelisio.orbit.logic

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

// Constantes et règles de dates des événements (portage de src/types/index.ts).
// Kotlin pur : dates locales dans le fuseau du téléphone (ZoneId.systemDefault()).

/** Catégorie d'événement (nom + couleur « #rrggbb »). */
data class CategorySeed(val name: String, val color: String)

/** Catégories par défaut, semées par le Worker pour chaque nouvel espace. */
val DEFAULT_EVENT_CATEGORIES: List<CategorySeed> = listOf(
    CategorySeed("Rendez-vous", "#6750a4"),
    CategorySeed("Anniversaire", "#b3261e"),
    CategorySeed("Sortie", "#386a20"),
    CategorySeed("Voyage", "#0061a4"),
    CategorySeed("Autre", "#79747e"),
)

/** Palette proposée pour une nouvelle catégorie. */
val EVENT_CATEGORY_COLOR_PALETTE: List<String> = listOf(
    "#6750a4", "#b3261e", "#386a20", "#0061a4", "#7d5260", "#e07000", "#006874", "#79747e",
)

/** Couleurs fixes par rôle (titulaire / partenaire), identiques sur les deux téléphones. */
const val OWNER_EVENT_COLOR = "#6750a4"
const val PARTNER_EVENT_COLOR = "#006874"
const val FALLBACK_EVENT_COLOR = "#79747e"

/**
 * Couleur d'affichage d'un événement : celle de la personne assignée, sinon
 * celle de sa catégorie. `ownerId`/`partnerId` à null sans espace chargé.
 */
fun eventDisplayColor(assignedTo: String?, categoryColor: String?, ownerId: String?, partnerId: String?): String {
    if (assignedTo != null && assignedTo == ownerId) return OWNER_EVENT_COLOR
    if (assignedTo != null && assignedTo == partnerId) return PARTNER_EVENT_COLOR
    return categoryColor ?: FALLBACK_EVENT_COLOR
}

data class ReminderOption(val minutes: Int, val label: String)

val REMINDER_OPTIONS: List<ReminderOption> = listOf(
    ReminderOption(5, "5 min avant"),
    ReminderOption(15, "15 min avant"),
    ReminderOption(30, "30 min avant"),
    ReminderOption(60, "1 h avant"),
    ReminderOption(120, "2 h avant"),
    ReminderOption(24 * 60, "1 jour avant"),
    ReminderOption(2 * 24 * 60, "2 jours avant"),
    ReminderOption(7 * 24 * 60, "1 semaine avant"),
)

/** Unités d'un rappel personnalisé. */
enum class ReminderUnit(val label: String, private val minutesPerUnit: Int) {
    MINUTES("minutes", 1),
    HEURES("heures", 60),
    JOURS("jours", 24 * 60);

    fun toMinutes(n: Int): Int = n * minutesPerUnit
}

/** Libellé lisible de n'importe quel rappel (« 3 jours avant », pas « 4320 min avant »). */
fun reminderLabel(minutes: Int): String {
    REMINDER_OPTIONS.firstOrNull { it.minutes == minutes }?.let { return it.label }
    if (minutes % (7 * 24 * 60) == 0) {
        val weeks = minutes / (7 * 24 * 60)
        return "$weeks semaine${if (weeks > 1) "s" else ""} avant"
    }
    if (minutes % (24 * 60) == 0) {
        val days = minutes / (24 * 60)
        return "$days jour${if (days > 1) "s" else ""} avant"
    }
    if (minutes % 60 == 0) return "${minutes / 60} h avant"
    return "$minutes min avant"
}

/** Récurrence d'un événement (colonne `recurrence` : 'none' | 'yearly'). */
enum class EventRecurrence(val wire: String) {
    NONE("none"),
    YEARLY("yearly");

    companion object {
        fun fromWire(value: String?): EventRecurrence = entries.firstOrNull { it.wire == value } ?: NONE
    }
}

/** Ce qu'il faut d'un événement pour ses dates (starts_at, all_day, recurrence). */
data class EventTiming(
    val startsAt: Instant,
    val allDay: Boolean = false,
    val recurrence: EventRecurrence = EventRecurrence.NONE,
)

/**
 * Occurrence d'un événement annuel pour `year` : même mois, jour et heure
 * locale. Le 29 février tombe le 28 les années non bissextiles.
 */
private fun yearlyOccurrence(start: ZonedDateTime, year: Int): ZonedDateTime {
    val firstOfMonth = LocalDate.of(year, start.monthValue, 1)
    val day = minOf(start.dayOfMonth, firstOfMonth.lengthOfMonth())
    return ZonedDateTime.of(firstOfMonth.withDayOfMonth(day), start.toLocalTime(), start.zone)
}

private val END_OF_DAY: LocalTime = LocalTime.of(23, 59, 59, 999_000_000)

/**
 * Fin d'une occurrence : une journée entière reste d'actualité jusqu'au soir
 * (23:59:59.999 local), un événement horaire jusqu'à son heure de début.
 */
fun occurrenceEnd(allDay: Boolean, occurrence: ZonedDateTime): ZonedDateTime =
    if (!allDay) occurrence else ZonedDateTime.of(occurrence.toLocalDate(), END_OF_DAY, occurrence.zone)

/** L'occurrence est-elle encore à venir (ou en cours, pour une journée entière) à `now` ? */
fun isOccurrenceUpcoming(allDay: Boolean, occurrence: ZonedDateTime, now: ZonedDateTime): Boolean =
    !occurrenceEnd(allDay, occurrence).toInstant().isBefore(now.toInstant())

/** Première occurrence annuelle qui satisfait `stillPending`, jamais avant la date d'origine. */
private fun nextYearlyOccurrence(
    startsAt: Instant,
    from: ZonedDateTime,
    stillPending: (ZonedDateTime) -> Boolean,
): ZonedDateTime {
    val start = startsAt.atZone(from.zone)
    val year = maxOf(from.year, start.year)
    val occurrence = yearlyOccurrence(start, year)
    return if (stillPending(occurrence)) occurrence else yearlyOccurrence(start, year + 1)
}

/**
 * Prochaine occurrence à partir de `from` : la date exacte pour un événement
 * simple ; pour un annuel, celle de cette année tant qu'elle n'est pas
 * terminée (voir occurrenceEnd), sinon celle de l'an prochain.
 */
fun nextEventOccurrence(event: EventTiming, from: ZonedDateTime = ZonedDateTime.now()): ZonedDateTime {
    if (event.recurrence != EventRecurrence.YEARLY) return event.startsAt.atZone(from.zone)
    return nextYearlyOccurrence(event.startsAt, from) { isOccurrenceUpcoming(event.allDay, it, from) }
}

/**
 * Prochaine occurrence pas encore COMMENCÉE (ce que visent les rappels) :
 * une journée entière commencée passe à l'année suivante sans attendre minuit.
 */
fun nextEventStart(event: EventTiming, from: ZonedDateTime = ZonedDateTime.now()): ZonedDateTime {
    if (event.recurrence != EventRecurrence.YEARLY) return event.startsAt.atZone(from.zone)
    return nextYearlyOccurrence(event.startsAt, from) { !it.toInstant().isBefore(from.toInstant()) }
}

/** L'événement tombe-t-il ce jour-là (date locale) ? Un annuel compte chaque année dès sa date d'origine. */
fun eventOccursOnDay(event: EventTiming, day: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Boolean {
    val start = event.startsAt.atZone(zone)
    if (event.recurrence == EventRecurrence.YEARLY) {
        if (day.year < start.year) return false
        return yearlyOccurrence(start, day.year).toLocalDate() == day
    }
    return start.toLocalDate() == day
}

/** Récurrence d'une tâche (colonne `recurrence` : 'none' | 'daily' | 'weekly' | 'monthly'). */
enum class TaskRecurrence(val wire: String, val unitLabel: String) {
    NONE("none", "Ne se répète pas"),
    DAILY("daily", "Jour(s)"),
    WEEKLY("weekly", "Semaine(s)"),
    MONTHLY("monthly", "Mois");

    companion object {
        fun fromWire(value: String?): TaskRecurrence = entries.firstOrNull { it.wire == value } ?: NONE
    }
}

/** « Tous les 2 jours », « Toutes les 3 semaines », « Tous les mois »... */
fun taskRecurrenceLabel(recurrence: TaskRecurrence, interval: Int): String = when (recurrence) {
    TaskRecurrence.DAILY -> if (interval <= 1) "Tous les jours" else "Tous les $interval jours"
    TaskRecurrence.WEEKLY -> if (interval <= 1) "Toutes les semaines" else "Toutes les $interval semaines"
    TaskRecurrence.MONTHLY -> if (interval <= 1) "Tous les mois" else "Tous les $interval mois"
    TaskRecurrence.NONE -> "Ne se répète pas"
}

/** Catégories de dépense (valeur stockée -> libellé). */
val EXPENSE_CATEGORY_LABELS: Map<String, String> = linkedMapOf(
    "courses" to "Courses",
    "logement" to "Logement",
    "sorties" to "Sorties",
    "voyage" to "Voyage",
    "cadeaux" to "Cadeaux",
    "autre" to "Autre",
)

val EXPENSE_CATEGORIES: List<String> = EXPENSE_CATEGORY_LABELS.keys.toList()
