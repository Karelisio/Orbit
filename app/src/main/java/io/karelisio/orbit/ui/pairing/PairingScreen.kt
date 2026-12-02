@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.karelisio.orbit.ui.pairing

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.karelisio.orbit.ui.components.OrbitingStars
import io.karelisio.orbit.ui.orbitViewModel

/**
 * Créer l'espace ou le rejoindre avec un code : écran seul (après avoir
 * quitté l'espace, reprise Capacitor perdue) ou page de l'onboarding (avec
 * son propre [title] / [subtitle]).
 */
@Composable
fun PairingScreen(title: String = "Orbit", subtitle: String = "Votre calendrier à deux.") {
    val viewModel = orbitViewModel { PairingViewModel(it.sessionStore) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    PairingContent(
        state = state,
        title = title,
        subtitle = subtitle,
        onSpaceNameChange = viewModel::onSpaceNameChange,
        onCodeChange = viewModel::onCodeChange,
        onJoin = viewModel::join,
        onCreate = viewModel::create
    )
}

@Composable
private fun PairingContent(
    state: PairingUiState,
    title: String,
    subtitle: String,
    onSpaceNameChange: (String) -> Unit,
    onCodeChange: (String) -> Unit,
    onJoin: () -> Unit,
    onCreate: () -> Unit
) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // Signature : les deux astres du logo tournent puis se rejoignent.
                OrbitingStars(size = 120.dp, modifier = Modifier.padding(bottom = 8.dp))
                Text(
                    title,
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            PairingCard(
                title = "J’ai un code",
                body = "Saisis le code à 6 chiffres affiché sur l’autre téléphone (Réglages → « Lier mon/ma partenaire »).",
                container = MaterialTheme.colorScheme.surfaceContainer
            ) {
                OutlinedTextField(
                    value = state.code,
                    onValueChange = onCodeChange,
                    enabled = state.busy == null,
                    isError = state.error != null && state.busy == null && state.code.isNotEmpty(),
                    singleLine = true,
                    label = { Text("Code à 6 chiffres") },
                    textStyle = TextStyle(fontSize = 28.sp, letterSpacing = 8.sp, textAlign = TextAlign.Center),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onJoin() }),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    shapes = ButtonDefaults.shapes(),
                    onClick = onJoin,
                    enabled = state.canJoin,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                ) {
                    if (state.busy == PairingAction.JOIN) {
                        LoadingIndicator(modifier = Modifier.size(32.dp), color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        Text("Rejoindre l’espace")
                    }
                }
            }

            PairingCard(
                title = "Premier téléphone ?",
                body = "Crée votre espace ici, puis affiche un code dans les Réglages pour y lier l’autre téléphone.",
                container = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                OutlinedTextField(
                    value = state.spaceName,
                    onValueChange = onSpaceNameChange,
                    enabled = state.busy == null,
                    singleLine = true,
                    label = { Text("Nom de l’espace") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onCreate() }),
                    modifier = Modifier.fillMaxWidth()
                )
                FilledTonalButton(
                    shapes = ButtonDefaults.shapes(),
                    onClick = onCreate,
                    enabled = state.canCreate,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                ) {
                    if (state.busy == PairingAction.CREATE) {
                        LoadingIndicator(modifier = Modifier.size(32.dp))
                    } else {
                        Text("Créer notre espace")
                    }
                }
            }

            AnimatedVisibility(
                visible = state.error != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth()
                ) {
                    Text(
                        state.error.orEmpty(),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .padding(16.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun PairingCard(
    title: String,
    body: String,
    container: androidx.compose.ui.graphics.Color,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = container)
    ) {
        Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}
