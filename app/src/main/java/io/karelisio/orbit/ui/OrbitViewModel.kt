package io.karelisio.orbit.ui

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.karelisio.orbit.data.AppContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** Dépendances de l'app pour les écrans (fournies par MainActivity). */
val LocalAppContainer = staticCompositionLocalOf<AppContainer> {
    error("AppContainer non fourni")
}

/** ViewModel créé par une factory manuelle depuis l'[AppContainer]. */
@Composable
inline fun <reified VM : ViewModel> orbitViewModel(
    key: String? = null,
    crossinline create: (AppContainer) -> VM
): VM {
    val container = LocalAppContainer.current
    return viewModel(key = key, factory = viewModelFactory { initializer { create(container) } })
}

/**
 * Base des ViewModels d'écran : messages ponctuels (snackbars) et actions
 * dont l'échec devient un message lisible ([userMessage]).
 */
abstract class OrbitScreenViewModel : ViewModel() {
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    protected fun showMessage(message: String) {
        _messages.trySend(message)
    }

    /** Lance [block] ; une erreur s'affiche en snackbar, ou part dans [onError] s'il est fourni. */
    protected fun launchAction(
        onError: ((Throwable) -> Unit)? = null,
        block: suspend () -> Unit
    ): Job = viewModelScope.launch {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Orbit", "Action échouée", e)
            if (onError != null) onError(e) else showMessage(userMessage(e))
        }
    }
}
