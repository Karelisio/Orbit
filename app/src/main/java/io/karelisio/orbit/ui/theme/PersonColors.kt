package io.karelisio.orbit.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.materialkolor.palettes.TonalPalette
import io.karelisio.orbit.logic.FALLBACK_EVENT_COLOR

// Couleurs fixes par personne (titulaire #6750a4, partenaire #006874) et par
// catégorie (« Ensemble ») : la teinte reste la même sur les deux téléphones,
// quel que soit leur thème — seul le ton s'adapte au clair / sombre pour
// rester lisible (palette tonale Material, sans harmonisation au thème).

/** Tons d'une couleur fixe (ARGB) : pastille, fond de puce et texte posé dessus. */
@Immutable
data class PersonTones(val accent: Int, val container: Int, val onContainer: Int)

/** Tons Material : 40 / 90 / 10 en clair, 80 / 30 / 90 en sombre. */
fun personTones(argb: Int, dark: Boolean): PersonTones {
    val palette = TonalPalette.fromInt(argb)
    return if (dark) {
        PersonTones(accent = palette.tone(80), container = palette.tone(30), onContainer = palette.tone(90))
    } else {
        PersonTones(accent = palette.tone(40), container = palette.tone(90), onContainer = palette.tone(10))
    }
}

/** « #rrggbb » (ou « rrggbb ») en ARGB opaque ; la couleur de repli si illisible. */
fun parseHexColor(hex: String?): Int {
    val clean = hex?.trim()?.removePrefix("#")
    val rgb = clean?.takeIf { it.length == 6 }?.toLongOrNull(16)
        ?: FALLBACK_EVENT_COLOR.removePrefix("#").toLong(16)
    return (0xFF000000L or rgb).toInt()
}

/** Tons Compose d'une couleur fixe. */
@Immutable
data class PersonColors(val accent: Color, val container: Color, val onContainer: Color)

/** Couleur fixe « #rrggbb » adaptée au thème courant (clair ou sombre). */
@Composable
fun rememberPersonColors(hex: String?): PersonColors {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return remember(hex, dark) {
        val tones = personTones(parseHexColor(hex), dark)
        PersonColors(Color(tones.accent), Color(tones.container), Color(tones.onContainer))
    }
}
