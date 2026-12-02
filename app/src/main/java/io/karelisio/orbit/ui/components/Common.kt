@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.karelisio.orbit.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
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
