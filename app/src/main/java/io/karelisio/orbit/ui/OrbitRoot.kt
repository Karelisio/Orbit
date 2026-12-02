package io.karelisio.orbit.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.karelisio.orbit.ui.navigation.OrbitNavHost
import io.karelisio.orbit.ui.onboarding.OnboardingScreen
import io.karelisio.orbit.ui.onboarding.RootScreen
import io.karelisio.orbit.ui.onboarding.rootScreen
import io.karelisio.orbit.ui.onboarding.shouldSkipOnboarding
import io.karelisio.orbit.ui.pairing.PairingScreen
import io.karelisio.orbit.ui.update.UpdateHost

/**
 * Onboarding (installation neuve seulement), puis appairage tant qu'aucune
 * session n'est enregistrée, sinon l'appli (onglets). Les mises à jour sont
 * vérifiées dans tous les cas.
 */
@Composable
fun OrbitRoot() {
    val container = LocalAppContainer.current
    val prefs = container.prefsStore
    val session by container.sessionStore.session.collectAsStateWithLifecycle()
    val onboardingDone by prefs.onboardingDone.collectAsStateWithLifecycle()
    // Fixés au lancement (la reprise Capacitor a lieu dans OrbitApp.onCreate) ;
    // sauvegardé : l'appairage fait pendant l'onboarding ne l'interrompt pas,
    // même après une rotation.
    val sessionAtLaunch = rememberSaveable { container.sessionStore.session.value != null }
    val migrated = remember { container.sessionStore.migratedFromCapacitor }
    LaunchedEffect(Unit) {
        if (shouldSkipOnboarding(sessionAtLaunch, migrated, prefs.onboardingDone.value)) prefs.setOnboardingDone()
    }
    val screen = rootScreen(
        sessionAtLaunch = sessionAtLaunch,
        hasSession = session != null,
        migratedFromCapacitor = migrated,
        onboardingDone = onboardingDone
    )
    // Onboarding / appairage : rien à charger, le splash peut partir. L'appli
    // appairée le libère à la première émission de l'accueil (HomeScreen).
    val splashGate = LocalSplashGate.current
    LaunchedEffect(screen) { if (screen != RootScreen.APP) splashGate?.markReady() }
    Surface(color = MaterialTheme.colorScheme.surface) {
        AnimatedContent(
            targetState = screen,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "root"
        ) { target ->
            when (target) {
                RootScreen.ONBOARDING -> OnboardingScreen(onDone = prefs::setOnboardingDone)
                RootScreen.PAIRING -> PairingScreen()
                RootScreen.APP -> OrbitNavHost()
            }
        }
        UpdateHost(showPrompt = screen != RootScreen.ONBOARDING)
    }
}
