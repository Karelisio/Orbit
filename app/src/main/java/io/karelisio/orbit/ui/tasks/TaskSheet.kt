@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package io.karelisio.orbit.ui.tasks

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.karelisio.orbit.logic.TaskRecurrence
import io.karelisio.orbit.ui.components.AssigneeGroup
import io.karelisio.orbit.ui.components.ConfirmDialog
import io.karelisio.orbit.ui.components.DateField
import io.karelisio.orbit.ui.components.SectionTitle

/** Création / modification / suppression d'une tâche (portage de TaskSheet.tsx). */
@Composable
fun TaskSheet(
    state: TaskSheetState,
    memberId: String?,
    partnerId: String?,
    partnerHint: String?,
    onChange: ((TaskForm) -> TaskForm) -> Unit,
    onSave: () -> Unit,
    onAskDelete: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val form = state.form
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                if (state.taskId == null) "Nouvelle tâche" else "Modifier la tâche",
                style = MaterialTheme.typography.headlineSmallEmphasized
            )
            OutlinedTextField(
                value = form.title,
                onValueChange = { value -> onChange { it.copy(title = value) } },
                label = { Text("Titre") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = form.notes,
                onValueChange = { value -> onChange { it.copy(notes = value) } },
                label = { Text("Notes (optionnel)") },
                minLines = 2,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth()
            )

            SectionTitle("Pour qui")
            AssigneeGroup(
                assignedTo = form.assignedTo,
                memberId = memberId,
                partnerId = partnerId,
                partnerHint = partnerHint,
                onSelect = { id -> onChange { it.copy(assignedTo = id) } }
            )

            SectionTitle("Échéance")
            DateField(
                label = "Échéance",
                date = form.dueDate,
                placeholder = "Aucune échéance",
                onPick = { date -> onChange { it.copy(dueDate = date) } },
                onClear = { onChange { it.copy(dueDate = null) } }
            )

            SectionTitle("Récurrence")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TaskRecurrence.entries.forEach { option ->
                    FilterChip(
                        selected = form.recurrence == option,
                        onClick = { onChange { it.copy(recurrence = option) } },
                        label = { Text(option.unitLabel) }
                    )
                }
            }
            AnimatedVisibility(visible = form.recurrence != TaskRecurrence.NONE) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        form.recurrenceLabel,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = form.interval.toString(),
                        onValueChange = { text -> onChange { it.withIntervalText(text) } },
                        label = { Text("Intervalle") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.width(112.dp).semantics { contentDescription = "Intervalle de répétition" }
                    )
                }
            }

            state.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
            Button(
                onClick = onSave,
                enabled = !state.saving && form.title.isNotBlank(),
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (state.saving) "Enregistrement…" else "Enregistrer") }
            if (state.taskId != null) {
                OutlinedButton(
                    onClick = { onAskDelete(true) },
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Supprimer la tâche") }
            }
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) {
                Text("Annuler")
            }
        }
    }

    if (state.confirmDelete) {
        ConfirmDialog(
            title = "Supprimer la tâche ?",
            message = "« ${form.title.ifBlank { "Sans titre" }} » sera supprimée, aussi sur l’autre téléphone.",
            confirmLabel = "Supprimer",
            onConfirm = onDelete,
            onDismiss = { onAskDelete(false) }
        )
    }
}
