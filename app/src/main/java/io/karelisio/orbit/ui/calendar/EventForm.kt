package io.karelisio.orbit.ui.calendar

import io.karelisio.orbit.data.model.OrbitEvent
import io.karelisio.orbit.data.model.isoTimestamp
import io.karelisio.orbit.data.model.recurrenceKind
import io.karelisio.orbit.data.repo.EventDraft
import io.karelisio.orbit.logic.EventRecurrence
import io.karelisio.orbit.logic.parseTimestamp
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Catégorie dont le choix coche d'office la récurrence annuelle (comme le web). */
const val BIRTHDAY_CATEGORY = "Anniversaire"

/** Heure de début d'un nouvel événement (comme le web : 9 h). */
val DEFAULT_START_TIME: LocalTime = LocalTime.of(9, 0)

/**
 * Saisie de l'EventSheet (portage de src/components/EventSheet.tsx) : dates
 * en heure locale, converties en ISO UTC à l'enregistrement. Kotlin pur.
 */
data class EventForm(
    val title: String = "",
    val description: String = "",
    val location: String = "",
    val category: String = "Autre",
    val start: LocalDateTime,
    val allDay: Boolean = false,
    val hasEnd: Boolean = false,
    val end: LocalDateTime? = null,
    val yearly: Boolean = false,
    /** Id du membre assigné ; null = Ensemble. */
    val assignedTo: String? = null,
    val reminders: List<Int> = emptyList(),
) {
    /** Choisir « Anniversaire » coche la récurrence annuelle (jamais l'inverse). */
    fun selectCategory(name: String): EventForm = copy(category = name, yearly = yearly || name == BIRTHDAY_CATEGORY)

    /** Heure de fin activée sans fin connue : une heure après le début. */
    fun withHasEnd(checked: Boolean): EventForm =
        copy(hasEnd = checked, end = if (checked && end == null) start.plusHours(1) else end)

    fun toggleReminder(minutes: Int): EventForm =
        copy(reminders = if (minutes in reminders) reminders - minutes else reminders + minutes)

    /** Rappel personnalisé : ajouté une seule fois, liste triée. */
    fun addReminder(minutes: Int): EventForm =
        if (minutes <= 0 || minutes in reminders) this else copy(reminders = (reminders + minutes).sorted())

    /** Brouillon prêt pour OrbitRepository, ou le message d'erreur à afficher. */
    fun toDraft(categoryColor: (String) -> String?, zone: ZoneId = ZoneId.systemDefault()): Result<EventDraft> {
        if (title.isBlank()) return Result.failure(IllegalArgumentException(MISSING_FIELDS))
        val endValue = end?.takeIf { hasEnd }
        if (endValue != null && !endValue.isAfter(start)) return Result.failure(IllegalArgumentException(END_BEFORE_START))
        return Result.success(
            EventDraft(
                title = title.trim(),
                description = description.trim().ifEmpty { null },
                location = location.trim().ifEmpty { null },
                category = category,
                color = categoryColor(category),
                startsAt = isoTimestamp(start.atZone(zone).toInstant()),
                endsAt = endValue?.let { isoTimestamp(it.atZone(zone).toInstant()) },
                allDay = allDay,
                reminderMinutesBefore = reminders,
                assignedTo = assignedTo,
                recurrence = if (yearly) EventRecurrence.YEARLY else EventRecurrence.NONE
            )
        )
    }

    companion object {
        const val MISSING_FIELDS = "Titre et date sont obligatoires"
        const val END_BEFORE_START = "La fin doit être après le début"

        /** Nouvel événement le jour [date], à 9 h. */
        fun newOn(date: LocalDate): EventForm = EventForm(start = date.atTime(DEFAULT_START_TIME))

        /** Formulaire d'un événement existant (dates relues en heure locale). */
        fun fromEvent(event: OrbitEvent, zone: ZoneId = ZoneId.systemDefault()): EventForm {
            val start = parseTimestamp(event.startsAt)?.atZone(zone)?.toLocalDateTime()
                ?: LocalDate.now(zone).atTime(DEFAULT_START_TIME)
            val end = parseTimestamp(event.endsAt)?.atZone(zone)?.toLocalDateTime()
            return EventForm(
                title = event.title,
                description = event.description.orEmpty(),
                location = event.location.orEmpty(),
                category = event.category,
                start = start,
                allDay = event.allDay,
                hasEnd = end != null,
                end = end,
                yearly = event.recurrenceKind == EventRecurrence.YEARLY,
                assignedTo = event.assignedTo,
                reminders = event.reminderMinutesBefore,
            )
        }
    }
}
