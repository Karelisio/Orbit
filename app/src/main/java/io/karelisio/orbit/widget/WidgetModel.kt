package io.karelisio.orbit.widget

import io.karelisio.orbit.data.model.OrbitEvent
import io.karelisio.orbit.data.model.OrbitJournalEntry
import io.karelisio.orbit.data.model.OrbitTask
import io.karelisio.orbit.data.model.timing
import io.karelisio.orbit.logic.WennSummary
import io.karelisio.orbit.logic.eventDisplayColor
import io.karelisio.orbit.logic.eventOccursOnDay
import io.karelisio.orbit.logic.eventTimeLabel
import io.karelisio.orbit.logic.journalTimeLabel
import io.karelisio.orbit.logic.parseTimestamp
import io.karelisio.orbit.logic.periodDaysFromSummary
import io.karelisio.orbit.logic.upcomingOccurrences
import io.karelisio.orbit.ui.calendar.BIRTHDAY_CATEGORY
import io.karelisio.orbit.ui.journal.sortJournal
import io.karelisio.orbit.ui.tasks.TASK_ORDER
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

// États des quatre widgets (portage de WidgetSync.tsx + Orbit*WidgetProvider.java),
// en Kotlin pur et testé : l'interface Glance ne fait qu'afficher ces états.
// Les libellés relatifs (« Demain à 10:00 », « Il y a 3 j ») sont recalculés à
// chaque rendu avec l'heure courante, jamais stockés.

/**
 * Tout ce que les widgets lisent, uniquement depuis Room et les réglages
 * locaux (jamais le réseau). [themeSeed] : couleur de l'image de thème quand
 * elle est préférée sur ce téléphone, sinon null (couleurs système / violet).
 */
data class WidgetSnapshot(
    val paired: Boolean,
    val memberId: String? = null,
    val ownerId: String? = null,
    val partnerId: String? = null,
    val events: List<OrbitEvent> = emptyList(),
    val tasks: List<OrbitTask> = emptyList(),
    val journal: List<OrbitJournalEntry> = emptyList(),
    val summary: WennSummary? = null,
    val showPeriod: Boolean = true,
    val userFontScale: Float = 1f,
    val themeSeed: Int? = null,
)

val NOT_PAIRED_SNAPSHOT = WidgetSnapshot(paired = false)

// --- Police adaptative ------------------------------------------------------

/** Plafond de l'agrandissement automatique (au-delà, le texte déborde). */
const val MAX_HEIGHT_SCALE = 1.6f

/** Hauteurs (dp) pour lesquelles les tailles de texte de base ont été calées. */
const val TASKS_BASELINE_HEIGHT_DP = 60f // ancien minHeight, compteur en 28sp
const val COMBINED_BASELINE_HEIGHT_DP = 40f
const val JOURNAL_BASELINE_HEIGHT_DP = 40f

/**
 * Agrandissement automatique : hauteur accordée par le lanceur / hauteur de
 * base, plancher ×1, plafond ×[MAX_HEIGHT_SCALE] (OrbitWidgetTheme.heightScale).
 */
fun heightScale(grantedHeightDp: Float, baselineHeightDp: Float): Float {
    if (baselineHeightDp <= 0f || grantedHeightDp <= baselineHeightDp) return 1f
    return minOf(grantedHeightDp / baselineHeightDp, MAX_HEIGHT_SCALE)
}

/** Échelle finale du texte : automatique × facteur choisi dans Réglages (Petite/Normale/Grande). */
fun widgetTextScale(grantedHeightDp: Float, baselineHeightDp: Float, userFactor: Float): Float =
    heightScale(grantedHeightDp, baselineHeightDp) * userFactor

// --- Textes communs ---------------------------------------------------------

/** Titre affiché d'un événement : « 🎂 » devant un anniversaire. */
fun widgetEventTitle(event: OrbitEvent): String =
    if (event.category == BIRTHDAY_CATEGORY) "🎂 ${event.title}" else event.title

/** Espaces et retours à la ligne réduits, coupé à [maxLength] caractères (l'ellipse finale reste au widget). */
fun compactText(text: String, maxLength: Int): String =
    text.replace(Regex("\\s+"), " ").trim().take(maxLength)

private fun pendingTasks(tasks: List<OrbitTask>): List<OrbitTask> = tasks.filter { !it.done }.sortedWith(TASK_ORDER)

private fun tasksToDoLabel(count: Int): String = if (count <= 1) "tâche à faire" else "tâches à faire"

/** « Toi » / « Ton/ta partenaire » ; vide sans auteur connu. */
private fun authorLabel(authorId: String?, memberId: String?): String = when {
    authorId == null -> ""
    authorId == memberId -> "Toi"
    else -> "Ton/ta partenaire"
}

// --- Calendrier ---------------------------------------------------------------

/** Pastille « règles » d'un jour : plein = enregistrées dans Wenn, contour = prévues. */
enum class PeriodMark { NONE, RECORDED, PREDICTED }

/** Pastille d'événement dans une case : titre court et couleur (ARGB). */
data class CalendarChip(val title: String, val colorArgb: Int)

data class CalendarDay(
    val date: LocalDate,
    val isToday: Boolean,
    val period: PeriodMark,
    val hasTask: Boolean,
    val chips: List<CalendarChip>,
)

data class CalendarWidgetState(
    val month: YearMonth,
    /** « Décembre 2026 ». */
    val monthLabel: String,
    /**
     * Sous-titre de l'en-tête : « 3 aujourd'hui » / « Rien aujourd'hui »
     * (événements et tâches à faire du jour réel) sur le mois courant,
     * « Revenir à aujourd'hui » sur un autre mois.
     */
    val subtitle: String,
    val isCurrentMonth: Boolean,
    /** Semaines du lundi au dimanche ; null hors du mois (case vide). */
    val weeks: List<List<CalendarDay?>>,
)

/** Pastilles d'événements par case (au-delà, la case n'a plus la place). */
const val MAX_CHIPS_PER_DAY = 2

/** Longueur d'un titre de pastille (case étroite), comme WidgetSync.tsx. */
private const val CHIP_TITLE_LENGTH = 18

private const val FALLBACK_CHIP_COLOR = 0xFF7D5260.toInt()

private val MONTH_LABEL: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.FRENCH)
private val TODAY_LABEL: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH)

/** Sous-titre du calendrier sur un autre mois que le mois courant (le toucher y ramène). */
const val BACK_TO_TODAY = "Revenir à aujourd'hui"

private fun String.capitalized(): String = replaceFirstChar { it.titlecase(Locale.FRENCH) }

/** Couleur « #rrggbb » en ARGB opaque, [fallback] si illisible. */
fun parseHexColor(hex: String?, fallback: Int = FALLBACK_CHIP_COLOR): Int {
    val digits = hex?.trim()?.removePrefix("#") ?: return fallback
    if (digits.length != 6) return fallback
    val rgb = digits.toLongOrNull(16) ?: return fallback
    return (0xFF000000L or rgb).toInt()
}

/** Mois affiché par un widget Calendrier : mois courant décalé de [offset] (flèches ‹ ›). */
fun calendarMonth(today: LocalDate, offset: Int): YearMonth = YearMonth.from(today).plusMonths(offset.toLong())

/**
 * Grille du mois [month] (lundi → dimanche, autant de semaines que nécessaire),
 * aujourd'hui marqué, pastilles de règles (si [WidgetSnapshot.showPeriod]),
 * point « tâche » pour les jours ayant une tâche en attente, et jusqu'à
 * [MAX_CHIPS_PER_DAY] événements par jour (un annuel compte chaque année).
 */
fun calendarWidgetState(data: WidgetSnapshot, month: YearMonth, now: ZonedDateTime): CalendarWidgetState {
    val today = now.toLocalDate()
    val first = month.atDay(1)
    val last = month.atEndOfMonth()
    val periods = if (data.showPeriod) periodDaysFromSummary(data.summary, first, last, today) else null
    val taskDays = data.tasks.asSequence()
        .filter { !it.done }
        .mapNotNull { it.dueDate }
        .toSet()
    val timed = data.events.mapNotNull { event -> event.timing()?.let { event to it } }
        .sortedBy { (_, timing) -> timing.startsAt }

    val leading = first.dayOfWeek.value - DayOfWeek.MONDAY.value
    val weekCount = (leading + month.lengthOfMonth() + 6) / 7
    val weeks = List(weekCount) { week ->
        List(7) { column ->
            val dayOfMonth = week * 7 + column - leading + 1
            if (dayOfMonth < 1 || dayOfMonth > month.lengthOfMonth()) return@List null
            val date = month.atDay(dayOfMonth)
            val period = when {
                periods == null -> PeriodMark.NONE
                date in periods.recorded -> PeriodMark.RECORDED
                date in periods.predicted -> PeriodMark.PREDICTED
                else -> PeriodMark.NONE
            }
            val chips = timed.asSequence()
                .filter { (_, timing) -> eventOccursOnDay(timing, date, now.zone) }
                .take(MAX_CHIPS_PER_DAY)
                .map { (event, _) ->
                    CalendarChip(
                        title = compactText(widgetEventTitle(event), CHIP_TITLE_LENGTH),
                        colorArgb = parseHexColor(eventDisplayColor(event.assignedTo, event.color, data.ownerId, data.partnerId))
                    )
                }
                .toList()
            CalendarDay(
                date = date,
                isToday = date == today,
                period = period,
                hasTask = date.toString() in taskDays,
                chips = chips
            )
        }
    }
    val isCurrentMonth = month == YearMonth.from(today)
    val subtitle = if (isCurrentMonth) {
        val todayCount = timed.count { (_, timing) -> eventOccursOnDay(timing, today, now.zone) } +
            data.tasks.count { !it.done && it.dueDate == today.toString() }
        if (todayCount == 0) "Rien aujourd'hui" else "$todayCount aujourd'hui"
    } else {
        BACK_TO_TODAY
    }
    return CalendarWidgetState(
        month = month,
        monthLabel = MONTH_LABEL.format(month).capitalized(),
        subtitle = subtitle,
        isCurrentMonth = isCurrentMonth,
        weeks = weeks
    )
}

// --- Tâches ---------------------------------------------------------------------

/** Tâche en attente du widget : [id] pour la cocher depuis l'écran d'accueil. */
data class TaskLine(val id: String, val title: String, val due: String?)

data class TasksWidgetState(
    val count: Int,
    /** « 2 restantes », « 1 restante », « Tout est fait ✨ ». */
    val subtitle: String,
    /** Tâches en attente, dans l'ordre de la liste de l'appli. */
    val lines: List<TaskLine>,
)

/** Tâches listées au plus (liste déroulante de la tuile). */
const val MAX_TASK_LINES = 20

/** Message quand tout est fait. */
const val ALL_TASKS_DONE = "Tout est fait ✨"

private val DUE_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.FRENCH)

/** « En retard », « Aujourd'hui », « Demain », « 12 déc. » ; null sans échéance lisible. */
fun taskDueLabel(dueDate: String?, today: LocalDate): String? {
    val due = dueDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
    return when (ChronoUnit.DAYS.between(today, due)) {
        in Long.MIN_VALUE..-1L -> "En retard"
        0L -> "Aujourd'hui"
        1L -> "Demain"
        else -> DUE_DATE.format(due)
    }
}

fun tasksWidgetState(data: WidgetSnapshot, now: ZonedDateTime): TasksWidgetState {
    val pending = pendingTasks(data.tasks)
    val today = now.toLocalDate()
    return TasksWidgetState(
        count = pending.size,
        subtitle = when (pending.size) {
            0 -> ALL_TASKS_DONE
            1 -> "1 restante"
            else -> "${pending.size} restantes"
        },
        lines = pending.take(MAX_TASK_LINES).map { TaskLine(it.id, compactText(it.title, 60), taskDueLabel(it.dueDate, today)) }
    )
}

// --- Fusion -----------------------------------------------------------------------

/** [dateLabel] : sous-titre de l'en-tête, « Jeudi 3 décembre ». */
data class CombinedWidgetState(val dateLabel: String, val eventLine: String, val tasksLine: String, val journalLine: String?)

/** Longueur gardée d'une note (tuile plus grande qu'une pastille), comme WidgetSync.tsx. */
private const val JOURNAL_TEXT_LENGTH = 90

/**
 * Prochain événement (libellé relatif recalculé à `now` : une occurrence
 * terminée cède seule la place à la suivante), tâches en attente, dernière note.
 */
fun combinedWidgetState(data: WidgetSnapshot, now: ZonedDateTime): CombinedWidgetState {
    val next = upcomingOccurrences(data.events, OrbitEvent::timing, now, limit = 1).firstOrNull()
    val eventLine = if (next == null) {
        "📅 Aucun événement à venir"
    } else {
        "📅 ${widgetEventTitle(next.item)} — ${eventTimeLabel(next.occursAt, next.item.allDay, now)}"
    }
    val count = data.tasks.count { !it.done }
    val tasksLine = if (count == 0) "✅ Tout est fait" else "✅ $count ${tasksToDoLabel(count)}"
    val latest = sortJournal(data.journal).firstOrNull()
    return CombinedWidgetState(
        dateLabel = TODAY_LABEL.format(now.toLocalDate()).capitalized(),
        eventLine = eventLine,
        tasksLine = tasksLine,
        journalLine = latest?.let { "📝 " + compactText(it.content, JOURNAL_TEXT_LENGTH) }
    )
}

// --- Journal ------------------------------------------------------------------------

/** [content] null : journal vide. [footer] : « Toi · Il y a 3 j ». */
data class JournalWidgetState(val content: String?, val footer: String)

const val EMPTY_JOURNAL = "Aucune note pour l'instant"

fun journalWidgetState(data: WidgetSnapshot, now: ZonedDateTime): JournalWidgetState {
    val latest = sortJournal(data.journal).firstOrNull() ?: return JournalWidgetState(null, "")
    val time = parseTimestamp(latest.createdAt)?.let { journalTimeLabel(it.atZone(now.zone), now) }.orEmpty()
    val author = authorLabel(latest.authorId, data.memberId)
    return JournalWidgetState(
        content = compactText(latest.content, JOURNAL_TEXT_LENGTH),
        footer = listOf(author, time).filter { it.isNotEmpty() }.joinToString(" · ")
    )
}
