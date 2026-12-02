package io.karelisio.orbit.logic

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CycleSummaryTest {
    // Prédiction des règles

    @Test
    fun projectionCoversFollowingMonths() {
        val predicted = predictedPeriodDatesUntil(day(2026, 8, 24), 28, 4, day(2026, 11, 30))
        assertTrue("cycle suivant", day(2026, 8, 24) in predicted)
        assertTrue("mois d'après", day(2026, 9, 21) in predicted)
        assertTrue("encore le mois d'après", day(2026, 10, 19) in predicted)
        assertTrue("et le suivant", day(2026, 11, 16) in predicted)
        assertFalse("s'arrête après la durée des règles", day(2026, 8, 28) in predicted)
    }

    @Test
    fun noPredictionWithoutExpectedDate() {
        assertEquals(0, predictedPeriodDatesUntil(null, 28, 5, day(2027, 1, 1)).size)
    }

    @Test
    fun noInfiniteLoopOnFarRange() {
        assertTrue(predictedPeriodDatesUntil(day(2026, 8, 24), 28, 4, day(2200, 1, 1)).size <= 24 * 4)
    }

    // Résumé Wenn : règles de 4 jours depuis le 27/7, cycle de 28 jours, prochaines le 24/8.

    private fun summary(
        today: String = "2026-07-28",
        lastPeriodStart: String? = "2026-07-27",
        nextPeriodStart: String? = "2026-08-24",
    ) = WennSummary(
        today = today,
        phase = "menstruation",
        cycleDay = 2,
        nextPeriodStart = nextPeriodStart,
        daysUntilNextPeriod = 27,
        lastPeriodStart = lastPeriodStart,
        averageCycleLength = 28,
        averagePeriodLength = 4,
        ovulationDate = "2026-08-10",
        fertileWindowStart = "2026-08-05",
        fertileWindowEnd = "2026-08-11",
        updatedAt = null,
    )

    @Test
    fun summaryDay_serverPhaseWins() {
        val s = statusFromSummary(summary(), day(2026, 7, 28))
        assertEquals(CyclePhase.REGLES, s.phase)
        assertEquals(2, s.currentCycleDay)
        assertEquals(27, s.daysUntilNextPeriod)
        // vrai flux saisi au-delà de la durée moyenne : le serveur le sait
        assertEquals(CyclePhase.REGLES, statusFromSummary(summary(today = "2026-07-31"), day(2026, 7, 31)).phase)
    }

    @Test
    fun offlineFollowingDays_phaseRecomputed() {
        val s = summary()
        assertEquals(CyclePhase.REGLES, statusFromSummary(s, day(2026, 7, 30)).phase)
        assertEquals(CyclePhase.NORMAL, statusFromSummary(s, day(2026, 7, 31)).phase)
        assertEquals(CyclePhase.NORMAL, statusFromSummary(s, day(2026, 8, 3)).phase)
        assertEquals(CyclePhase.FERTILE, statusFromSummary(s, day(2026, 8, 7)).phase)
        assertEquals(CyclePhase.OVULATION, statusFromSummary(s, day(2026, 8, 10)).phase)
        assertEquals("le jour prévu : pas encore en retard", CyclePhase.NORMAL, statusFromSummary(s, day(2026, 8, 24)).phase)
        val late = statusFromSummary(s, day(2026, 8, 27))
        assertEquals(CyclePhase.RETARD, late.phase)
        assertEquals(-3, late.daysUntilNextPeriod)
    }

    @Test
    fun noData_widgetHidden() {
        assertFalse(statusFromSummary(null, LocalDate.now()).available)
        assertFalse(statusFromSummary(summary(lastPeriodStart = null, nextPeriodStart = null), LocalDate.now()).available)
    }

    @Test
    fun dots_recordedUntilToday_predictedOutlined() {
        val days = periodDaysFromSummary(summary(), day(2026, 7, 1), day(2026, 9, 30), day(2026, 7, 28))
        assertEquals("jamais au-delà d'aujourd'hui", listOf(day(2026, 7, 27), day(2026, 7, 28)), days.recorded.sorted())
        assertTrue(day(2026, 8, 24) in days.predicted && day(2026, 9, 21) in days.predicted)
        assertFalse("pas de projection des règles en cours", day(2026, 7, 29) in days.predicted)
        val later = periodDaysFromSummary(summary(), day(2026, 7, 1), day(2026, 7, 31), day(2026, 8, 5))
        assertEquals(4, later.recorded.size)
        assertEquals("filtré sur la plage", 0, later.predicted.size)
    }
}
