@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.karelisio.orbit.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.karelisio.orbit.ui.theme.LOGO_BIG_STAR_RADIUS
import io.karelisio.orbit.ui.theme.LOGO_RING_RADIUS
import io.karelisio.orbit.ui.theme.LOGO_SMALL_STAR_RADIUS
import io.karelisio.orbit.ui.theme.LOGO_STAR_ANGLE
import io.karelisio.orbit.ui.theme.LocalAnimationsEnabled
import io.karelisio.orbit.ui.theme.starCenters
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Zone sûre de l'icône (66 unités sur 108) : le dessin y tient entièrement, comme le logo. */
private const val LOGO_SAFE_ZONE = 66f
private const val RING_STROKE = 2.5f

/**
 * Signature d'Orbit : les deux astres du logo (mêmes proportions que
 * l'icône) tournent l'un autour de l'autre sur leur orbite, puis se
 * rejoignent avec un ressort, se séparent et recommencent après une pause.
 * Purement décoratif (aucune sémantique). Si les animations sont supprimées,
 * le logo reste immobile, astres posés sur l'anneau.
 */
@Composable
fun OrbitingStars(
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    ringColor: Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
    bigStarColor: Color = MaterialTheme.colorScheme.primary,
    smallStarColor: Color = MaterialTheme.colorScheme.tertiary
) {
    val animate = LocalAnimationsEnabled.current
    val angle = remember { Animatable(LOGO_STAR_ANGLE) }
    val separation = remember { Animatable(1f) }
    LaunchedEffect(animate) {
        if (!animate) {
            angle.snapTo(LOGO_STAR_ANGLE)
            separation.snapTo(1f)
            return@LaunchedEffect
        }
        while (true) {
            // Un tour d'orbite qui accélère puis ralentit…
            angle.animateTo(angle.value + 360f, tween(ORBIT_MS, easing = FastOutSlowInEasing))
            // …les astres se rejoignent (ressort rebondi), restent un instant ensemble…
            separation.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow))
            delay(TOGETHER_MS)
            // …puis repartent sur l'anneau en tournant encore un tour.
            coroutineScope {
                launch { angle.animateTo(angle.value + 360f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessVeryLow)) }
                separation.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessLow))
            }
            angle.snapTo(angle.value % 360f)
            delay(PAUSE_MS)
        }
    }
    Canvas(modifier.size(size)) {
        // Lu au dessin seulement : l'animation ne recompose rien.
        val unit = this.size.minDimension / LOGO_SAFE_ZONE
        val c = center
        val s = separation.value
        val ringAlpha = (0.35f + 0.65f * s).coerceIn(0f, 1f)
        drawCircle(
            ringColor.copy(alpha = ringColor.alpha * ringAlpha),
            radius = LOGO_RING_RADIUS * unit,
            center = c,
            style = Stroke(width = RING_STROKE * unit)
        )
        val stars = starCenters(angle.value, s)
        drawCircle(bigStarColor, radius = LOGO_BIG_STAR_RADIUS * unit, center = c + Offset(stars.bigX * unit, stars.bigY * unit))
        drawCircle(smallStarColor, radius = LOGO_SMALL_STAR_RADIUS * unit, center = c + Offset(stars.smallX * unit, stars.smallY * unit))
    }
}

private const val ORBIT_MS = 1_600
private const val TOGETHER_MS = 900L
private const val PAUSE_MS = 2_400L

/** État vide d'une liste (« Aucune tâche… ») : les astres en orbite au-dessus du texte. */
@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = 24.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OrbitingStars(size = 96.dp)
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

/** État vide compact (section de l'Accueil) : petits astres à gauche du texte. */
@Composable
fun CompactEmptyState(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OrbitingStars(size = 48.dp)
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
