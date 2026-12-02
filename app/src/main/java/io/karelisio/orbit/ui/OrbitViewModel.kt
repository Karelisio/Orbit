package io.karelisio.orbit.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.karelisio.orbit.data.AppContainer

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
