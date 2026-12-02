package io.karelisio.orbit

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
}
