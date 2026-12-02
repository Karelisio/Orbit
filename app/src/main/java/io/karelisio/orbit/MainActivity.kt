package io.karelisio.orbit

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.animation.PathInterpolator
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.splashscreen.SplashScreenViewProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.karelisio.orbit.deeplink.calendarDateFromLink
import io.karelisio.orbit.ui.LocalAppContainer
import io.karelisio.orbit.ui.LocalSplashGate
import io.karelisio.orbit.ui.OrbitRoot
import io.karelisio.orbit.ui.SplashGate
import io.karelisio.orbit.ui.theme.OrbitTheme
import io.karelisio.orbit.ui.theme.systemAnimationsDisabled

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        val splashGate = SplashGate(SystemClock.uptimeMillis())
        // Recréation (rotation…) : contenu déjà en mémoire, pas de splash prolongé.
        if (savedInstanceState != null) splashGate.markReady()
        splash.setKeepOnScreenCondition { splashGate.keepOnScreen(SystemClock.uptimeMillis()) }
        splash.setOnExitAnimationListener(::animateSplashExit)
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
            CompositionLocalProvider(LocalAppContainer provides container, LocalSplashGate provides splashGate) {
                OrbitTheme(dark = dark, preferThemeImage = preferThemeImage, themeSeed = themeSeed) {
                    OrbitRoot()
                }
            }
        }
    }

    /**
     * Sortie du splash : une fois les astres rejoints, l'icône grossit et
     * s'estompe pendant que le fond s'efface (rien si les animations sont
     * supprimées). Toute erreur (vue d'icône absente chez certains
     * constructeurs) retire simplement le splash.
     */
    private fun animateSplashExit(provider: SplashScreenViewProvider) {
        if (systemAnimationsDisabled(this)) {
            provider.remove()
            return
        }
        try {
            // Laisse l'icône animée finir (attente plafonnée).
            val iconEnd = provider.iconAnimationStartMillis + provider.iconAnimationDurationMillis
            val wait = (iconEnd - SystemClock.uptimeMillis()).coerceIn(0L, SPLASH_MAX_ICON_WAIT_MS)
            val interpolator = PathInterpolator(0.3f, 0f, 0.8f, 0.15f)
            provider.iconView.animate()
                .setStartDelay(wait)
                .scaleX(1.6f)
                .scaleY(1.6f)
                .alpha(0f)
                .setInterpolator(interpolator)
                .setDuration(SPLASH_EXIT_MS)
                .start()
            provider.view.animate()
                .alpha(0f)
                .setStartDelay(wait + SPLASH_EXIT_MS / 3)
                .setDuration(SPLASH_EXIT_MS * 2 / 3)
                .setInterpolator(interpolator)
                .withEndAction { provider.remove() }
                .start()
        } catch (e: RuntimeException) {
            Log.w("Orbit", "Animation de sortie du splash impossible", e)
            provider.remove()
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

    private companion object {
        const val SPLASH_EXIT_MS = 320L
        const val SPLASH_MAX_ICON_WAIT_MS = 600L
    }
}
