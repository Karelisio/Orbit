package io.karelisio.orbit.deeplink

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeepLinksTest {
    @Test
    fun readsTheCalendarDate() {
        assertEquals(LocalDate.of(2026, 12, 24), calendarDateFromLink("io.karelisio.orbit://calendar?date=2026-12-24"))
        assertEquals(LocalDate.of(2028, 2, 29), calendarDateFromLink("io.karelisio.orbit://calendar?x=1&date=2028-02-29"))
        assertEquals(LocalDate.of(2026, 1, 5), calendarDateFromLink("IO.KARELISIO.ORBIT://calendar?date=2026%2D01%2D05"))
    }

    @Test
    fun ignoresInvalidLinks() {
        assertNull(calendarDateFromLink(null))
        assertNull(calendarDateFromLink(""))
        assertNull(calendarDateFromLink("io.karelisio.orbit://calendar"))
        assertNull(calendarDateFromLink("io.karelisio.orbit://calendar?date="))
        assertNull(calendarDateFromLink("io.karelisio.orbit://calendar?date=2026-02-30"))
        assertNull(calendarDateFromLink("io.karelisio.orbit://calendar?date=2026-2-3"))
        assertNull(calendarDateFromLink("io.karelisio.orbit://calendar?date=demain"))
        assertNull(calendarDateFromLink("io.karelisio.orbit://tasks?date=2026-12-24"))
        assertNull(calendarDateFromLink("https://calendar?date=2026-12-24"))
        assertNull(calendarDateFromLink("io.karelisio.orbit://calendar?date=2026-12-24 %"))
        assertNull(calendarDateFromLink("pas une url ::"))
    }

    @Test
    fun linkRoundTrips() {
        val date = LocalDate.of(2027, 3, 9)
        assertEquals("io.karelisio.orbit://calendar?date=2027-03-09", calendarLink(date))
        assertEquals(date, calendarDateFromLink(calendarLink(date)))
    }

    @Test
    fun eachRequestIsHandledOncePerConsumer() {
        val requests = CalendarOpenRequests()
        requests.request(LocalDate.of(2026, 12, 24))
        val first = requests.latest.value!!
        assertTrue(requests.claimNavigation(first))
        assertFalse(requests.claimNavigation(first))
        // La sélection est indépendante de la navigation.
        assertTrue(requests.claimSelection(first))
        assertFalse(requests.claimSelection(first))

        // Même jour demandé à nouveau : nouvelle demande, traitée à nouveau.
        requests.request(LocalDate.of(2026, 12, 24))
        val second = requests.latest.value!!
        assertTrue(second.id > first.id)
        assertTrue(requests.claimSelection(second))
        // Une demande plus ancienne ne repasse jamais.
        assertFalse(requests.claimSelection(first))

        requests.clear()
        assertNull(requests.latest.value)
    }
}
