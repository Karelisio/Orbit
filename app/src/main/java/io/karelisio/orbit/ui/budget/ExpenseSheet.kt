@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package io.karelisio.orbit.ui.budget

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.karelisio.orbit.logic.EXPENSE_CATEGORIES
import io.karelisio.orbit.ui.PARTNER_LABEL
import io.karelisio.orbit.ui.components.ChoiceGroup
import io.karelisio.orbit.ui.components.ConfirmDialog
import io.karelisio.orbit.ui.components.DateField
import io.karelisio.orbit.ui.components.SectionTitle

/** Création / modification / suppression d'une dépense (portage d'ExpenseSheet.tsx). */
@Composable
fun ExpenseSheet(
    state: ExpenseSheetState,
    memberId: String?,
    partnerId: String?,
    onChange: ((ExpenseForm) -> ExpenseForm) -> Unit,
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
                if (state.expenseId == null) "Nouvelle dépense" else "Modifier la dépense",
                style = MaterialTheme.typography.headlineSmallEmphasized
            )
            OutlinedTextField(
                value = form.description,
                onValueChange = { value -> onChange { it.copy(description = value) } },
                label = { Text("Description") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = form.amount,
                onValueChange = { value -> onChange { it.withAmountInput(value) } },
                label = { Text("Montant") },
                suffix = { Text("€") },
                placeholder = { Text("0,00") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
            DateField(
                label = "Date",
                date = form.spentAt,
                placeholder = "Aujourd’hui",
                onPick = { date -> onChange { it.copy(spentAt = date) } },
                modifier = Modifier.fillMaxWidth()
            )

            SectionTitle("Catégorie")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EXPENSE_CATEGORIES.forEach { category ->
                    FilterChip(
                        selected = form.category == category,
                        onClick = { onChange { it.copy(category = category) } },
                        label = { Text(expenseCategoryLabel(category)) }
                    )
                }
            }

            SectionTitle("Payé par")
            val payers = buildList {
                if (memberId != null) add("Moi" to memberId)
                if (partnerId != null) add(PARTNER_LABEL to partnerId)
            }
            ChoiceGroup(options = payers, selected = form.paidBy, onSelect = { id -> onChange { it.copy(paidBy = id) } })

            state.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
            Button(
                onClick = onSave,
                enabled = !state.saving,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    when {
                        state.saving -> "Enregistrement…"
                        state.expenseId == null -> "Ajouter"
                        else -> "Enregistrer"
                    }
                )
            }
            if (state.expenseId != null) {
                OutlinedButton(
                    onClick = { onAskDelete(true) },
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Supprimer la dépense") }
            }
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) {
                Text("Annuler")
            }
        }
    }

    if (state.confirmDelete) {
        ConfirmDialog(
            title = "Supprimer la dépense ?",
            message = "« ${form.description.ifBlank { "Sans description" }} » sera supprimée, aussi sur l’autre téléphone.",
            confirmLabel = "Supprimer",
            onConfirm = onDelete,
            onDismiss = { onAskDelete(false) }
        )
    }
}
