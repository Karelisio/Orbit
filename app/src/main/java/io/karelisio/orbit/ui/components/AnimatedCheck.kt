@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.karelisio.orbit.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.karelisio.orbit.ui.theme.LocalAnimationsEnabled

/** Durée du tracé de la coche. */
const val CHECK_DRAW_MS = 250

/**
 * Case à cocher ronde : le disque se remplit puis la coche se trace (trait
 * progressif, [CHECK_DRAW_MS] ms), avec un petit rebond « expressive » au
 * changement. Décocher joue l'animation à l'envers. Avec [onCheckedChange],
 * cible tactile de 48 dp et rôle « case à cocher » ; sans (null), simple
 * visuel dans une ligne déjà cliquable. Tout est lu au dessin : l'animation
 * ne recompose pas la ligne.
 */
@Composable
fun AnimatedCheck(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null
) {
    val animations = LocalAnimationsEnabled.current
    val progress = animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = if (animations) tween(CHECK_DRAW_MS, easing = FastOutSlowInEasing) else snap(),
        label = "check"
    )
    // Rebond à chaque changement (pas à la première composition).
    val bounce = remember { Animatable(1f) }
    val firstRun = remember { booleanArrayOf(true) }
    val pressSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    LaunchedEffect(checked) {
        if (firstRun[0]) {
            firstRun[0] = false
            return@LaunchedEffect
        }
        if (!animations) return@LaunchedEffect
        bounce.animateTo(0.78f, tween(70))
        bounce.animateTo(1f, pressSpec)
    }
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val outline = MaterialTheme.colorScheme.outline
    val interactionSource = remember { MutableInteractionSource() }
    val interactive = if (onCheckedChange != null) {
        Modifier.toggleable(
            value = checked,
            interactionSource = interactionSource,
            indication = ripple(bounded = false, radius = 20.dp),
            role = Role.Checkbox,
            onValueChange = onCheckedChange
        )
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .size(48.dp)
            .then(interactive)
            .then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .size(24.dp)
                .drawWithCache {
                    val s = size.minDimension
                    val stroke = 2.dp.toPx()
                    val check = Path().apply {
                        moveTo(s * 0.27f, s * 0.52f)
                        lineTo(s * 0.43f, s * 0.68f)
                        lineTo(s * 0.74f, s * 0.36f)
                    }
                    val measure = PathMeasure().apply { setPath(check, false) }
                    val length = measure.length
                    val segment = Path()
                    val checkStroke = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    val ring = Stroke(width = stroke)
                    val center = Offset(s / 2f, s / 2f)
                    onDrawBehind {
                        val p = progress.value
                        // Disque : 0 → 40 % ; coche : 30 → 100 %.
                        val fill = (p / 0.4f).coerceIn(0f, 1f)
                        val trace = ((p - 0.3f) / 0.7f).coerceIn(0f, 1f)
                        scale(bounce.value, center) {
                            if (fill < 1f) {
                                drawCircle(outline, radius = s / 2f - stroke / 2f, center = center, style = ring)
                            }
                            if (fill > 0f) {
                                drawCircle(primary, radius = s / 2f * fill, center = center)
                            }
                            if (trace > 0f) {
                                segment.reset()
                                measure.getSegment(0f, length * trace, segment, true)
                                drawPath(segment, onPrimary, style = checkStroke)
                            }
                        }
                    }
                }
        )
    }
}

/**
 * Vibration légère d'une case cochée (ToggleOn) ou décochée (ToggleOff),
 * gardée même quand les animations sont supprimées.
 */
@Composable
fun rememberToggleHaptic(): (checked: Boolean) -> Unit {
    val haptic = LocalHapticFeedback.current
    return remember(haptic) {
        { checked -> haptic.performHapticFeedback(if (checked) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff) }
    }
}
