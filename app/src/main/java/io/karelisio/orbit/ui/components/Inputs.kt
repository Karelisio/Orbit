@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package io.karelisio.orbit.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.karelisio.orbit.ui.assigneeOptions
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DATE_FIELD_LABEL: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.FRENCH)

/** Libellé + interrupteur, toute la ligne cliquable. */
@Composable
fun SwitchRow(label: String, checked: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(end = 12.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** Choix unique en groupe de boutons reliés (Material 3 Expressive). */
@Composable
fun <T> ChoiceGroup(options: List<Pair<String, T>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        modifier = modifier.fillMaxWidth()
    ) {
        options.forEachIndexed { index, (label, value) ->
            val checked = selected == value
            ToggleButton(
                checked = checked,
                onCheckedChange = { onSelect(value) },
                shapes = when {
                    options.size == 1 -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    index == options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                modifier = Modifier.weight(1f)
            ) {
                if (checked) Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(label, maxLines = 1, modifier = Modifier.padding(start = if (checked) 4.dp else 0.dp))
            }
        }
    }
}

/** Ensemble / Moi / Partenaire (assignation d'un événement ou d'une tâche). */
@Composable
fun AssigneeGroup(
    assignedTo: String?,
    memberId: String?,
    partnerId: String?,
    partnerHint: String?,
    onSelect: (String?) -> Unit
) {
    ChoiceGroup(options = assigneeOptions(memberId, partnerId), selected = assignedTo, onSelect = onSelect)
    partnerHint?.let { hint ->
        Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Sélecteur de date Material (une date locale) ; [onClear] ajoute un bouton
 * « Effacer » (date facultative).
 */
@Composable
fun LocalDatePickerDialog(
    initial: LocalDate?,
    onPick: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
    onClear: (() -> Unit)? = null
) {
    // Le DatePicker travaille en millisecondes UTC à minuit.
    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = (initial ?: LocalDate.now()).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                pickerState.selectedDateMillis?.let { millis ->
                    onPick(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
                }
                onDismiss()
            }) { Text("OK") }
        },
        dismissButton = {
            Row {
                if (onClear != null) {
                    TextButton(onClick = {
                        onClear()
                        onDismiss()
                    }) { Text("Effacer") }
                }
                TextButton(onClick = onDismiss) { Text("Annuler") }
            }
        }
    ) { DatePicker(state = pickerState) }
}

/**
 * Bouton tonal qui affiche une date locale et ouvre le sélecteur ;
 * [onClear] rend la date facultative (« Effacer » dans le sélecteur).
 */
@Composable
fun DateField(
    label: String,
    date: LocalDate?,
    placeholder: String,
    onPick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    onClear: (() -> Unit)? = null
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val text = date?.let(DATE_FIELD_LABEL::format) ?: placeholder
    FilledTonalButton(
        onClick = { picking = true },
        shapes = ButtonDefaults.shapes(),
        modifier = modifier.semantics { contentDescription = "$label : $text" }
    ) {
        Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(text, modifier = Modifier.padding(start = 8.dp), maxLines = 1)
    }
    if (picking) {
        LocalDatePickerDialog(
            initial = date,
            onPick = onPick,
            onDismiss = { picking = false },
            onClear = if (date != null) onClear else null
        )
    }
}
