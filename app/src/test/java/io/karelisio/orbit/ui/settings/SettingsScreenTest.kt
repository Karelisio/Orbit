package io.karelisio.orbit.ui.settings

import android.app.Application
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import io.karelisio.orbit.crash.CrashLog
import io.karelisio.orbit.crash.CrashReport
import io.karelisio.orbit.crash.CrashReportFormat
import io.karelisio.orbit.data.AppContainer
import io.karelisio.orbit.data.prefs.SessionStore
import io.karelisio.orbit.data.prefs.SpaceStore
import io.karelisio.orbit.data.prefs.WennTokenStore
import io.karelisio.orbit.ui.LocalAppContainer
import io.karelisio.orbit.ui.theme.OrbitTheme
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.util.Collections
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Écran Réglages rendu avec le vrai [AppContainer], dans les états d'une
 * installation reprise de la 1.1.1 (session présente, espace éventuellement
 * absent, Wenn relié ou non, fermeture brutale enregistrée ou non) : aucune
 * exception, ni pendant la composition ni dans les coroutines du ViewModel.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SettingsScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val uncaught = Collections.synchronizedList(mutableListOf<Throwable>())
    private var previousHandler: Thread.UncaughtExceptionHandler? = null
    private var previousProxy: ProxySelector? = null

    @Before
    fun setUp() {
        previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, error -> uncaught += error }
        // Hors ligne : le rafraîchissement de l'espace (GET /me) échoue tout de
        // suite au lieu d'appeler le vrai Worker avec un faux jeton.
        previousProxy = ProxySelector.getDefault()
        ProxySelector.setDefault(object : ProxySelector() {
            override fun select(uri: URI?) = listOf(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", 9)))
            override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) = Unit
        })
    }

    @After
    fun tearDown() {
        Thread.setDefaultUncaughtExceptionHandler(previousHandler)
        ProxySelector.setDefault(previousProxy)
    }

    @Test fun ownerWithSpace() = render(role = "owner", space = true, wenn = true, crash = false)

    @Test fun partnerWithSpace() = render(role = "partner", space = true, wenn = false, crash = false)

    @Test fun migratedWithoutSpace() = render(role = "partner", space = false, wenn = true, crash = false)

    @Test fun ownerWithoutSpaceWithCrash() = render(role = "owner", space = false, wenn = false, crash = true)

    @Test fun partnerWithSpaceAndCrash() = render(role = "partner", space = true, wenn = true, crash = true)

    private fun render(role: String, space: Boolean, wenn: Boolean, crash: Boolean) {
        prefs(SessionStore.PREFS_NAME).edit()
            .putString("token", "jeton-session")
            .putString("member_id", "m1")
            .putString("household_id", "h1")
            .putString("role", role)
            .putBoolean("migrated_from_capacitor", true)
            .commit()
        if (space) {
            prefs(SpaceStore.PREFS_NAME).edit().putString(
                "space",
                """{"member_id":"m1","role":"$role","couple":{"id":"h1","name":"Nous","together_since":"2021-06-12",""" +
                    """"created_at":"2024-01-01","owner_id":"m1","partner_id":null}}"""
            ).commit()
        }
        if (wenn) prefs(WennTokenStore.PREFS_NAME).edit().putString("token", "orb_abc123").commit()
        if (crash) {
            val file = CrashLog.file(context)
            file.parentFile?.mkdirs()
            file.writeText(CrashReportFormat.format(CrashReport(1_700_000_000_000L, "2.0.0", "main", "java.lang.IllegalStateException: test")))
        }
        val container = AppContainer(context)

        compose.setContent {
            CompositionLocalProvider(LocalAppContainer provides container) {
                OrbitTheme(dark = false, preferThemeImage = false, themeSeed = null) {
                    SettingsScreen(onBack = {})
                }
            }
        }
        compose.waitForIdle()
        // Laisse les lectures disque (Dispatchers.IO) du ViewModel se terminer.
        repeat(20) {
            Thread.sleep(25)
            compose.waitForIdle()
        }

        assertEquals(emptyList<Throwable>(), uncaught.toList())
        compose.onNodeWithText("Réglages").assertExists()
        if (space) compose.onNodeWithText("Nous · ${if (role == "owner") "titulaire" else "partenaire"}").assertExists()
        if (crash) {
            assertTrue(compose.onAllNodesWithText("IllegalStateException", substring = true).fetchSemanticsNodes().isNotEmpty())
        }
    }

    private fun prefs(name: String) = context.getSharedPreferences(name, Context.MODE_PRIVATE)
}
