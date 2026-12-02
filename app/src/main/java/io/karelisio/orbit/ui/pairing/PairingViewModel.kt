package io.karelisio.orbit.ui.pairing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.karelisio.orbit.data.prefs.SessionStore
import io.karelisio.orbit.ui.PAIR_CODE_LENGTH
import io.karelisio.orbit.ui.pairingErrorMessage
import io.karelisio.orbit.ui.sanitizePairCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class PairingAction { CREATE, JOIN }

data class PairingUiState(
    val spaceName: String = DEFAULT_SPACE_NAME,
    val code: String = "",
    val busy: PairingAction? = null,
    val error: String? = null
) {
    val canJoin: Boolean get() = busy == null && code.length == PAIR_CODE_LENGTH
    val canCreate: Boolean get() = busy == null

    companion object {
        const val DEFAULT_SPACE_NAME = "Notre orbite"
    }
}

/** Appairage : la session enregistrée par [SessionStore] fait basculer l'appli sur l'espace. */
class PairingViewModel(private val sessionStore: SessionStore) : ViewModel() {
    private val _state = MutableStateFlow(PairingUiState())
    val state: StateFlow<PairingUiState> = _state.asStateFlow()

    fun onSpaceNameChange(value: String) = _state.update { it.copy(spaceName = value.take(MAX_NAME), error = null) }

    fun onCodeChange(value: String) {
        val previous = _state.value.code
        val code = sanitizePairCode(value)
        _state.update { it.copy(code = code, error = if (code != previous) null else it.error) }
        // Sixième chiffre saisi : on rejoint directement.
        if (code.length == PAIR_CODE_LENGTH && previous.length < PAIR_CODE_LENGTH) join()
    }

    fun join() {
        val code = _state.value.code
        if (code.length != PAIR_CODE_LENGTH) return
        run(PairingAction.JOIN) { sessionStore.pairJoin(code) }
    }

    fun create() {
        val name = _state.value.spaceName.trim().ifEmpty { PairingUiState.DEFAULT_SPACE_NAME }
        run(PairingAction.CREATE) { sessionStore.pairCreate(name) }
    }

    private fun run(action: PairingAction, block: suspend () -> Unit) {
        if (_state.value.busy != null) return
        _state.update { it.copy(busy = action, error = null) }
        viewModelScope.launch {
            try {
                block()
                _state.update { it.copy(busy = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = if (action == PairingAction.CREATE) {
                    "Création impossible : ${pairingErrorMessage(e)}"
                } else {
                    pairingErrorMessage(e)
                }
                _state.update { it.copy(busy = null, error = message) }
            }
        }
    }

    private companion object {
        /** Longueur maximale d'un nom d'espace côté Worker. */
        const val MAX_NAME = 60
    }
}
