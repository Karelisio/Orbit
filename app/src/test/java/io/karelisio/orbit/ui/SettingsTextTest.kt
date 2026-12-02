package io.karelisio.orbit.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsTextTest {
    @Test
    fun countdownRoundsUpAndNeverGoesNegative() {
        assertEquals("10:00", formatCountdown(600_000))
        assertEquals("10:00", formatCountdown(599_001))
        assertEquals("9:59", formatCountdown(599_000))
        assertEquals("0:01", formatCountdown(1))
        assertEquals("0:00", formatCountdown(0))
        assertEquals("0:00", formatCountdown(-5_000))
    }

    @Test
    fun codeIsGroupedByThree() {
        assertEquals("123 456", groupCode("123456"))
        assertEquals("12345", groupCode("12345"))
    }

    @Test
    fun unlinkWarnsAboutUnsentChanges() {
        assertTrue(unlinkMessage(0).startsWith("Délier ce téléphone de l’espace ?"))
        assertTrue(unlinkMessage(1).startsWith("1 modification pas encore envoyée sera perdue"))
        assertTrue(unlinkMessage(3).startsWith("3 modifications pas encore envoyées seront perdues"))
    }

    @Test
    fun leavingNeverTouchesWenn() {
        assertTrue(leaveMessage(owner = true).contains("Wenn"))
        assertTrue(leaveMessage(owner = true).contains("définitivement"))
        assertTrue(leaveMessage(owner = false).contains("Wenn"))
    }

    @Test
    fun deletionNeedsTheTypedWord() {
        assertTrue(isDeleteConfirmation(" supprimer "))
        assertTrue(isDeleteConfirmation("SUPPRIMER"))
        assertFalse(isDeleteConfirmation("supprime"))
        assertFalse(isDeleteConfirmation(""))
    }
}
