package io.karelisio.orbit.ui

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Garde l'écran de démarrage le temps du premier chargement (accueil lu
 * dans Room, ou écran d'onboarding / d'appairage affiché), plafonné par
 * [MAX_SPLASH_MS] : l'appli s'ouvre sur du contenu, pas sur un écran vide.
 */
class SplashGate(private val startedAt: Long) {
    @Volatile
    var isReady: Boolean = false
        private set

    fun markReady() {
        isReady = true
    }

    /** Vrai tant qu'il faut garder le splash ([now] en ms, même horloge que le départ). */
    fun keepOnScreen(now: Long): Boolean = !isReady && now - startedAt < MAX_SPLASH_MS

    companion object {
        const val MAX_SPLASH_MS = 1_000L
    }
}

/** [SplashGate] de l'activité (null en aperçu / test). */
val LocalSplashGate = staticCompositionLocalOf<SplashGate?> { null }
