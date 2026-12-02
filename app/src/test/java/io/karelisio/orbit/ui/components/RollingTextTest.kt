package io.karelisio.orbit.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class RollingTextTest {
    @Test
    fun digitRunsAreSeparatedFromLetters() {
        assertEquals(listOf("12"), splitDigitRuns("12"))
        assertEquals(listOf("jours,"), splitDigitRuns("jours,"))
        assertEquals(listOf("3", "j"), splitDigitRuns("3j"))
        assertEquals(listOf("a", "10", "b", "2"), splitDigitRuns("a10b2"))
        assertEquals(emptyList<String>(), splitDigitRuns(""))
    }
}
