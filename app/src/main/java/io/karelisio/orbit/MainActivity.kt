package io.karelisio.orbit

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.karelisio.orbit.deeplink.calendarDateFromLink
import io.karelisio.orbit.ui.LocalAppContainer
import io.karelisio.orbit.ui.OrbitRoot
import io.karelisio.orbit.ui.theme.OrbitTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as OrbitApp).container
        val prefs = container.prefsStore
        // Recréation (rotation, retour après la mort du processus) : Android
        // relivre l'intent d'origine, ce jour a déjà été ouvert.
        handleDeepLink(intent, restored = savedInstanceState != null)
        setContent {
            val themeMode by prefs.themeMode.collectAsStateWithLifecycle()
            val preferThemeImage by prefs.preferThemeImage.collectAsStateWithLifecycle()
            val themeSeed by prefs.themeSeed.collectAsStateWithLifecycle()
            val dark = themeMode.isDark(isSystemInDarkTheme())
            // Icônes des barres système accordées au thème choisi dans Orbit (pas seulement au système).
            DisposableEffect(dark) {
                val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            CompositionLocalProvider(LocalAppContainer provides container) {
                OrbitTheme(dark = dark, preferThemeImage = preferThemeImage, themeSeed = themeSeed) {
                    OrbitRoot()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLink(intent, restored = false)
    }

    /**
     * io.karelisio.orbit://calendar?date=… (tap sur un jour du widget ou sur
     * un rappel) : démarrage à froid (onCreate) comme appli déjà ouverte
     * (onNewIntent, singleTask). Date invalide ou téléphone non appairé :
     * ignoré. L'intent est ensuite consommé (lien retiré) pour ne jamais être
     * rejoué.
     */
    private fun handleDeepLink(intent: Intent?, restored: Boolean) {
        if (intent == null) return
        val date = calendarDateFromLink(intent.dataString) ?: return
        val fromHistory = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        val container = (application as OrbitApp).container
        if (!restored && !fromHistory && container.sessionStore.session.value != null) {
            container.calendarRequests.request(date)
        }
        intent.data = null
    }
}
