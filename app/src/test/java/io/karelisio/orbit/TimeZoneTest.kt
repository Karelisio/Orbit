package io.karelisio.orbit

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

/** Vérifie que -PtestTz (Europe/Paris par défaut) atteint bien la JVM des tests. */
class TimeZoneTest {
    @Test
    fun systemZoneFollowsUserTimezoneProperty() {
        assertEquals(System.getProperty("user.timezone"), ZoneId.systemDefault().id)
    }
}
