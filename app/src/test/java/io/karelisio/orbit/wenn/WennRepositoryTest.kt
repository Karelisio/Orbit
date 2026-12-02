package io.karelisio.orbit.wenn

import io.karelisio.orbit.data.FakeSharedPreferences
import io.karelisio.orbit.data.prefs.WennTokenStore
import io.karelisio.orbit.ui.OFFLINE_MESSAGE
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val SUMMARY = """{"today":"2026-12-02","phase":"luteale","next_period_start":"2026-12-10",
    "last_period_start":"2026-11-13","average_cycle_length":27.6,"average_period_length":4.4}"""

/** Faux client : réponses fixées par route, appels enregistrés. */
private class FakeWennClient : WennClient {
    var summaryResponse = WennResponse(200, SUMMARY)
    var registerResponse = WennResponse(200, "{}")
    val calls = mutableListOf<String>()

    override suspend fun summary(token: String): WennResponse {
        calls += "GET $token"
        return summaryResponse
    }

    override suspend fun register(token: String, fcmToken: String): WennResponse {
        calls += "POST $token $fcmToken"
        return registerResponse
    }

    override suspend fun unregister(token: String, fcmToken: String): WennResponse {
        calls += "DELETE $token $fcmToken"
        return WennResponse(200, "{}")
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class WennRepositoryTest {
    private val client = FakeWennClient()
    private val prefs = FakeSharedPreferences()
    private val tokens = WennTokenStore(prefs)
    private var fcm: String? = "fcm-1"

    private fun TestScope.repository() =
        WennRepository(prefs, tokens, client, fcmToken = { fcm }, scope = backgroundScope)

    @Test
    fun linkKeepsTheTokenOnlyAfterASuccessfulRead() = runTest(UnconfinedTestDispatcher()) {
        val repo = repository()
        assertNull(repo.link("orb_abc"))
        assertEquals("orb_abc", tokens.token.value)
        assertTrue(repo.linked.value)
        // Moyennes décimales arrondies à l'entier le plus proche.
        assertEquals(28, repo.summary.value?.averageCycleLength)
        assertEquals(4, repo.summary.value?.averagePeriodLength)
        assertEquals(listOf("GET orb_abc", "POST orb_abc fcm-1"), client.calls)
        assertNull(repo.problem.value)
    }

    @Test
    fun linkRejectsBadTokensWithoutSavingThem() = runTest(UnconfinedTestDispatcher()) {
        val repo = repository()
        assertEquals(WennMessages.NOT_A_TOKEN, repo.link("abc"))
        assertTrue(client.calls.isEmpty())

        client.summaryResponse = WennResponse(401, """{"error":"unauthorized"}""")
        assertEquals(WennMessages.UNKNOWN_TOKEN, repo.link("orb_revoked"))
        client.summaryResponse = WennResponse(403, null)
        assertEquals(WennMessages.WRONG_TOKEN, repo.link("orb_other"))
        client.summaryResponse = WennResponse(0, null)
        assertEquals(OFFLINE_MESSAGE, repo.link("orb_offline"))
        client.summaryResponse = WennResponse(500, "oups")
        assertEquals(WennMessages.failed(500), repo.link("orb_down"))
        client.summaryResponse = WennResponse(200, "pas un résumé")
        assertEquals(WennMessages.failed(200), repo.link("orb_weird"))

        assertNull(tokens.token.value)
        assertFalse(repo.linked.value)
        assertTrue(client.calls.none { it.startsWith("POST") })
    }

    @Test
    fun revokedTokenClearsTokenAndCache() = runTest(UnconfinedTestDispatcher()) {
        val repo = repository()
        repo.link("orb_abc")
        client.summaryResponse = WennResponse(401, null)
        repo.refresh()
        assertNull(tokens.token.value)
        assertFalse(repo.linked.value)
        assertNull(repo.summary.value)
        assertNull(prefs.getString("summary", null))
        assertEquals(WennMessages.REVOKED, repo.problem.value)
        // Message gardé d'un lancement à l'autre.
        assertEquals(WennMessages.REVOKED, repository().problem.value)
    }

    @Test
    fun wrongRouteKeepsTokenAndCache() = runTest(UnconfinedTestDispatcher()) {
        val repo = repository()
        repo.link("orb_abc")
        client.summaryResponse = WennResponse(403, null)
        repo.refresh()
        assertEquals("orb_abc", tokens.token.value)
        assertEquals("2026-12-10", repo.summary.value?.nextPeriodStart)
        assertEquals(WennMessages.WRONG_TOKEN, repo.problem.value)

        // Lecture réussie ensuite : message retiré.
        client.summaryResponse = WennResponse(200, SUMMARY.replace("2026-12-10", "2026-12-11"))
        repo.refresh()
        assertEquals("2026-12-11", repo.summary.value?.nextPeriodStart)
        assertNull(repo.problem.value)
    }

    @Test
    fun offlineKeepsTheCache() = runTest(UnconfinedTestDispatcher()) {
        val repo = repository()
        repo.link("orb_abc")
        client.summaryResponse = WennResponse(0, null)
        repo.refresh()
        assertEquals("orb_abc", tokens.token.value)
        assertEquals("2026-12-10", repo.summary.value?.nextPeriodStart)
        assertNull(repo.problem.value)
    }

    @Test
    fun fcmTokenIsRegisteredOncePerToken() = runTest(UnconfinedTestDispatcher()) {
        val repo = repository()
        repo.registerFcm("fcm-0")
        assertTrue(client.calls.isEmpty()) // Wenn pas relié
        repo.link("orb_abc")
        repo.registerFcm("fcm-1")
        repo.registerFcm("fcm-2")
        assertEquals(listOf("GET orb_abc", "POST orb_abc fcm-1", "POST orb_abc fcm-2"), client.calls)
    }

    @Test
    fun unlinkRemovesFcmThenForgets() = runTest(UnconfinedTestDispatcher()) {
        val repo = repository()
        repo.link("orb_abc")
        repo.unlink()
        assertEquals("DELETE orb_abc fcm-1", client.calls.last())
        assertNull(tokens.token.value)
        assertNull(prefs.getString("summary", null))
        assertNull(repo.summary.value)
    }
}
