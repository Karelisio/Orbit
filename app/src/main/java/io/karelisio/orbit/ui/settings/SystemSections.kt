@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.karelisio.orbit.ui.settings

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.karelisio.orbit.BuildConfig
import io.karelisio.orbit.system.SystemSettings
import io.karelisio.orbit.ui.components.PermissionRow
import io.karelisio.orbit.ui.components.PermissionStatus
import io.karelisio.orbit.ui.components.rememberNotificationRequest
import io.karelisio.orbit.update.UpdateCheckState

/** Réglages > Autorisations : notifications, alarmes exactes, mises à jour, batterie, lancement Honor (état relu au retour). */
@Composable
fun PermissionSettings(status: PermissionStatus) {
    val context = LocalContext.current
    val requestNotifications = rememberNotificationRequest()
    Text(
        "Réglages système utiles à Orbit. Sans eux, l’appli marche, mais les rappels peuvent arriver en retard " +
            "et les mises à jour s’installent à la main.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    PermissionRow(
        icon = Icons.Rounded.Notifications,
        title = "Notifications",
        description = if (status.notifications) {
            "Les rappels d’événements s’affichent sur ce téléphone."
        } else {
            "Sans elles, aucun rappel d’événement ne s’affiche."
        },
        granted = status.notifications,
        actionLabel = "Autoriser",
        onAction = { if (status.notifications) SystemSettings.openNotificationSettings(context) else requestNotifications() }
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        PermissionRow(
            icon = Icons.Rounded.Alarm,
            title = "Alarmes et rappels",
            description = if (status.exactAlarms) {
                "Les rappels sonnent à l’heure exacte, même téléphone en veille."
            } else {
                "Sans ce réglage, Android peut retarder un rappel jusqu’à la prochaine ouverture du téléphone."
            },
            granted = status.exactAlarms,
            actionLabel = "Autoriser",
            onAction = { SystemSettings.openExactAlarmSettings(context) }
        )
    }
    PermissionRow(
        icon = Icons.Rounded.InstallMobile,
        title = "Installer les mises à jour",
        description = if (status.canInstallPackages) {
            "Orbit peut installer ses nouvelles versions."
        } else {
            "Orbit n’est pas sur le Play Store : autorise-la à installer ses mises à jour."
        },
        granted = status.canInstallPackages,
        actionLabel = "Autoriser",
        onAction = { SystemSettings.openUnknownSources(context) }
    )
    PermissionRow(
        icon = Icons.Rounded.BatteryChargingFull,
        title = "Synchro et widgets en arrière-plan",
        description = if (status.ignoringBatteryOptimizations) {
            "Optimisation de la batterie désactivée : les ajouts de l’autre et les widgets restent à jour."
        } else if (status.honorLike) {
            "Optimisation de la batterie active : sur Honor / Huawei, l’appli est fermée en arrière-plan, " +
                "synchro et widgets prennent du retard."
        } else {
            "Optimisation de la batterie active : synchro et widgets peuvent prendre du retard."
        },
        granted = status.ignoringBatteryOptimizations,
        actionLabel = "Désactiver l’optimisation",
        onAction = { SystemSettings.openBatteryOptimization(context) }
    )
    if (status.honorLike) {
        PermissionRow(
            icon = Icons.Rounded.RocketLaunch,
            title = "Lancement Honor",
            description = "Gestion manuelle d’Orbit : autorise le lancement automatique, le lancement secondaire " +
                "et l’activité en arrière-plan (état non lisible par l’appli).",
            granted = null,
            actionLabel = "Réglages de lancement",
            onAction = { SystemSettings.openHonorStartupManager(context) }
        )
    }
}

/** Réglages > Mises à jour : version installée, vérification manuelle, état. */
@Composable
fun UpdateSettings(
    version: String,
    autoCheck: Boolean,
    state: UpdateCheckState,
    onCheck: () -> Unit,
    onShow: () -> Unit
) {
    Text("Version installée : $version (${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.titleMedium)
    Text(
        if (autoCheck) {
            "Les nouvelles versions publiées sur GitHub sont recherchées au lancement, au plus toutes les 6 heures."
        } else {
            "Version de développement : pas de recherche automatique."
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    AnimatedContent(
        targetState = state,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        contentKey = { it::class },
        label = "update-check"
    ) { current ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            when (current) {
                UpdateCheckState.Idle -> Unit
                UpdateCheckState.Checking -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LoadingIndicator(Modifier.size(32.dp))
                    Text("Recherche d’une mise à jour…", style = MaterialTheme.typography.bodyMedium)
                }
                UpdateCheckState.UpToDate -> Text(
                    "Orbit est à jour.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                is UpdateCheckState.Available -> {
                    Text("Version ${current.info.tag} disponible.", style = MaterialTheme.typography.bodyLarge)
                    Button(shapes = ButtonDefaults.shapes(), onClick = onShow, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text("Voir la mise à jour")
                    }
                }
                is UpdateCheckState.Failed -> Text(
                    current.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
    OutlinedButton(
        shapes = ButtonDefaults.shapes(),
        onClick = onCheck,
        enabled = state != UpdateCheckState.Checking,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    ) { Text("Vérifier maintenant") }
}
