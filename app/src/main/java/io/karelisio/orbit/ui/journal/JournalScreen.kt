@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalSharedTransitionApi::class)

package io.karelisio.orbit.ui.journal

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.karelisio.orbit.ui.components.Cascade
import io.karelisio.orbit.ui.components.CascadeItem
import io.karelisio.orbit.ui.components.CollectMessages
import io.karelisio.orbit.ui.components.ConfirmDialog
import io.karelisio.orbit.ui.components.EmptyState
import io.karelisio.orbit.ui.components.animateItemExpressive
import io.karelisio.orbit.ui.components.predictiveBack
import io.karelisio.orbit.ui.components.rememberPredictiveBack
import io.karelisio.orbit.ui.components.ScreenHeader
import io.karelisio.orbit.ui.components.rememberCascade
import io.karelisio.orbit.ui.components.screenInsets
import io.karelisio.orbit.ui.navigation.LocalBottomBarSpace
import io.karelisio.orbit.ui.orbitViewModel
import io.karelisio.orbit.ui.plural
import io.karelisio.orbit.ui.theme.LocalAnimationsEnabled
import io.karelisio.orbit.ui.theme.rememberPersonColors

/**
 * Journal : notes de la plus récente à la plus ancienne. Sa propre note (ou
 * le bouton « Nouvelle note ») s'ouvre en éditeur plein écran par une
 * transformation de conteneur (élément partagé) ; celles de l'autre ne
 * s'ouvrent pas.
 */
@Composable
fun JournalScreen() {
    val viewModel = orbitViewModel { JournalViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val editor by viewModel.editor.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    CollectMessages(viewModel.messages, snackbarHostState)
    val bottomSpace = LocalBottomBarSpace.current
    val animations = LocalAnimationsEnabled.current
    val listState = rememberLazyListState()
    val cascade = rememberCascade(contentShown = state.loaded)

    // Retour prédictif : pendant le geste, l'éditeur rétrécit et laisse
    // deviner la liste ; validé, il se referme dans sa carte.
    val back = rememberPredictiveBack(enabled = editor != null, onBack = viewModel::close)

    Scaffold(
        contentWindowInsets = screenInsets(),
        snackbarHost = { SnackbarHost(snackbarHostState, Modifier.padding(bottom = bottomSpace)) }
    ) { padding ->
        SharedTransitionLayout(Modifier.fillMaxSize().padding(padding)) {
            AnimatedContent(
                targetState = editor,
                contentKey = { it?.sharedKey },
                transitionSpec = {
                    if (animations) {
                        fadeIn(tween(FADE_IN_MS, delayMillis = FADE_OUT_MS)) togetherWith fadeOut(tween(FADE_OUT_MS))
                    } else {
                        EnterTransition.None togetherWith ExitTransition.None
                    }
                },
                label = "journal"
            ) { current ->
                val shared = SharedScopes(this@SharedTransitionLayout, this@AnimatedContent, animations)
                if (current == null) {
                    JournalList(
                        state = state,
                        listState = listState,
                        cascade = cascade,
                        shared = shared,
                        bottomSpace = bottomSpace,
                        onOpen = viewModel::openEdit,
                        onNew = viewModel::openNew
                    )
                } else {
                    JournalEditor(
                        editor = current,
                        shared = shared,
                        bottomSpace = bottomSpace,
                        modifier = Modifier.predictiveBack(back),
                        onText = viewModel::updateText,
                        onSave = viewModel::save,
                        onAskDelete = viewModel::askDelete,
                        onClose = viewModel::close
                    )
                }
            }
        }
    }

    editor?.takeIf { it.confirmDelete }?.let {
        ConfirmDialog(
            title = "Supprimer cette note ?",
            message = "Elle sera supprimée du journal, aussi sur l’autre téléphone.",
            confirmLabel = "Supprimer",
            onConfirm = viewModel::delete,
            onDismiss = { viewModel.askDelete(false) }
        )
    }
}

private const val FADE_IN_MS = 220
private const val FADE_OUT_MS = 90

/** Portées de l'élément partagé (rien n'est partagé si les animations sont supprimées). */
private class SharedScopes(
    val transition: SharedTransitionScope,
    val visibility: AnimatedVisibilityScope,
    val enabled: Boolean,
)

/** État partagé d'une carte (ou du bouton) et de l'éditeur, sous la même clé. */
@Composable
private fun rememberNoteState(shared: SharedScopes, key: String): SharedTransitionScope.SharedContentState =
    with(shared.transition) { rememberSharedContentState(key) }

/** Limites partagées (transformation de conteneur) ; rien si les animations sont supprimées. */
private fun Modifier.sharedNote(shared: SharedScopes, state: SharedTransitionScope.SharedContentState): Modifier =
    if (!shared.enabled) this else with(shared.transition) { this@sharedNote.sharedBounds(state, animatedVisibilityScope = shared.visibility) }

@Composable
private fun JournalList(
    state: JournalUiState,
    listState: LazyListState,
    cascade: Cascade,
    shared: SharedScopes,
    bottomSpace: Dp,
    onOpen: (JournalNoteUi) -> Unit,
    onNew: () -> Unit
) {
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomSpace + 80.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "header") {
                ScreenHeader("Journal", subtitle = if (state.loaded) plural(state.notes.size, "note") else null)
            }
            if (state.loaded && state.notes.isEmpty()) {
                item(key = "empty") { EmptyState("Aucune note pour l’instant.", Modifier.animateItemExpressive(this)) }
            }
            itemsIndexed(state.notes, key = { _, note -> note.entry.id }) { index, note ->
                CascadeItem(index, cascade, Modifier.animateItemExpressive(this)) {
                    NoteCard(note, shared, onOpen)
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = onNew,
            icon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
            text = { Text("Nouvelle note") },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = bottomSpace)
                .sharedNote(shared, rememberNoteState(shared, JournalEditorState.NEW_NOTE_KEY))
        )
    }
}

@Composable
private fun NoteCard(note: JournalNoteUi, shared: SharedScopes, onOpen: (JournalNoteUi) -> Unit) {
    val author = rememberPersonColors(note.authorColorHex)
    val content: @Composable () -> Unit = {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(note.entry.content, style = MaterialTheme.typography.bodyLarge)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    note.author,
                    style = MaterialTheme.typography.labelLarge,
                    color = author.onContainer,
                    modifier = Modifier
                        .background(author.container, CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
                Text(
                    note.date,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
    val shape = RoundedCornerShape(24.dp)
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    if (note.mine) {
        // Sa propre note : modifiable, elle s'ouvre en éditeur.
        Card(
            onClick = { onOpen(note) },
            shape = shape,
            colors = colors,
            modifier = Modifier.fillMaxWidth().sharedNote(shared, rememberNoteState(shared, "note-${note.entry.id}"))
        ) { content() }
    } else {
        Card(shape = shape, colors = colors, modifier = Modifier.fillMaxWidth()) { content() }
    }
}

@Composable
private fun JournalEditor(
    editor: JournalEditorState,
    shared: SharedScopes,
    bottomSpace: Dp,
    modifier: Modifier,
    onText: (String) -> Unit,
    onSave: () -> Unit,
    onAskDelete: (Boolean) -> Unit,
    onClose: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(28.dp),
        modifier = modifier
            .fillMaxSize()
            .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = bottomSpace)
            .sharedNote(shared, rememberNoteState(shared, editor.sharedKey))
    ) {
        Column(
            modifier = Modifier.fillMaxSize().imePadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(shapes = IconButtonDefaults.shapes(), onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = "Fermer")
                }
                Text(
                    if (editor.entryId == null) "Nouvelle note" else "Modifier la note",
                    style = MaterialTheme.typography.headlineSmallEmphasized,
                    modifier = Modifier.weight(1f).padding(start = 4.dp)
                )
                Button(
                    onClick = onSave,
                    enabled = !editor.saving && editor.text.isNotBlank(),
                    shapes = ButtonDefaults.shapes()
                ) {
                    Text(
                        when {
                            editor.saving -> "Enregistrement…"
                            editor.entryId == null -> "Publier"
                            else -> "Enregistrer"
                        }
                    )
                }
            }
            OutlinedTextField(
                value = editor.text,
                onValueChange = onText,
                placeholder = { Text("Un souvenir, une idée, un mot doux…") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth().weight(1f)
            )
            editor.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
            if (editor.entryId != null) {
                OutlinedButton(
                    onClick = { onAskDelete(true) },
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Supprimer la note") }
            }
        }
    }
}
