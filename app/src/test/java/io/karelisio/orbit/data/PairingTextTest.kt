package io.karelisio.orbit.data

import io.karelisio.orbit.data.api.ApiException
import io.karelisio.orbit.data.prefs.SessionStore
import io.karelisio.orbit.data.prefs.WennTokenStore
import io.karelisio.orbit.ui.OFFLINE_MESSAGE
import io.karelisio.orbit.ui.pairingErrorMessage
import io.karelisio.orbit.ui.sanitizePairCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PairingTextTest {
    @Test
    fun pairingErrorsAreReadable() {
        assertEquals("Code invalide ou expiré. Demande un nouveau code.", pairingErrorMessage(ApiException(404, "x")))
        assertEquals("Trop d’essais. Réessaie dans 10 minutes.", pairingErrorMessage(ApiException(429, "x")))
        assertEquals(OFFLINE_MESSAGE, pairingErrorMessage(ApiException(0, "timeout")))
        assertEquals("Erreur interne", pairingErrorMessage(ApiException(500, "Erreur interne")))
    }

    @Test
    fun codeInputKeepsSixDigits() {
        assertEquals("123456", sanitizePairCode("12 34-56 78"))
        assertEquals("", sanitizePairCode("abc"))
        assertEquals("123456", SessionStore.normalizePairCode(" 123 456 "))
        assertNull(SessionStore.normalizePairCode("12345"))
        assertNull(SessionStore.normalizePairCode("12345a"))
    }

    @Test
    fun wennTokenShape() {
        assertTrue(WennTokenStore.isWennToken("orb_x1"))
        assertFalse(WennTokenStore.isWennToken("orb_"))
        assertFalse(WennTokenStore.isWennToken("wenn_x1"))
    }
}
