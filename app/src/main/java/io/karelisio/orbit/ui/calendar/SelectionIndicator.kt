@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.karelisio.orbit.ui.calendar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import io.karelisio.orbit.ui.theme.LocalAnimationsEnabled
import io.karelisio.orbit.ui.theme.gridCellCenter
import io.karelisio.orbit.ui.theme.gridPosition
import io.karelisio.orbit.ui.theme.selectionMorph
import io.karelisio.orbit.ui.theme.selectionRotation
import io.karelisio.orbit.ui.theme.travelFraction

/** Taille de la forme du jour sélectionné (et du disque « aujourd'hui »). */
internal val SELECTION_SIZE: Dp = 34.dp

/** Hauteur de la rangée de points « tâche » au-dessus du numéro, dans chaque case. */
internal val TASK_DOTS_HEIGHT: Dp = 6.dp

/** Hauteur d'une case du mois. */
internal val DAY_CELL_HEIGHT: Dp = 56.dp

/** Lobes du cookie de repos (rotation d'un pas de symétrie pendant le trajet). */
private const val REST_LOBES = 9

/**
 * Forme du jour sélectionné d'une page du mois : position en cases
 * (colonne, rangée), animée par ressort d'une case à l'autre, et départ du
 * trajet en cours (pour le morphing). Invisible si le jour n'est pas sur
 * cette page.
 */
@Stable
internal class SelectionIndicator(initial: Offset, visible: Boolean) {
    val position = Animatable(initial, Offset.VectorConverter)
    var from: Offset = initial
    var target: Offset = initial
    var visible by mutableStateOf(visible)
}

@Composable
internal fun rememberSelectionIndicator(selectedIndex: Int): SelectionIndicator {
    val animate = LocalAnimationsEnabled.current
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Offset>()
    val indicator = remember {
        SelectionIndicator(selectedIndex.toCell(), visible = selectedIndex >= 0)
    }
    LaunchedEffect(selectedIndex) {
        if (selectedIndex < 0) {
            indicator.visible = false
            return@LaunchedEffect
        }
        val target = selectedIndex.toCell()
        indicator.target = target
        if (!indicator.visible || !animate) {
            // Jour qui arrive sur la page (changement de mois, « Aujourd'hui ») : posé directement.
            indicator.from = target
            indicator.position.snapTo(target)
            indicator.visible = true
        } else {
            indicator.from = indicator.position.value
            indicator.position.animateTo(target, spec)
        }
    }
    return indicator
}

private fun Int.toCell(): Offset {
    if (this < 0) return Offset.Zero
    val (col, row) = gridPosition(this)
    return Offset(col, row)
}

/**
 * Dessine sous les cases la forme du jour sélectionné : un cookie au repos
 * qui s'arrondit en disque à mi-chemin (morphing androidx.graphics.shapes)
 * et tourne d'un lobe pendant qu'il glisse vers la case visée. Tout est lu
 * au dessin : aucun recomposition pendant le trajet.
 */
internal fun Modifier.drawSelectionIndicator(indicator: SelectionIndicator, color: Color): Modifier = drawWithCache {
    val morph = Morph(MaterialShapes.Cookie9Sided, MaterialShapes.Circle)
    val path = Path()
    val matrix = Matrix()
    val shapeSize = SELECTION_SIZE.toPx()
    val cellWidth = size.width / 7f
    val cellHeight = DAY_CELL_HEIGHT.toPx()
    val yInCell = TASK_DOTS_HEIGHT.toPx() + shapeSize / 2f
    onDrawBehind {
        if (!indicator.visible) return@onDrawBehind
        val now = indicator.position.value
        val from = indicator.from
        val to = indicator.target
        val fraction = travelFraction(from.x, from.y, now.x, now.y, to.x, to.y)
        val (cx, cy) = gridCellCenter(now.x, now.y, cellWidth, cellHeight, yInCell)
        morph.toPath(selectionMorph(fraction), path)
        matrix.reset()
        matrix.scale(shapeSize, shapeSize)
        path.transform(matrix)
        val center = Offset(cx, cy)
        path.translate(center - path.getBounds().center)
        rotate(selectionRotation(fraction, REST_LOBES), pivot = center) { drawPath(path, color) }
    }
}
