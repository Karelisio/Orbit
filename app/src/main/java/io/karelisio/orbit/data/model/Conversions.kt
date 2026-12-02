package io.karelisio.orbit.data.model

import io.karelisio.orbit.logic.EventRecurrence
import io.karelisio.orbit.logic.EventTiming
import io.karelisio.orbit.logic.ExpenseLine
import io.karelisio.orbit.logic.ReminderEvent
import io.karelisio.orbit.logic.TaskRecurrence
import io.karelisio.orbit.logic.parseTimestamp

// Passerelles entités Room -> types de la logique pure (logic/).

/** Dates de l'événement ; null si `starts_at` est illisible. */
fun OrbitEvent.timing(): EventTiming? {
    val start = parseTimestamp(startsAt) ?: return null
    return EventTiming(startsAt = start, allDay = allDay, recurrence = recurrenceKind)
}

val OrbitEvent.recurrenceKind: EventRecurrence get() = EventRecurrence.fromWire(recurrence)

/** Ce qu'il faut pour programmer ses rappels ; null si `starts_at` est illisible. */
fun OrbitEvent.toReminderEvent(): ReminderEvent? =
    timing()?.let { ReminderEvent(id = id, title = title, timing = it, reminderMinutesBefore = reminderMinutesBefore) }

val OrbitTask.recurrenceKind: TaskRecurrence get() = TaskRecurrence.fromWire(recurrence)

fun OrbitExpense.toExpenseLine(): ExpenseLine = ExpenseLine(amount = amount, paidBy = paidBy, category = category)
