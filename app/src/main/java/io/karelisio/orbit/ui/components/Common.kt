@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.karelisio.orbit.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import io.karelisio.orbit.ui.theme.LocalAnimationsEnabled
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow

/** Affiche en snackbar les messages ponctuels d'un ViewModel. */
@Composable
fun CollectMessages(messages: Flow<String>, snackbarHostState: SnackbarHostState) {
    LaunchedEffect(messages, snackbarHostState) {
        messages.collect { snackbarHostState.showSnackbar(it) }
    }
}

/** Dialogue de confirmation (action destructrice en couleur d'erreur). */
@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(shapes = ButtonDefaults.shapes(), onClick = onConfirm) {
                Text(confirmLabel, color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text("Annuler") }
        }
    )
}

/** Titre de section (« Prochains événements »...). */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.semantics { heading() }
    )
}

/** Forme Material expressive pleine, contenu centré (badge d'une carte). */
@Composable
fun ShapeBadge(
    polygon: RoundedPolygon,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    content: @Composable () -> Unit = {}
) {
    val shape = polygon.toShape()
    Box(
        modifier = modifier.size(size).background(color, shape),
        contentAlignment = Alignment.Center
    ) { content() }
}

/** Pastille ronde d'une couleur (événement, règles). [outlined] : simple contour (règles prévues). */
@Composable
fun Dot(color: Color, modifier: Modifier = Modifier, size: Dp = 8.dp, outlined: Boolean = false) {
    val base = modifier.size(size)
    Box(
        if (outlined) base.border(1.5.dp, color, CircleShape) else base.background(color, CircleShape)
    )
}

/**
 * Encarts d'un écran sous la barre flottante : haut et côtés seulement, le
 * bas étant laissé au contenu défilant (voir LocalBottomBarSpace).
 */
@Composable
fun screenInsets(): WindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)

/** Titre d'un écran d'onglet (« Tâches »…), avec une ligne d'info facultative. */
@Composable
fun ScreenHeader(title: String, modifier: Modifier = Modifier, subtitle: String? = null) {
    Column(modifier.padding(horizontal = 4.dp, vertical = 8.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.headlineMediumEmphasized,
            modifier = Modifier.semantics { heading() }
        )
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Carte de liste (lignes séparées par des traits). */
@Composable
fun ListCard(content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) { content() }
}

/** Texte d'état vide (« Aucune tâche… »). */
@Composable
fun EmptyText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(vertical = 4.dp, horizontal = 4.dp)
    )
}

private val GROUP_OUTER = 24.dp
private val GROUP_INNER = 6.dp

/**
 * Forme d'un élément d'une liste segmentée (Material 3 Expressive) : grands
 * arrondis aux extrémités du groupe, petits entre deux éléments.
 */
fun groupedItemShape(index: Int, count: Int): Shape {
    val top = if (index == 0) GROUP_OUTER else GROUP_INNER
    val bottom = if (index == count - 1) GROUP_OUTER else GROUP_INNER
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

/**
 * Apparition en cascade d'une liste : seuls les éléments présents dans les
 * premiers instants de l'écran s'animent (pas ceux qui reviennent au
 * défilement), et rien si les animations sont supprimées.
 */
class Cascade internal constructor() {
    internal var settled = false
}

@Composable
fun rememberCascade(): Cascade {
    val cascade = remember { Cascade() }
    LaunchedEffect(cascade) {
        delay(CASCADE_WINDOW_MS)
        cascade.settled = true
    }
    return cascade
}

/** Élément d'une liste en cascade : fondu + montée, décalé selon [index]. */
@Composable
fun CascadeItem(index: Int, cascade: Cascade, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val animate = LocalAnimationsEnabled.current && !cascade.settled
    val progress = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(progress) {
        if (progress.value < 1f) {
            progress.animateTo(
                1f,
                tween(CASCADE_DURATION_MS, delayMillis = index.coerceAtMost(CASCADE_MAX_STEPS) * CASCADE_STEP_MS, easing = LinearOutSlowInEasing)
            )
        }
    }
    Box(
        modifier.graphicsLayer {
            alpha = progress.value
            translationY = (1f - progress.value) * CASCADE_SHIFT.toPx()
        }
    ) { content() }
}

private const val CASCADE_WINDOW_MS = 700L
private const val CASCADE_DURATION_MS = 320
private const val CASCADE_STEP_MS = 40
private const val CASCADE_MAX_STEPS = 8
private val CASCADE_SHIFT = 24.dp
