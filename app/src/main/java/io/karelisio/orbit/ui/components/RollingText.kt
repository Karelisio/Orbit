package io.karelisio.orbit.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import io.karelisio.orbit.ui.theme.LocalAnimationsEnabled
import io.karelisio.orbit.ui.theme.firstRollTarget
import io.karelisio.orbit.ui.theme.nextRollTarget
import io.karelisio.orbit.ui.theme.rollFrame

/**
 * Texte dont les nombres roulent comme un compteur mécanique : au premier
 * affichage chaque chiffre part de 0 et monte jusqu'au sien (les unités font
 * un tour de plus), puis roule vers le haut à chaque changement. Les mots
 * passent à la ligne comme un texte normal ; [staticSuffix] suit sans rouler
 * (une date, par exemple). Lu « tel quel » par TalkBack. Texte simple si les
 * animations sont supprimées.
 */
@Composable
fun RollingText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    staticSuffix: String = ""
) {
    val full = if (staticSuffix.isEmpty()) text else "$text $staticSuffix"
    val semantics = modifier.clearAndSetSemantics { contentDescription = full }
    if (!LocalAnimationsEnabled.current) {
        Text(full, style = style, color = color, modifier = semantics)
        return
    }
    // Chiffres à chasse fixe : la largeur ne saute pas pendant le roulement.
    val digitStyle = remember(style) { style.copy(fontFeatureSettings = "tnum") }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val space = remember(digitStyle, density) {
        with(density) { measurer.measure(" ", digitStyle).size.width.toDp() }
    }
    FlowRow(semantics, horizontalArrangement = Arrangement.spacedBy(space)) {
        val words = text.split(' ').filter { it.isNotEmpty() }
        words.forEachIndexed { wordIndex, word ->
            key(wordIndex) { RollingWord(word, digitStyle, color) }
        }
        staticSuffix.split(' ').filter { it.isNotEmpty() }.forEachIndexed { i, word ->
            key(words.size + i) { Text(word, style = style, color = color) }
        }
    }
}

/** Un mot : les suites de chiffres roulent, le reste est du texte simple. */
@Composable
private fun RollingWord(word: String, style: TextStyle, color: Color) {
    val runs = remember(word) { splitDigitRuns(word) }
    Row {
        runs.forEachIndexed { runIndex, run ->
            key(runIndex) {
                if (run.isNotEmpty() && run.all(Char::isDigit)) {
                    Row {
                        run.forEachIndexed { i, c ->
                            val position = run.length - 1 - i
                            key(position) { RollingDigit(c - '0', position, style, color) }
                        }
                    }
                } else {
                    Text(run, style = style, color = color)
                }
            }
        }
    }
}

/** « 12jours, » → [« 12 », « jours, »] : suites de chiffres séparées du reste. */
internal fun splitDigitRuns(word: String): List<String> {
    val runs = mutableListOf<String>()
    val current = StringBuilder()
    word.forEach { c ->
        if (current.isNotEmpty() && current.last().isDigit() != c.isDigit()) {
            runs += current.toString()
            current.clear()
        }
        current.append(c)
    }
    if (current.isNotEmpty()) runs += current.toString()
    return runs
}

@Composable
private fun RollingDigit(digit: Int, position: Int, style: TextStyle, color: Color) {
    val roll = remember { Animatable(0f) }
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(digit) {
        val target = if (first[0]) firstRollTarget(digit, position) else nextRollTarget(roll.value, digit)
        first[0] = false
        roll.animateTo(target, spring(dampingRatio = ROLL_DAMPING, stiffness = Spring.StiffnessVeryLow))
    }
    // Recompose seulement quand le chiffre affiché change, pas à chaque image.
    val current by remember { derivedStateOf { rollFrame(roll.value).current } }
    Box(Modifier.clipToBounds()) {
        // Gabarit invisible : la case garde la taille d'un chiffre.
        Text("0", style = style, modifier = Modifier.alpha(0f))
        Text(
            current.toString(),
            style = style,
            color = color,
            modifier = Modifier.graphicsLayer { translationY = -rollFrame(roll.value).fraction * size.height }
        )
        Text(
            ((current + 1) % 10).toString(),
            style = style,
            color = color,
            modifier = Modifier.graphicsLayer { translationY = (1f - rollFrame(roll.value).fraction) * size.height }
        )
    }
}

/** Léger dépassement en fin de course, comme un rouleau qui se cale. */
private const val ROLL_DAMPING = 0.82f
