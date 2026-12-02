@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package io.karelisio.orbit.ui.calendar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.karelisio.orbit.data.model.OrbitEventCategory
import io.karelisio.orbit.logic.EVENT_CATEGORY_COLOR_PALETTE
import io.karelisio.orbit.logic.REMINDER_OPTIONS
import io.karelisio.orbit.logic.ReminderUnit
import io.karelisio.orbit.logic.reminderLabel
import io.karelisio.orbit.ui.components.ConfirmDialog
import io.karelisio.orbit.ui.components.Dot
import io.karelisio.orbit.ui.components.SectionTitle
import io.karelisio.orbit.ui.theme.rememberPersonColors
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DATE_LABEL: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.FRENCH)
private val TIME_LABEL: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** Création / modification / suppression d'un événement (portage de EventSheet.tsx). */
@Composable
fun EventSheet(
    state: EventSheetState,
    categories: List<OrbitEventCategory>,
    memberId: String?,
    partnerId: String?,
    onChange: ((EventForm) -> EventForm) -> Unit,
    onSave: () -> Unit,
    onAskDelete: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onAddCategory: (name: String, color: String, onAdded: () -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val form = state.form
    // Pas d'état « à moitié ouvert » : la saisie est longue, elle s'ouvre en entier.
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
                if (state.eventId == null) "Nouvel événement" else "Modifier l’événement",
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
            DateTimeRow(
                label = "Début",
                value = form.start,
                showTime = !form.allDay,
                onChange = { value -> onChange { it.copy(start = value) } }
            )
            SwitchRow("Toute la journée", form.allDay) { checked -> onChange { it.copy(allDay = checked) } }
            SwitchRow("Ajouter une heure de fin", form.hasEnd) { checked -> onChange { it.withHasEnd(checked) } }
            AnimatedVisibility(visible = form.hasEnd && form.end != null) {
                form.end?.let { end ->
                    DateTimeRow(
                        label = "Fin",
                        value = end,
                        showTime = !form.allDay,
                        onChange = { value -> onChange { it.copy(end = value) } }
                    )
                }
            }
            SwitchRow("Se répète chaque année (anniversaire…)", form.yearly) { checked ->
                onChange { it.copy(yearly = checked) }
            }
            OutlinedTextField(
                value = form.location,
                onValueChange = { value -> onChange { it.copy(location = value) } },
                label = { Text("Lieu (optionnel)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = form.description,
                onValueChange = { value -> onChange { it.copy(description = value) } },
                label = { Text("Description (optionnel)") },
                minLines = 2,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth()
            )

            SectionTitle("Pour qui")
            AssigneeGroup(
                assignedTo = form.assignedTo,
                memberId = memberId,
                partnerId = partnerId,
                onSelect = { id -> onChange { it.copy(assignedTo = id) } }
            )

            SectionTitle("Catégorie")
            CategoryPicker(
                categories = categories,
                selected = form.category,
                onSelect = { name -> onChange { it.selectCategory(name) } },
                onAdd = onAddCategory
            )

            SectionTitle("Rappels")
            ReminderPicker(
                reminders = form.reminders,
                onToggle = { minutes -> onChange { it.toggleReminder(minutes) } },
                onAdd = { minutes -> onChange { it.addReminder(minutes) } }
            )

            state.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
            Button(
                onClick = onSave,
                enabled = !state.saving,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (state.saving) "Enregistrement…" else "Enregistrer") }
            if (state.eventId != null) {
                OutlinedButton(
                    onClick = { onAskDelete(true) },
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Supprimer l’événement") }
            }
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) {
                Text("Annuler")
            }
        }
    }

    if (state.confirmDelete) {
        ConfirmDialog(
            title = "Supprimer l’événement ?",
            message = "« ${form.title.ifBlank { "Sans titre" }} » sera supprimé, aussi sur l’autre téléphone.",
            confirmLabel = "Supprimer",
            onConfirm = onDelete,
            onDismiss = { onAskDelete(false) }
        )
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** Date (et heure) choisies avec les sélecteurs Material. */
@Composable
private fun DateTimeRow(label: String, value: LocalDateTime, showTime: Boolean, onChange: (LocalDateTime) -> Unit) {
    var pickDate by rememberSaveable { mutableStateOf(false) }
    var pickTime by rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(48.dp))
        FilledTonalButton(
            onClick = { pickDate = true },
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.weight(1f).semantics { contentDescription = "$label : ${DATE_LABEL.format(value)}" }
        ) {
            Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(DATE_LABEL.format(value), modifier = Modifier.padding(start = 8.dp), maxLines = 1)
        }
        if (showTime) {
            FilledTonalButton(
                onClick = { pickTime = true },
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.semantics { contentDescription = "Heure : ${TIME_LABEL.format(value)}" }
            ) {
                Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(TIME_LABEL.format(value), modifier = Modifier.padding(start = 8.dp))
            }
        }
    }

    if (pickDate) {
        // Le DatePicker travaille en millisecondes UTC à minuit.
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = value.toLocalDate().atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        val date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        onChange(LocalDateTime.of(date, value.toLocalTime()))
                    }
                    pickDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Annuler") } }
        ) { DatePicker(state = pickerState) }
    }
    if (pickTime) {
        val timeState = rememberTimePickerState(initialHour = value.hour, initialMinute = value.minute, is24Hour = true)
        TimePickerDialog(
            onDismissRequest = { pickTime = false },
            title = { Text("Heure") },
            confirmButton = {
                TextButton(onClick = {
                    onChange(LocalDateTime.of(value.toLocalDate(), LocalTime.of(timeState.hour, timeState.minute)))
                    pickTime = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickTime = false }) { Text("Annuler") } }
        ) { TimePicker(state = timeState) }
    }
}

/** Ensemble / Moi / Mon/ma partenaire, en groupe de boutons reliés. */
@Composable
private fun AssigneeGroup(assignedTo: String?, memberId: String?, partnerId: String?, onSelect: (String?) -> Unit) {
    val options = buildList {
        add("Ensemble" to null)
        if (memberId != null) add("Moi" to memberId)
        if (partnerId != null) add("Mon/ma partenaire" to partnerId)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween), modifier = Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, (label, id) ->
            val checked = assignedTo == id
            ToggleButton(
                checked = checked,
                onCheckedChange = { onSelect(id) },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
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

@Composable
private fun CategoryPicker(
    categories: List<OrbitEventCategory>,
    selected: String,
    onSelect: (String) -> Unit,
    onAdd: (name: String, color: String, onAdded: () -> Unit) -> Unit
) {
    var adding by rememberSaveable { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        categories.forEach { category ->
            val colors = rememberPersonColors(category.color)
            FilterChip(
                selected = category.name == selected,
                onClick = { onSelect(category.name) },
                label = { Text(category.name) },
                leadingIcon = { Dot(colors.accent, size = 10.dp) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = colors.container,
                    selectedLabelColor = colors.onContainer
                )
            )
        }
        AssistChip(
            onClick = { adding = !adding },
            label = { Text("Nouvelle") },
            leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp)) }
        )
    }
    AnimatedVisibility(visible = adding) {
        NewCategoryCard(onAdd = { name, color -> onAdd(name, color) { adding = false } })
    }
}

@Composable
private fun NewCategoryCard(onAdd: (String, String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var color by rememberSaveable { mutableStateOf(EVENT_CATEGORY_COLOR_PALETTE.first()) }
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nom de la catégorie") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth()
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                EVENT_CATEGORY_COLOR_PALETTE.forEachIndexed { index, hex ->
                    val swatch = rememberPersonColors(hex).accent
                    val isSelected = hex == color
                    Dot(
                        swatch,
                        size = 32.dp,
                        modifier = Modifier
                            .then(
                                if (isSelected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier
                            )
                            .clickable(role = Role.RadioButton) { color = hex }
                            .semantics { contentDescription = "Couleur ${index + 1}" + if (isSelected) ", choisie" else "" }
                    )
                }
            }
            FilledTonalButton(
                onClick = { onAdd(name.trim(), color) },
                enabled = name.isNotBlank(),
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Ajouter la catégorie") }
        }
    }
}

@Composable
private fun ReminderPicker(reminders: List<Int>, onToggle: (Int) -> Unit, onAdd: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        REMINDER_OPTIONS.forEach { option ->
            FilterChip(
                selected = option.minutes in reminders,
                onClick = { onToggle(option.minutes) },
                label = { Text(option.label) }
            )
        }
        reminders.filter { m -> REMINDER_OPTIONS.none { it.minutes == m } }.forEach { minutes ->
            FilterChip(selected = true, onClick = { onToggle(minutes) }, label = { Text(reminderLabel(minutes)) })
        }
    }
    var amount by rememberSaveable { mutableIntStateOf(10) }
    var unit by rememberSaveable { mutableStateOf(ReminderUnit.MINUTES) }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = amount.toString(),
            onValueChange = { text -> amount = text.filter(Char::isDigit).take(3).toIntOrNull()?.coerceAtLeast(1) ?: 1 },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.width(80.dp).semantics { contentDescription = "Rappel personnalisé, nombre" }
        )
        ReminderUnit.entries.forEach { option ->
            FilterChip(selected = unit == option, onClick = { unit = option }, label = { Text(option.label) })
        }
        FilledTonalButton(onClick = { onAdd(unit.toMinutes(amount)) }, shapes = ButtonDefaults.shapes()) {
            Text("Ajouter")
        }
    }
}
