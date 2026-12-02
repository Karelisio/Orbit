@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.karelisio.orbit.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.karelisio.orbit.ui.formatCountdown
import io.karelisio.orbit.ui.groupCode
import kotlinx.coroutines.delay

/** Code d'appairage en grand, avec compte à rebours jusqu'à son expiration (10 min, usage unique). */
@Composable
fun PairingCodeDialog(code: PairingCodeUi, onDismiss: () -> Unit, onRenew: () -> Unit) {
    var now by remember(code) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(code) {
        while (now < code.expiresAt) {
            delay(1_000)
            now = System.currentTimeMillis()
        }
    }
    val expired = now >= code.expiresAt
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (code.forMe) "Relier un autre de mes téléphones" else "Lier mon/ma partenaire") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = groupCode(code.code),
                    style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 4.sp),
                    color = if (expired) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.semantics { contentDescription = code.code.toCharArray().joinToString(" ") }
                )
                Text(
                    text = if (expired) "Code expiré" else "Expire dans ${formatCountdown(code.expiresAt - now)}",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (expired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (code.forMe) {
                        "Sur ton autre téléphone, ouvre Orbit, choisis « J’ai un code » et saisis ce code. Une seule utilisation."
                    } else {
                        "Sur le téléphone de ton/ta partenaire, ouvre Orbit, choisis « J’ai un code » et saisis ce code. Une seule utilisation."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text("Terminé") } },
        dismissButton = if (expired) {
            { TextButton(shapes = ButtonDefaults.shapes(), onClick = onRenew) { Text("Nouveau code") } }
        } else {
            null
        }
    )
}
