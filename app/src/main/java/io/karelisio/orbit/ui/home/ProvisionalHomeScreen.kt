package io.karelisio.orbit.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.karelisio.orbit.data.model.Role
import io.karelisio.orbit.data.sync.SyncStatus
import io.karelisio.orbit.ui.LocalAppContainer
import io.karelisio.orbit.ui.plural
import kotlinx.coroutines.flow.map

/**
 * Écran provisoire (jalon 3) : nom de l'espace et compteurs lus dans Room,
 * pour vérifier l'appairage et la sync avant les vrais écrans.
 */
@Composable
fun ProvisionalHomeScreen() {
    val container = LocalAppContainer.current
    val repository = container.repository
    val space by container.spaceStore.space.collectAsStateWithLifecycle()
    val session by container.sessionStore.session.collectAsStateWithLifecycle()
    val status by container.syncManager.status.collectAsStateWithLifecycle()
    val pending by container.syncManager.pendingCount.collectAsStateWithLifecycle()
    val events by remember(repository) { repository.events.map { it.size } }.collectAsStateWithLifecycle(0)
    val tasks by remember(repository) { repository.tasks.map { it.size } }.collectAsStateWithLifecycle(0)
    val expenses by remember(repository) { repository.expenses.map { it.size } }.collectAsStateWithLifecycle(0)
    val notes by remember(repository) { repository.journal.map { it.size } }.collectAsStateWithLifecycle(0)

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
        ) {
            Text(
                space?.couple?.name ?: "Orbit",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                if (session?.role == Role.OWNER) "Titulaire de l’espace" else "Partenaire",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Card(
                modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(plural(events, "événement"), style = MaterialTheme.typography.titleMedium)
                    Text(plural(tasks, "tâche"), style = MaterialTheme.typography.titleMedium)
                    Text(plural(expenses, "dépense"), style = MaterialTheme.typography.titleMedium)
                    Text(plural(notes, "note"), style = MaterialTheme.typography.titleMedium)
                }
            }
            Text(
                when (status) {
                    SyncStatus.SYNCED -> "Synchronisé"
                    SyncStatus.PENDING -> "${plural(pending, "modification")} en attente"
                    SyncStatus.OFFLINE -> "Hors ligne"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "Les écrans arrivent bientôt.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
