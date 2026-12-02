@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package io.karelisio.orbit.ui.settings

import android.content.ClipData
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PhonelinkSetup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.karelisio.orbit.BuildConfig
import io.karelisio.orbit.data.api.SpaceInfo
import io.karelisio.orbit.data.prefs.HomeSection
import io.karelisio.orbit.data.prefs.NavTab
import io.karelisio.orbit.data.prefs.WidgetFontScale
import io.karelisio.orbit.ui.DELETE_CONFIRMATION
import io.karelisio.orbit.ui.components.Cascade
import io.karelisio.orbit.ui.components.CascadeItem
import io.karelisio.orbit.ui.components.CollectMessages
import io.karelisio.orbit.ui.components.ConfirmDialog
import io.karelisio.orbit.ui.components.DateField
import io.karelisio.orbit.ui.components.SwitchRow
import io.karelisio.orbit.ui.components.rememberCascade
import io.karelisio.orbit.ui.components.rememberPermissionStatus
import io.karelisio.orbit.ui.components.screenInsets
import io.karelisio.orbit.ui.isDeleteConfirmation
import io.karelisio.orbit.ui.leaveMessage
import io.karelisio.orbit.ui.navigation.LocalBottomBarSpace
import io.karelisio.orbit.ui.orbitViewModel
import io.karelisio.orbit.ui.theme.ThemeMode
import io.karelisio.orbit.ui.unlinkMessage
import java.time.LocalDate
import kotlinx.coroutines.launch

/** Réglages : espace, Wenn, apparence, calendrier et widgets, autorisations, mises à jour, fermeture brutale. */
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val viewModel = orbitViewModel { SettingsViewModel(it) }
    val space by viewModel.space.collectAsStateWithLifecycle()
    val isOwner by viewModel.isOwner.collectAsStateWithLifecycle()
    val pending by viewModel.pending.collectAsStateWithLifecycle()
    val spaceBusy by viewModel.spaceBusy.collectAsStateWithLifecycle()
    val code by viewModel.code.collectAsStateWithLifecycle()
    val codeBusy by viewModel.codeBusy.collectAsStateWithLifecycle()
    val leaving by viewModel.leaving.collectAsStateWithLifecycle()
    val wennLinked by viewModel.wennLinked.collectAsStateWithLifecycle()
    val wennError by viewModel.wennError.collectAsStateWithLifecycle()
    val wennProblem by viewModel.wennProblem.collectAsStateWithLifecycle()
    val wennBusy by viewModel.wennBusy.collectAsStateWithLifecycle()
    val crash by viewModel.crash.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val preferThemeImage by viewModel.preferThemeImage.collectAsStateWithLifecycle()
    val themeImage by viewModel.themeImage.collectAsStateWithLifecycle()
    val imageBusy by viewModel.imageBusy.collectAsStateWithLifecycle()
    val homeSections by viewModel.homeSections.collectAsStateWithLifecycle()
    val navTabs by viewModel.navTabs.collectAsStateWithLifecycle()
    val showPeriodInCalendar by viewModel.showPeriodInCalendar.collectAsStateWithLifecycle()
    val showPeriodInWidget by viewModel.showPeriodInWidget.collectAsStateWithLifecycle()
    val widgetFontScale by viewModel.widgetFontScale.collectAsStateWithLifecycle()
    val updateCheck by viewModel.updateCheck.collectAsStateWithLifecycle()
    val permissions = rememberPermissionStatus()
    val snackbarHostState = remember { SnackbarHostState() }
    CollectMessages(viewModel.messages, snackbarHostState)

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.saveThemeImage(uri)
    }
    var confirmUnlink by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    var confirmWennUnlink by remember { mutableStateOf(false) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = screenInsets(),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("Réglages") },
                subtitle = space?.let { { Text("${it.couple.name} · ${if (isOwner) "titulaire" else "partenaire"}") } },
                navigationIcon = {
                    IconButton(shapes = IconButtonDefaults.shapes(), onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Retour")
                    }
                },
                scrollBehavior = scrollBehavior
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        val cascade = rememberCascade()
        Column(
            modifier = Modifier
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = LocalBottomBarSpace.current),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            crash?.takeIf { it.unseen }?.let { current ->
                CrashAlertCard(current, onSeen = viewModel::markCrashSeen)
            }

            SettingsSection("Espace", 0, cascade) {
                SpaceSettings(
                    space = space,
                    isOwner = isOwner,
                    busy = spaceBusy,
                    codeBusy = codeBusy,
                    leaving = leaving,
                    onRename = viewModel::rename,
                    onTogetherSince = viewModel::setTogetherSince,
                    onCode = viewModel::requestCode,
                    onUnlink = { confirmUnlink = true },
                    onLeave = { confirmLeave = true }
                )
            }

            SettingsSection("Cycle (Wenn)", 1, cascade) {
                WennSettings(
                    linked = wennLinked,
                    problem = wennProblem,
                    error = wennError,
                    busy = wennBusy,
                    onLink = viewModel::linkWenn,
                    onInput = viewModel::clearWennError,
                    onUnlink = { confirmWennUnlink = true }
                )
            }

            SettingsSection("Apparence", 2, cascade) {
                Text("Thème", style = MaterialTheme.typography.titleSmall)
                ThemePicker(themeMode, viewModel::setThemeMode)
                HorizontalDivider()
                ThemeImageSettings(
                    image = themeImage,
                    busy = imageBusy,
                    preferImage = preferThemeImage,
                    onPick = { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    onPreferImage = viewModel::setPreferThemeImage,
                    onClear = viewModel::clearThemeImage
                )
                HorizontalDivider()
                Text("Sections de l’accueil", style = MaterialTheme.typography.titleSmall)
                HomeSection.entries.forEach { section ->
                    SwitchRow(section.label, section in homeSections) { viewModel.setHomeSectionVisible(section, it) }
                }
                HorizontalDivider()
                Text("Onglets affichés en bas", style = MaterialTheme.typography.titleSmall)
                HintText("« Accueil » reste toujours affiché.")
                NavTab.entries.forEach { tab ->
                    SwitchRow(tab.label, tab in navTabs) { viewModel.setNavTabVisible(tab, it) }
                }
                HintText("Propre à ce téléphone.")
            }

            SettingsSection("Calendrier et widgets", 3, cascade) {
                SwitchRow("Afficher discrètement les règles (Wenn) dans le calendrier", showPeriodInCalendar, onChange = viewModel::setShowPeriodInCalendar)
                SwitchRow("Afficher discrètement les règles (Wenn) sur le widget", showPeriodInWidget, onChange = viewModel::setShowPeriodInWidget)
                HorizontalDivider()
                Text("Taille du texte des widgets", style = MaterialTheme.typography.titleSmall)
                HintText("Widgets Tâches, Fusion et Journal, si la taille ne convient pas sur ton téléphone (chaque lanceur impose sa taille de tuile).")
                FontScalePicker(widgetFontScale, viewModel::setWidgetFontScale)
            }

            SettingsSection("Autorisations", 4, cascade) { PermissionSettings(permissions) }
            SettingsSection("Mises à jour", 5, cascade) {
                UpdateSettings(
                    version = viewModel.currentVersion,
                    autoCheck = viewModel.autoUpdateCheck,
                    state = updateCheck,
                    onCheck = viewModel::checkForUpdate,
                    onShow = viewModel::showUpdate
                )
            }
            SettingsSection("Dernière fermeture brutale", 6, cascade) {
                CrashSettings(crash, onCopied = viewModel::markCrashSeen, onClear = viewModel::clearCrash)
            }

            Text(
                "Orbit ${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 16.dp)
            )
        }
    }

    code?.let { current ->
        PairingCodeDialog(current, onDismiss = viewModel::dismissCode, onRenew = { viewModel.requestCode(current.forMe) })
    }
    if (confirmUnlink) {
        ConfirmDialog(
            title = "Délier ce téléphone ?",
            message = unlinkMessage(pending),
            confirmLabel = "Délier",
            onConfirm = {
                confirmUnlink = false
                viewModel.unlinkThisPhone()
            },
            onDismiss = { confirmUnlink = false }
        )
    }
    if (confirmLeave) {
        LeaveDialog(
            owner = isOwner,
            onConfirm = {
                confirmLeave = false
                viewModel.leaveSpace()
            },
            onDismiss = { confirmLeave = false }
        )
    }
    if (confirmWennUnlink) {
        ConfirmDialog(
            title = "Délier Wenn ?",
            message = "Le cycle ne s’affichera plus dans Orbit sur ce téléphone. Rien n’est effacé dans Wenn.",
            confirmLabel = "Délier",
            onConfirm = {
                confirmWennUnlink = false
                viewModel.unlinkWenn()
            },
            onDismiss = { confirmWennUnlink = false }
        )
    }
}

@Composable
private fun SettingsSection(title: String, index: Int, cascade: Cascade, content: @Composable ColumnScope.() -> Unit) {
    CascadeItem(index, cascade) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { SettingsSectionContent(title, content) }
    }
}

@Composable
private fun SettingsSectionContent(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(start = 8.dp, top = 16.dp, bottom = 4.dp)
            .semantics { heading() }
    )
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
private fun HintText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun SpaceSettings(
    space: SpaceInfo?,
    isOwner: Boolean,
    busy: Boolean,
    codeBusy: Boolean,
    leaving: Boolean,
    onRename: (String) -> Unit,
    onTogetherSince: (LocalDate?) -> Unit,
    onCode: (forMe: Boolean) -> Unit,
    onUnlink: () -> Unit,
    onLeave: () -> Unit
) {
    val couple = space?.couple
    // Comme le web : seule la titulaire renomme l'espace.
    if (isOwner) {
        var name by rememberSaveable(couple?.name) { mutableStateOf(couple?.name.orEmpty()) }
        val canRename = !busy && name.isNotBlank() && name.trim() != couple?.name
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(MAX_SPACE_NAME) },
                label = { Text("Nom de l’espace") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (canRename) onRename(name) }),
                modifier = Modifier.weight(1f)
            )
            FilledTonalButton(
                shapes = ButtonDefaults.shapes(),
                onClick = { onRename(name) },
                enabled = canRename,
                modifier = Modifier.padding(top = 8.dp).heightIn(min = 48.dp)
            ) { Text("Renommer") }
        }
    } else if (couple != null) {
        Text(couple.name, style = MaterialTheme.typography.titleMedium)
    }

    Text("Ensemble depuis", style = MaterialTheme.typography.titleSmall)
    DateField(
        label = "Ensemble depuis",
        date = couple?.togetherSince?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
        placeholder = "Date de mise en couple",
        onPick = { onTogetherSince(it) },
        onClear = { onTogetherSince(null) },
        modifier = Modifier.fillMaxWidth()
    )

    if (couple?.partnerId != null) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.secondaryContainer)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Icon(Icons.Rounded.Link, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
            Text(
                "Partenaire relié·e — synchronisation active",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }

    HorizontalDivider()
    if (isOwner && couple?.partnerId == null) {
        Button(
            shapes = ButtonDefaults.shapes(),
            onClick = { onCode(false) },
            enabled = !codeBusy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        ) { Text("Lier mon/ma partenaire") }
    }
    OutlinedButton(
        shapes = ButtonDefaults.shapes(),
        onClick = { onCode(true) },
        enabled = !codeBusy,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    ) {
        Icon(Icons.Rounded.PhonelinkSetup, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.size(8.dp))
        Text("Relier un autre de mes téléphones")
    }
    AnimatedVisibility(codeBusy) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LoadingIndicator(Modifier.size(32.dp))
            Text("Génération du code…", style = MaterialTheme.typography.bodyMedium)
        }
    }

    HorizontalDivider()
    HintText("Délier ce téléphone efface ses données Orbit locales ; l’espace reste sur l’autre téléphone.")
    OutlinedButton(
        shapes = ButtonDefaults.shapes(),
        onClick = onUnlink,
        enabled = !leaving,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    ) {
        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.size(8.dp))
        Text("Délier ce téléphone")
    }
    FilledTonalButton(
        shapes = ButtonDefaults.shapes(),
        onClick = onLeave,
        enabled = !leaving,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        ),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    ) {
        if (leaving) {
            LoadingIndicator(Modifier.size(28.dp), color = MaterialTheme.colorScheme.onErrorContainer)
            Spacer(Modifier.size(8.dp))
            Text("Un instant…")
        } else {
            Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text(if (isOwner) "Supprimer l’espace" else "Quitter l’espace")
        }
    }
}

/** Confirmation de départ ; la titulaire tape en plus « SUPPRIMER » (suppression définitive). */
@Composable
private fun LeaveDialog(owner: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    val canConfirm = !owner || isDeleteConfirmation(typed)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (owner) "Supprimer l’espace ?" else "Quitter l’espace ?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(leaveMessage(owner))
                if (owner) {
                    OutlinedTextField(
                        value = typed,
                        onValueChange = { typed = it },
                        label = { Text("Tape $DELETE_CONFIRMATION pour confirmer") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            TextButton(shapes = ButtonDefaults.shapes(), onClick = onConfirm, enabled = canConfirm) {
                Text(
                    if (owner) "Supprimer" else "Quitter",
                    color = if (canConfirm) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        dismissButton = {
            TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text("Annuler") }
        }
    )
}

@Composable
private fun WennSettings(
    linked: Boolean,
    problem: String?,
    error: String?,
    busy: Boolean,
    onLink: (String, () -> Unit) -> Unit,
    onInput: () -> Unit,
    onUnlink: () -> Unit
) {
    if (problem != null) {
        Text(problem, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
    }
    if (linked) {
        HintText("Relié à Wenn : le résumé du cycle (lecture seule) s’affiche sur l’accueil, le calendrier et le widget.")
        OutlinedButton(
            shapes = ButtonDefaults.shapes(),
            onClick = onUnlink,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        ) { Text(if (busy) "Un instant…" else "Délier Wenn") }
    } else {
        HintText("Dans Wenn (téléphone de la titulaire) : Réglages → « Lier à Orbit », puis colle ici le jeton affiché (il commence par « orb_ »).")
        var token by rememberSaveable { mutableStateOf("") }
        val submit = { if (token.isNotBlank() && !busy) onLink(token) { token = "" } }
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = token,
                onValueChange = {
                    token = it
                    onInput()
                },
                placeholder = { Text("orb_…") },
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier.weight(1f)
            )
            FilledTonalButton(
                shapes = ButtonDefaults.shapes(),
                onClick = submit,
                enabled = token.isNotBlank() && !busy,
                modifier = Modifier.padding(top = 4.dp).heightIn(min = 48.dp)
            ) {
                if (busy) LoadingIndicator(Modifier.size(24.dp)) else Text("Lier")
            }
        }
    }
}

/** Fermeture brutale pas encore vue : mise en avant en haut des Réglages. */
@Composable
private fun CrashAlertCard(crash: CrashUi, onSeen: () -> Unit) {
    val copy = rememberCopyText()
    val scheme = MaterialTheme.colorScheme
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = scheme.errorContainer, contentColor = scheme.onErrorContainer),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.BugReport, contentDescription = null)
                Text("Orbit s’est fermé brutalement", style = MaterialTheme.typography.titleMedium)
            }
            Text(
                "Le ${crash.date}. Le détail est en bas de cette page (« Dernière fermeture brutale ») : copie-le pour le transmettre.",
                style = MaterialTheme.typography.bodyMedium
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.align(Alignment.End)) {
                TextButton(shapes = ButtonDefaults.shapes(), onClick = onSeen) {
                    Text("OK", color = scheme.onErrorContainer)
                }
                FilledTonalButton(
                    shapes = ButtonDefaults.shapes(),
                    onClick = {
                        copy(crash.shareText)
                        onSeen()
                    }
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Copier")
                }
            }
        }
    }
}

/** Détail de la dernière fermeture brutale : date, trace sélectionnable, Copier / Effacer. */
@Composable
private fun CrashSettings(crash: CrashUi?, onCopied: () -> Unit, onClear: () -> Unit) {
    if (crash == null) {
        HintText("Aucune fermeture brutale enregistrée.")
        return
    }
    val copy = rememberCopyText()
    Text("Le ${crash.date}", style = MaterialTheme.typography.titleSmall)
    HintText("Orbit ${crash.version} · fil « ${crash.thread} »")
    SelectionContainer {
        Text(
            crash.trace,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 280.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .verticalScroll(rememberScrollState())
                .padding(12.dp)
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        FilledTonalButton(
            shapes = ButtonDefaults.shapes(),
            onClick = {
                copy(crash.shareText)
                onCopied()
            }
        ) {
            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text("Copier")
        }
        TextButton(shapes = ButtonDefaults.shapes(), onClick = onClear) { Text("Effacer") }
    }
}

/** Copie un texte dans le presse-papiers. */
@Composable
private fun rememberCopyText(): (String) -> Unit {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    return remember(clipboard, scope) {
        { text -> scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Orbit", text))) } }
    }
}

@Composable
private fun ThemeImageSettings(
    image: ImageBitmap?,
    busy: Boolean,
    preferImage: Boolean,
    onPick: () -> Unit,
    onPreferImage: (Boolean) -> Unit,
    onClear: () -> Unit
) {
    Text("Image de thème", style = MaterialTheme.typography.titleSmall)
    HintText("Les couleurs de l’app s’accordent à l’image choisie (sans image, elles suivent le fond d’écran). Propre à ce téléphone.")
    if (image != null) {
        Image(
            bitmap = image,
            contentDescription = "Image de thème choisie",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(16.dp))
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        FilledTonalButton(shapes = ButtonDefaults.shapes(), onClick = onPick, enabled = !busy) {
            Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text(if (busy) "Chargement…" else "Choisir une image")
        }
        if (image != null) {
            TextButton(shapes = ButtonDefaults.shapes(), onClick = onClear) { Text("Retirer l’image") }
        }
    }
    if (image != null) {
        SwitchRow("Préférer l’image de thème au fond d’écran", preferImage, onChange = onPreferImage)
    }
}

private data class ThemeOption(val mode: ThemeMode, val icon: ImageVector)

private val THEME_OPTIONS = listOf(
    ThemeOption(ThemeMode.SYSTEM, Icons.Rounded.BrightnessAuto),
    ThemeOption(ThemeMode.LIGHT, Icons.Rounded.LightMode),
    ThemeOption(ThemeMode.DARK, Icons.Rounded.DarkMode)
)

@Composable
private fun ThemePicker(selected: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        THEME_OPTIONS.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option.mode == selected,
                onClick = { onSelect(option.mode) },
                shape = SegmentedButtonDefaults.itemShape(index, THEME_OPTIONS.size),
                icon = {
                    SegmentedButtonDefaults.Icon(active = option.mode == selected) {
                        Icon(option.icon, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                },
                label = { Text(option.mode.label) }
            )
        }
    }
}

@Composable
private fun FontScalePicker(selected: WidgetFontScale, onSelect: (WidgetFontScale) -> Unit) {
    val options = WidgetFontScale.entries
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, scale ->
            SegmentedButton(
                selected = scale == selected,
                onClick = { onSelect(scale) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
                label = { Text(scale.label) }
            )
        }
    }
}

/** Longueur maximale d'un nom d'espace côté Worker. */
private const val MAX_SPACE_NAME = 60
