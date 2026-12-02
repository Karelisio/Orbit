@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.karelisio.orbit.ui.tasks

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import io.karelisio.orbit.ui.components.AnimatedCheck
import io.karelisio.orbit.ui.components.rememberToggleHaptic

/**
 * Tâches à faire d'une carte (Accueil, jour du calendrier) : la case se
 * transforme en coche, la ligne se replie avec un ressort puis quitte la
 * liste. Trait entre deux lignes, replié avec la sienne.
 */
@Composable
fun TaskCheckRows(rows: List<TaskRowUi>, onToggle: (TaskRowUi) -> Unit) {
    val haptic = rememberToggleHaptic()
    val motion = MaterialTheme.motionScheme
    Column {
        rows.forEachIndexed { index, row ->
            key(row.task.id) {
                AnimatedVisibility(
                    visible = !row.leaving,
                    enter = expandVertically(motion.defaultSpatialSpec(), expandFrom = Alignment.Top) + fadeIn(motion.defaultEffectsSpec()),
                    exit = shrinkVertically(motion.defaultSpatialSpec(), shrinkTowards = Alignment.Top) + fadeOut(motion.fastEffectsSpec())
                ) {
                    Column {
                        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        TaskCheckRow(row) {
                            haptic(!row.checked)
                            onToggle(row)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TaskCheckRow(row: TaskRowUi, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = row.checked, role = Role.Checkbox, onValueChange = { onToggle() })
            .heightIn(min = 56.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AnimatedCheck(checked = row.checked, onCheckedChange = null)
        Text(
            row.task.title,
            style = MaterialTheme.typography.bodyLarge,
            textDecoration = if (row.checked) TextDecoration.LineThrough else null,
            color = if (row.checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).padding(end = 12.dp)
        )
    }
}
