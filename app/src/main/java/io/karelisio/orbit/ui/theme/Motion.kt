package io.karelisio.orbit.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect

/**
 * Animations décoratives permises (faux si « Supprimer les animations » /
 * échelle d'animation à 0). Fourni par [OrbitTheme] ; Compose rend déjà ses
 * propres animations instantanées dans ce cas : ce drapeau couvre le reste
 * (formes qui morphent en boucle, défilements animés du calendrier).
 */
val LocalAnimationsEnabled = compositionLocalOf { true }

private fun animationsDisabled(context: Context): Boolean =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

/** Lit le réglage système, relu à chaque retour dans l'appli (ON_RESUME). */
@Composable
internal fun rememberSystemAnimationsEnabled(): Boolean {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(!animationsDisabled(context)) }
    LifecycleResumeEffect(context) {
        enabled = !animationsDisabled(context)
        onPauseOrDispose {}
    }
    return enabled
}
