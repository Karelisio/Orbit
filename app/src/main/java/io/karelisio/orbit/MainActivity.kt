package io.karelisio.orbit

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.karelisio.orbit.ui.LocalAppContainer
import io.karelisio.orbit.ui.home.ProvisionalHomeScreen
import io.karelisio.orbit.ui.pairing.PairingScreen
import io.karelisio.orbit.ui.theme.OrbitTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as OrbitApp).container
        setContent {
            CompositionLocalProvider(LocalAppContainer provides container) {
                OrbitTheme {
                    val session by container.sessionStore.session.collectAsStateWithLifecycle()
                    if (session == null) PairingScreen() else ProvisionalHomeScreen()
                }
            }
        }
    }
}
