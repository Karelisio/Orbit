package io.karelisio.orbit.widget

import io.karelisio.orbit.data.model.OrbitEvent
import io.karelisio.orbit.data.model.OrbitJournalEntry
import io.karelisio.orbit.data.model.OrbitTask
import io.karelisio.orbit.logic.OWNER_EVENT_COLOR
import io.karelisio.orbit.logic.WennSummary
import io.karelisio.orbit.logic.day
import io.karelisio.orbit.logic.iso
import io.karelisio.orbit.logic.local
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetModelTest {
    private val stamp = "2026-01-01T00:00:00.000Z"

    private fun event(
        id: String,
        title: String,
        start: java.time.Instant,
        allDay: Boolean = false,
        category: String = "Autre",
        recurrence: String = "none",
        assignedTo: String? = null,
        color: String? = "#79747e",
    ) = OrbitEvent(
        id = id, title = title, startsAt = start.toString(), allDay = allDay, category = category,
        recurrence = recurrence, assignedTo = assignedTo, color = color, createdAt = stamp, updatedAt = stamp
    )

    private fun task(id: String, title: String, due: String? = null, done: Boolean = false, createdAt: String = stamp) =
        OrbitTask(id = id, title = title, dueDate = due, done = done, createdAt = createdAt, updatedAt = stamp)

    private fun note(id: String, content: String, author: String?, createdAt: java.time.Instant) =
        OrbitJournalEntry(id = id, authorId = author, content = content, createdAt = createdAt.toString(), updatedAt = stamp)

    private fun snapshot(
        events: List<OrbitEvent> = emptyList(),
        tasks: List<OrbitTask> = emptyList(),
        journal: List<OrbitJournalEntry> = emptyList(),
        summary: WennSummary? = null,
        showPeriod: Boolean = true,
    ) = WidgetSnapshot(
        paired = true, memberId = "me", ownerId = "her", partnerId = "me",
        events = events, tasks = tasks, journal = journal, summary = summary, showPeriod = showPeriod
    )

    // --- Police adaptative ------------------------------------------------------

    @Test
    fun heightScaleHasFloorAndCap() {
        assertEquals(1f, heightScale(30f, 40f), 0f)
        assertEquals(1f, heightScale(40f, 40f), 0f)
        assertEquals(1.5f, heightScale(60f, 40f), 0.0001f)
        assertEquals(MAX_HEIGHT_SCALE, heightScale(400f, 40f), 0f)
        assertEquals(1f, heightScale(100f, 0f), 0f)
    }

    @Test
    fun userFactorComposesWithHeightScale() {
        assertEquals(1.6f * 0.75f, widgetTextScale(200f, JOURNAL_BASELINE_HEIGHT_DP, 0.75f), 0.0001f)
        assertEquals(1.25f, widgetTextScale(40f, COMBINED_BASELINE_HEIGHT_DP, 1.25f), 0.0001f)
        // Tâches : calé sur 60dp, une tuile d'une ligne (40dp) ne réduit rien.
        assertEquals(1f, widgetTextScale(40f, TASKS_BASELINE_HEIGHT_DP, 1f), 0f)
    }

    // --- Calendrier ----------------------------------------------------------------

    @Test
    fun monthGridStartsOnMondayAndMarksToday() {
        val now = local(2026, 12, 3, 10, 0)
        val state = calendarWidgetState(snapshot(), YearMonth.of(2026, 12), now)
        assertEquals("Décembre 2026", state.monthLabel)
        assertEquals("Rien aujourd'hui", state.subtitle)
        assertTrue(state.isCurrentMonth)
        // 1er décembre 2026 = mardi : une case vide devant, 5 semaines.
        assertEquals(5, state.weeks.size)
        assertNull(state.weeks[0][0])
        assertEquals(day(2026, 12, 1), state.weeks[0][1]?.date)
        assertEquals(day(2026, 12, 31), state.weeks[4][3]?.date)
        assertNull(state.weeks[4][4])
        val today = state.weeks.flatten().filterNotNull().filter { it.isToday }
        assertEquals(listOf(day(2026, 12, 3)), today.map { it.date })
    }

    @Test
    fun currentMonthSubtitleCountsTodayEventsAndTasks() {
        val now = local(2026, 12, 3, 10, 0)
        val data = snapshot(
            events = listOf(event("a", "Dentiste", iso(2026, 12, 3, 15)), event("b", "Dîner", iso(2026, 12, 4, 20))),
            tasks = listOf(task("t", "Pain", "2026-12-03"), task("u", "Fait", "2026-12-03", done = true), task("v", "Plus tard", "2026-12-05"))
        )
        assertEquals("2 aujourd'hui", calendarWidgetState(data, YearMonth.of(2026, 12), now).subtitle)
    }

    @Test
    fun otherMonthKeepsRealTodayLabel() {
        val now = local(2026, 12, 3, 10, 0)
        val month = calendarMonth(now.toLocalDate(), 2)
        assertEquals(YearMonth.of(2027, 2), month)
        val state = calendarWidgetState(snapshot(), month, now)
        assertFalse(state.isCurrentMonth)
        assertEquals("Février 2027", state.monthLabel)
        assertEquals(BACK_TO_TODAY, state.subtitle)
        assertTrue(state.weeks.flatten().filterNotNull().none { it.isToday })
        assertEquals(YearMonth.of(2025, 12), calendarMonth(now.toLocalDate(), -12))
    }

    @Test
    fun taskDotOnlyForPendingTasks() {
        val now = local(2026, 12, 3, 10, 0)
        val tasks = listOf(task("a", "Courses", "2026-12-10"), task("b", "Fait", "2026-12-11", done = true))
        val days = calendarWidgetState(snapshot(tasks = tasks), YearMonth.of(2026, 12), now).weeks.flatten().filterNotNull()
        assertEquals(listOf(day(2026, 12, 10)), days.filter { it.hasTask }.map { it.date })
    }

    @Test
    fun periodDotsRecordedAndPredicted() {
        val now = local(2026, 12, 3, 10, 0)
        val summary = WennSummary(
            today = "2026-12-03", phase = "menstruation", cycleDay = 3, nextPeriodStart = "2026-12-29",
            daysUntilNextPeriod = 26, lastPeriodStart = "2026-12-01", averageCycleLength = 28, averagePeriodLength = 5,
            ovulationDate = null, fertileWindowStart = null, fertileWindowEnd = null, updatedAt = null
        )
        val days = calendarWidgetState(snapshot(summary = summary), YearMonth.of(2026, 12), now).weeks.flatten().filterNotNull()
        assertEquals((1..3).map { day(2026, 12, it) }, days.filter { it.period == PeriodMark.RECORDED }.map { it.date })
        assertEquals((29..31).map { day(2026, 12, it) }, days.filter { it.period == PeriodMark.PREDICTED }.map { it.date })

        val hidden = calendarWidgetState(snapshot(summary = summary, showPeriod = false), YearMonth.of(2026, 12), now)
        assertTrue(hidden.weeks.flatten().filterNotNull().all { it.period == PeriodMark.NONE })
    }

    @Test
    fun chipsShowBirthdaysEveryYearAndAtMostTwoPerDay() {
        val now = local(2026, 12, 3, 10, 0)
        val events = listOf(
            event("bday", "Léa", iso(2020, 12, 24), allDay = true, category = "Anniversaire", recurrence = "yearly", color = "#b3261e"),
            event("e1", "Réveillon chez mes parents", iso(2026, 12, 24, 19), assignedTo = "her"),
            event("e2", "Troisième", iso(2026, 12, 24, 22)),
        )
        val day24 = calendarWidgetState(snapshot(events = events), YearMonth.of(2026, 12), now)
            .weeks.flatten().filterNotNull().first { it.date == day(2026, 12, 24) }
        assertEquals(MAX_CHIPS_PER_DAY, day24.chips.size)
        assertEquals("🎂 Léa", day24.chips[0].title)
        assertEquals(0xFFB3261E.toInt(), day24.chips[0].colorArgb)
        // Titre coupé pour une case étroite, couleur de la titulaire assignée.
        assertEquals("Réveillon chez mes", day24.chips[1].title)
        assertEquals(parseHexColor(OWNER_EVENT_COLOR), day24.chips[1].colorArgb)
    }

    @Test
    fun hexColors() {
        assertEquals(0xFF6750A4.toInt(), parseHexColor("#6750a4"))
        assertEquals(0xFF006874.toInt(), parseHexColor("006874"))
        assertEquals(0xFF7D5260.toInt(), parseHexColor("rouge"))
        assertEquals(0xFF7D5260.toInt(), parseHexColor(null))
    }

    // --- Tâches ------------------------------------------------------------------------

    @Test
    fun pendingTasksCountOrderAndDueLabels() {
        val now = local(2026, 12, 3, 10, 0)
        val tasks = listOf(
            task("none", "Sans échéance"),
            task("late", "En retard", "2026-12-01"),
            task("done", "Faite", "2026-12-02", done = true),
            task("tomorrow", "Demain", "2026-12-04"),
            task("later", "Plus tard", "2026-12-20"),
            task("today", "Aujourd'hui", "2026-12-03"),
        )
        val state = tasksWidgetState(snapshot(tasks = tasks), now)
        assertEquals(5, state.count)
        assertEquals("5 restantes", state.subtitle)
        assertEquals(
            listOf(
                TaskLine("late", "En retard", "En retard"),
                TaskLine("today", "Aujourd'hui", "Aujourd'hui"),
                TaskLine("tomorrow", "Demain", "Demain"),
                TaskLine("later", "Plus tard", "20 déc."),
                TaskLine("none", "Sans échéance", null),
            ),
            state.lines
        )
        val single = tasksWidgetState(snapshot(tasks = listOf(task("a", "Seule"))), now)
        assertEquals("1 restante", single.subtitle)
        assertEquals(0, tasksWidgetState(snapshot(), now).count)
        assertEquals(ALL_TASKS_DONE, tasksWidgetState(snapshot(), now).subtitle)
    }

    // --- Fusion ----------------------------------------------------------------------------

    @Test
    fun combinedMovesToNextEventOnceStarted() {
        val events = listOf(
            event("dentist", "Dentiste", iso(2026, 12, 4, 10)),
            event("dinner", "Dîner", iso(2026, 12, 5, 20, 30)),
        )
        val data = snapshot(events = events)
        assertEquals("📅 Dentiste — Demain à 10:00", combinedWidgetState(data, local(2026, 12, 3, 18, 0)).eventLine)
        assertEquals("📅 Dentiste — Aujourd'hui à 10:00", combinedWidgetState(data, local(2026, 12, 4, 9, 0)).eventLine)
        assertEquals("📅 Dîner — Demain à 20:30", combinedWidgetState(data, local(2026, 12, 4, 10, 1)).eventLine)
        assertEquals("📅 Aucun événement à venir", combinedWidgetState(data, local(2026, 12, 6, 0, 0)).eventLine)
    }

    @Test
    fun combinedAllDayBirthdayStaysUntilEvening() {
        val events = listOf(event("bday", "Léa", iso(2020, 12, 24), allDay = true, category = "Anniversaire", recurrence = "yearly"))
        val data = snapshot(events = events)
        assertEquals("📅 🎂 Léa — Aujourd'hui", combinedWidgetState(data, local(2026, 12, 24, 22, 0)).eventLine)
        assertEquals("📅 🎂 Léa — 24 déc.", combinedWidgetState(data, local(2026, 12, 25, 0, 1)).eventLine)
    }

    @Test
    fun combinedTasksAndJournalLines() {
        val now = local(2026, 12, 3, 10, 0)
        val empty = combinedWidgetState(snapshot(), now)
        assertEquals("Jeudi 3 décembre", empty.dateLabel)
        assertEquals("✅ Tout est fait", empty.tasksLine)
        assertNull(empty.journalLine)

        val data = snapshot(
            tasks = listOf(task("a", "A"), task("b", "B"), task("c", "C", done = true)),
            journal = listOf(
                note("old", "Ancienne", "her", iso(2026, 11, 1)),
                note("new", "Merci  pour\ncette journée", "me", iso(2026, 12, 2)),
            )
        )
        val state = combinedWidgetState(data, now)
        assertEquals("✅ 2 tâches à faire", state.tasksLine)
        assertEquals("📝 Merci pour cette journée", state.journalLine)
        assertEquals("✅ 1 tâche à faire", combinedWidgetState(snapshot(tasks = listOf(task("a", "A"))), now).tasksLine)
    }

    // --- Journal ------------------------------------------------------------------------------

    @Test
    fun journalLatestNoteWithAuthorAndRelativeTime() {
        val now = local(2026, 12, 5, 9, 0)
        val mine = journalWidgetState(snapshot(journal = listOf(note("n", "Coucou", "me", iso(2026, 12, 2, 12)))), now)
        assertEquals("Coucou", mine.content)
        assertEquals("Toi · Il y a 3 j", mine.footer)

        val partner = journalWidgetState(snapshot(journal = listOf(note("n", "Bisous", "her", iso(2026, 12, 4, 23)))), now)
        assertEquals("Ton/ta partenaire · Hier", partner.footer)

        val long = "a".repeat(200)
        assertEquals(90, journalWidgetState(snapshot(journal = listOf(note("n", long, "me", iso(2026, 12, 5)))), now).content?.length)

        val empty = journalWidgetState(snapshot(), now)
        assertNull(empty.content)
        assertEquals("", empty.footer)
    }

    @Test
    fun notPairedSnapshotIsEmpty() {
        assertFalse(NOT_PAIRED_SNAPSHOT.paired)
        assertTrue(NOT_PAIRED_SNAPSHOT.events.isEmpty() && NOT_PAIRED_SNAPSHOT.tasks.isEmpty())
    }
}
