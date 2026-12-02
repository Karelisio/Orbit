package io.karelisio.orbit.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.karelisio.orbit.ui.navigation.OrbitNavHost
import io.karelisio.orbit.ui.pairing.PairingScreen

/** Appairage tant qu'aucune session n'est enregistrée, sinon l'appli (onglets). */
@Composable
fun OrbitRoot() {
    val container = LocalAppContainer.current
    val paired by container.sessionStore.session.collectAsStateWithLifecycle()
    Surface(color = MaterialTheme.colorScheme.surface) {
        AnimatedContent(
            targetState = paired != null,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "root"
        ) { hasSession ->
            if (hasSession) OrbitNavHost() else PairingScreen()
        }
    }
}
