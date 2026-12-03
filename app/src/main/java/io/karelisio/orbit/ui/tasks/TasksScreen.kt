@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.karelisio.orbit.ui.tasks

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.karelisio.orbit.ui.components.CascadeItem
import io.karelisio.orbit.ui.components.CollectMessages
import io.karelisio.orbit.ui.components.AnimatedCheck
import io.karelisio.orbit.ui.components.EmptyState
import io.karelisio.orbit.ui.components.animateItemExpressive
import io.karelisio.orbit.ui.components.rememberToggleHaptic
import io.karelisio.orbit.ui.components.ScreenHeader
import io.karelisio.orbit.ui.components.SectionTitle
import io.karelisio.orbit.ui.components.groupedItemShape
import io.karelisio.orbit.ui.components.rememberCascade
import io.karelisio.orbit.ui.components.screenInsets
import io.karelisio.orbit.ui.navigation.LocalBottomBarSpace
import io.karelisio.orbit.ui.orbitViewModel
import io.karelisio.orbit.ui.plural
import io.karelisio.orbit.ui.theme.LocalAnimationsEnabled
import io.karelisio.orbit.ui.theme.rememberPersonColors

/** Tâches : à faire puis terminées, FAB « Nouvelle tâche », TaskSheet pour créer / modifier. */
@Composable
fun TasksScreen() {
    val viewModel = orbitViewModel { TasksViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val sheet by viewModel.sheet.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    CollectMessages(viewModel.messages, snackbarHostState)
    val bottomSpace = LocalBottomBarSpace.current
    val cascade = rememberCascade(contentShown = state.loaded)
    val animations = LocalAnimationsEnabled.current
    val haptic = rememberToggleHaptic()
    val onToggle: (TaskUi) -> Unit = { item ->
        haptic(!item.checked)
        viewModel.toggle(item.task, animations)
    }

    Scaffold(
        contentWindowInsets = screenInsets(),
        snackbarHost = { SnackbarHost(snackbarHostState, Modifier.padding(bottom = bottomSpace)) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = viewModel::openNew,
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Nouvelle tâche") },
                modifier = Modifier.padding(bottom = bottomSpace - 16.dp)
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomSpace + 80.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            item(key = "header") {
                ScreenHeader(
                    "Tâches",
                    subtitle = if (state.loaded) plural(state.pending.size, "tâche") + " à faire" else null,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
            if (!state.loaded) return@LazyColumn
            if (state.pending.isEmpty() && state.done.isEmpty()) {
                item(key = "empty") { EmptyState("Aucune tâche pour l’instant.", Modifier.animateItemExpressive(this)) }
            }
            itemsIndexed(state.pending, key = { _, item -> item.task.id }) { index, item ->
                CascadeItem(index, cascade, Modifier.animateItemExpressive(this)) {
                    TaskCard(
                        item = item,
                        shape = groupedItemShape(index, state.pending.size),
                        onToggle = { onToggle(item) },
                        onOpen = { viewModel.openEdit(item.task) }
                    )
                }
            }
            if (state.done.isNotEmpty()) {
                item(key = "doneTitle") {
                    SectionTitle("Terminées", Modifier.animateItemExpressive(this).padding(start = 4.dp, top = 20.dp, bottom = 6.dp))
                }
            }
            itemsIndexed(state.done, key = { _, item -> item.task.id }) { index, item ->
                CascadeItem(state.pending.size + index, cascade, Modifier.animateItemExpressive(this)) {
                    TaskCard(
                        item = item,
                        shape = groupedItemShape(index, state.done.size),
                        onToggle = { onToggle(item) },
                        onOpen = { viewModel.openEdit(item.task) }
                    )
                }
            }
        }
    }

    sheet?.let { current ->
        TaskSheet(
            state = current,
            memberId = state.memberId,
            partnerId = state.partnerId,
            partnerHint = state.partnerHint,
            onChange = viewModel::updateForm,
            onSave = viewModel::save,
            onAskDelete = viewModel::askDelete,
            onDelete = viewModel::delete,
            onDismiss = viewModel::closeSheet
        )
    }
}

/**
 * Carte d'une tâche : la case se transforme en coche, puis la carte se
 * replie (ressort) avant de passer dans l'autre section.
 */
@Composable
private fun TaskCard(item: TaskUi, shape: Shape, onToggle: () -> Unit, onOpen: () -> Unit) {
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = !item.leaving,
        enter = expandVertically(motion.defaultSpatialSpec(), expandFrom = Alignment.Top) + fadeIn(motion.defaultEffectsSpec()),
        exit = shrinkVertically(motion.defaultSpatialSpec(), shrinkTowards = Alignment.Top) + fadeOut(motion.fastEffectsSpec())
    ) {
        TaskCardContent(item, shape, onToggle, onOpen)
    }
}

@Composable
private fun TaskCardContent(item: TaskUi, shape: Shape, onToggle: () -> Unit, onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val task = item.task
    val checked = item.checked
    Card(
        onClick = onOpen,
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.heightIn(min = 64.dp).padding(start = 4.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedCheck(
                checked = checked,
                onCheckedChange = { onToggle() },
                contentDescription = "Fait : ${task.title}"
            )
            Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                Text(
                    task.title,
                    style = MaterialTheme.typography.titleMedium,
                    textDecoration = if (checked) TextDecoration.LineThrough else null,
                    color = if (checked) scheme.onSurfaceVariant else scheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                task.notes?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                item.detail?.let { detail ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (item.overdue) {
                            Icon(
                                Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = scheme.error,
                                modifier = Modifier.size(16.dp).padding(end = 2.dp)
                            )
                        }
                        Text(
                            detail,
                            style = if (item.overdue) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium,
                            color = if (item.overdue) scheme.error else scheme.onSurfaceVariant
                        )
                    }
                }
            }
            item.assignee?.let { label ->
                val colors = rememberPersonColors(item.assigneeColorHex)
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onContainer,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .background(colors.container, CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}
