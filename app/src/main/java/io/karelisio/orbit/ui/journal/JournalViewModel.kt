package io.karelisio.orbit.ui.journal

import androidx.lifecycle.viewModelScope
import io.karelisio.orbit.data.AppContainer
import io.karelisio.orbit.ui.OrbitScreenViewModel
import io.karelisio.orbit.ui.userMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

data class JournalUiState(
    val loaded: Boolean = false,
    val notes: List<JournalNoteUi> = emptyList(),
)

/** Éditeur ouvert : note modifiée (null = nouvelle), texte et état. */
data class JournalEditorState(
    val entryId: String?,
    val text: String,
    val error: String? = null,
    val saving: Boolean = false,
    val confirmDelete: Boolean = false,
) {
    /** Clé de l'élément partagé : la carte de la note, ou le bouton « Nouvelle note ». */
    val sharedKey: String get() = entryId?.let { "note-$it" } ?: NEW_NOTE_KEY

    companion object {
        const val NEW_NOTE_KEY = "note-new"
    }
}

class JournalViewModel(container: AppContainer) : OrbitScreenViewModel() {
    private val repository = container.repository

    private val _editor = MutableStateFlow<JournalEditorState?>(null)
    val editor: StateFlow<JournalEditorState?> = _editor.asStateFlow()

    val state: StateFlow<JournalUiState> = combine(
        repository.journal,
        container.spaceStore.space,
        container.sessionStore.session
    ) { entries, space, session ->
        JournalUiState(
            loaded = true,
            notes = sortJournal(entries).map {
                journalNoteUi(it, session?.memberId, space?.couple?.ownerId, space?.couple?.partnerId)
            }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), JournalUiState())

    fun openNew() {
        _editor.value = JournalEditorState(entryId = null, text = "")
    }

    /** Seules ses propres notes s'ouvrent (le bouton est masqué sur celles de l'autre). */
    fun openEdit(note: JournalNoteUi) {
        if (!note.mine) return
        _editor.value = JournalEditorState(entryId = note.entry.id, text = note.entry.content)
    }

    fun close() {
        _editor.value = null
    }

    fun updateText(text: String) {
        _editor.update { it?.copy(text = text, error = null) }
    }

    fun save() {
        val current = _editor.value ?: return
        if (current.saving || current.text.isBlank()) return
        _editor.update { it?.copy(saving = true, error = null) }
        launchAction(onError = { e -> _editor.update { it?.copy(saving = false, error = userMessage(e)) } }) {
            if (current.entryId == null) {
                repository.addJournalEntry(current.text)
            } else {
                repository.updateJournalEntry(current.entryId, current.text)
            }
            _editor.value = null
        }
    }

    fun askDelete(ask: Boolean) {
        _editor.update { it?.copy(confirmDelete = ask) }
    }

    fun delete() {
        val id = _editor.value?.entryId ?: return
        _editor.value = null
        launchAction { repository.deleteJournalEntry(id) }
    }
}
