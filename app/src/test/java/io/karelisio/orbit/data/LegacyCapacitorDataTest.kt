package io.karelisio.orbit.data

import io.karelisio.orbit.data.legacy.parseLegacyDevice
import io.karelisio.orbit.data.legacy.parseLegacyWennToken
import io.karelisio.orbit.data.model.Role
import io.karelisio.orbit.data.prefs.Session
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LegacyCapacitorDataTest {
    @Test
    fun parsesDeviceSession() {
        assertEquals(
            Session("tok", "m1", "h1", Role.OWNER),
            parseLegacyDevice("""{"token":"tok","member_id":"m1","household_id":"h1","role":"owner"}""")
        )
        assertEquals(
            Session("tok", "m2", "h1", Role.PARTNER),
            parseLegacyDevice("""{"token":"tok","member_id":"m2","household_id":"h1","role":"partner"}""")
        )
    }

    @Test
    fun missingOrUnknownRoleFallsBackToPartner() {
        assertEquals(Role.PARTNER, parseLegacyDevice("""{"token":"t","member_id":"m","household_id":"h"}""")?.role)
        assertEquals(
            Role.PARTNER,
            parseLegacyDevice("""{"token":"t","member_id":"m","household_id":"h","role":"admin"}""")?.role
        )
    }

    @Test
    fun incompleteOrUnreadableDeviceGivesNothing() {
        assertNull(parseLegacyDevice("""{"token":"tok","member_id":"m1"}"""))
        assertNull(parseLegacyDevice("""{"token":"","member_id":"m1","household_id":"h1"}"""))
        assertNull(parseLegacyDevice("""{"token":42,"member_id":"m1","household_id":"h1"}"""))
        assertNull(parseLegacyDevice("""["tok"]"""))
        assertNull(parseLegacyDevice("n'importe quoi"))
        assertNull(parseLegacyDevice(""))
        assertNull(parseLegacyDevice(null))
    }

    @Test
    fun parsesWennToken() {
        assertEquals("orb_abc123", parseLegacyWennToken("orb_abc123"))
        assertEquals("orb_abc123", parseLegacyWennToken("  orb_abc123\n"))
        assertEquals("orb_abc123", parseLegacyWennToken("\"orb_abc123\""))
    }

    @Test
    fun rejectsWhatIsNotAWennToken() {
        assertNull(parseLegacyWennToken(null))
        assertNull(parseLegacyWennToken(""))
        assertNull(parseLegacyWennToken("orb_"))
        assertNull(parseLegacyWennToken("abc"))
        assertNull(parseLegacyWennToken("orb_ab cd"))
        assertNull(parseLegacyWennToken("\"pas un jeton\""))
    }
}
