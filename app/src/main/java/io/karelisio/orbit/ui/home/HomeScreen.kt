@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.karelisio.orbit.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.karelisio.orbit.R
import io.karelisio.orbit.data.prefs.HomeSection
import io.karelisio.orbit.logic.CyclePhase
import io.karelisio.orbit.logic.CycleStatus
import io.karelisio.orbit.logic.cycleDetailLabel
import io.karelisio.orbit.logic.cyclePhaseLabel
import io.karelisio.orbit.ui.LocalAppContainer
import io.karelisio.orbit.ui.LocalSplashGate
import io.karelisio.orbit.ui.components.CascadeItem
import io.karelisio.orbit.ui.components.CompactEmptyState
import io.karelisio.orbit.ui.components.RollingText
import io.karelisio.orbit.ui.components.animateItemExpressive
import io.karelisio.orbit.ui.components.rememberCascade
import io.karelisio.orbit.ui.components.CollectMessages
import io.karelisio.orbit.ui.components.Dot
import io.karelisio.orbit.ui.components.EmptyText
import io.karelisio.orbit.ui.components.ListCard
import io.karelisio.orbit.ui.components.SectionTitle
import io.karelisio.orbit.ui.components.ShapeBadge
import io.karelisio.orbit.ui.components.rememberPermissionStatus
import io.karelisio.orbit.ui.components.screenInsets
import io.karelisio.orbit.ui.journal.JournalNoteUi
import io.karelisio.orbit.ui.navigation.LocalBottomBarSpace
import io.karelisio.orbit.ui.orbitViewModel
import io.karelisio.orbit.ui.tasks.TaskCheckRows
import io.karelisio.orbit.ui.tasks.TaskRowUi
import io.karelisio.orbit.ui.theme.LocalAnimationsEnabled
import io.karelisio.orbit.ui.theme.rememberPersonColors

@Composable
fun HomeScreen(
    onOpenSettings: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenTasks: () -> Unit,
    onOpenJournal: () -> Unit
) {
    val viewModel = orbitViewModel { HomeViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    CollectMessages(viewModel.messages, snackbarHostState)
    val cascade = rememberCascade(contentShown = state.loaded)
    val animations = LocalAnimationsEnabled.current
    // L'écran de démarrage part dès que l'accueil a son contenu (Room lu).
    val splashGate = LocalSplashGate.current
    LaunchedEffect(state.loaded) { if (state.loaded) splashGate?.markReady() }

    Scaffold(
        contentWindowInsets = screenInsets(),
        snackbarHost = { SnackbarHost(snackbarHostState, Modifier.padding(bottom = LocalBottomBarSpace.current)) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = LocalBottomBarSpace.current),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "header") { HomeHeader(onOpenSettings) }
            if (!state.loaded) return@LazyColumn
            val sections = state.sections
            // Rang de chaque carte dans la cascade d'apparition.
            var rank = 0
            fun LazyListScope.card(key: String, content: @Composable () -> Unit) {
                val index = rank++
                item(key = key) { CascadeItem(index, cascade, Modifier.animateItemExpressive(this)) { content() } }
            }
            if (HomeSection.TOGETHER in sections) {
                card("together") { TogetherCard(state.together, onOpenSettings) }
            }
            if (HomeSection.CYCLE in sections) {
                val cycle = state.cycle
                val problem = state.wennProblem
                when {
                    !state.wennLinked -> card("wenn") {
                        LinkWennCard("Relier à Wenn", problem ?: "Le résumé du cycle s’affichera ici. Lien à faire dans Réglages.", onOpenSettings)
                    }
                    cycle != null -> card("cycle") { CycleCard(cycle, problem) }
                    problem != null -> card("wenn") { LinkWennCard("Lien avec Wenn", problem, onOpenSettings) }
                }
            }
            if (HomeSection.EVENTS in sections) {
                card("events") { EventsSection(state.upcoming, onOpenCalendar) }
            }
            if (HomeSection.TASKS in sections) {
                card("tasks") { TasksSection(state.pendingTasks, { viewModel.toggleTask(it.task, animations) }, onOpenTasks) }
            }
            if (HomeSection.JOURNAL in sections) {
                card("journal") { LastNoteSection(state.lastNote, onOpenJournal) }
            }
            if (sections.isEmpty()) {
                item(key = "empty") {
                    EmptyText("Toutes les sections sont masquées — réactive-les dans Réglages.")
                }
            }
        }
    }
}

@Composable
private fun HomeHeader(onOpenSettings: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        ShapeBadge(MaterialShapes.Cookie12Sided, MaterialTheme.colorScheme.primaryContainer, size = 48.dp) {
            Icon(
                painterResource(R.drawable.ic_launcher_monochrome),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(48.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            "Orbit",
            style = MaterialTheme.typography.displaySmallEmphasized,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f)
        )
        SettingsButton(onOpenSettings)
    }
}

/** Bouton Réglages, avec pastille si une mise à jour attend ou si les rappels sont compromis (autorisation). */
@Composable
private fun SettingsButton(onClick: () -> Unit) {
    val permissions = rememberPermissionStatus()
    val update by LocalAppContainer.current.updateManager.available.collectAsStateWithLifecycle()
    val attention = permissions.needsAttention || update != null
    val label = when {
        update != null -> "Réglages (mise à jour disponible)"
        attention -> "Réglages (autorisation à vérifier)"
        else -> "Réglages"
    }
    FilledTonalIconButton(shapes = IconButtonDefaults.shapes(), onClick = onClick) {
        BadgedBox(badge = { if (attention) Badge() }) {
            Icon(Icons.Rounded.Settings, contentDescription = label)
        }
    }
}

@Composable
private fun TogetherCard(together: TogetherUi?, onOpenSettings: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ShapeBadge(MaterialShapes.Heart, scheme.primary, size = 56.dp) {
                Icon(Icons.Rounded.Favorite, contentDescription = null, tint = scheme.onPrimary)
            }
            Column(Modifier.weight(1f)) {
                if (together == null) {
                    Text("Jours ensemble", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Ajoute votre date de départ dans Réglages pour voir le compteur.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    Text("Ensemble depuis", style = MaterialTheme.typography.labelLarge)
                    // Les chiffres roulent jusqu'à leur valeur au premier affichage.
                    RollingText(together.duration, style = MaterialTheme.typography.headlineMediumEmphasized)
                    RollingText(
                        "${together.totalDays} jours au total",
                        style = MaterialTheme.typography.bodyMedium,
                        staticSuffix = "· depuis le ${together.since}"
                    )
                }
            }
        }
    }
    val shape = RoundedCornerShape(32.dp)
    val colors = CardDefaults.cardColors(containerColor = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer)
    if (together == null) {
        Card(onClick = onOpenSettings, shape = shape, colors = colors, modifier = Modifier.fillMaxWidth()) { content() }
    } else {
        Card(shape = shape, colors = colors, modifier = Modifier.fillMaxWidth()) { content() }
    }
}

@Composable
private fun LinkWennCard(title: String, text: String, onOpenSettings: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Card(
        onClick = onOpenSettings,
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ShapeBadge(MaterialShapes.Flower, scheme.tertiaryContainer, size = 48.dp) {
                Icon(Icons.Rounded.Link, contentDescription = null, tint = scheme.onTertiaryContainer)
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CycleCard(status: CycleStatus, problem: String?) {
    val scheme = MaterialTheme.colorScheme
    Card(
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = scheme.tertiaryContainer, contentColor = scheme.onTertiaryContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ShapeBadge(MaterialShapes.Sunny, scheme.tertiary, size = 52.dp) {
                Icon(Icons.Rounded.WaterDrop, contentDescription = null, tint = scheme.onTertiary)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(cyclePhaseLabel(status.phase), style = MaterialTheme.typography.titleLarge)
                Text(cycleDetailLabel(status), style = MaterialTheme.typography.bodyMedium)
                val day = status.currentCycleDay
                if (day != null && day > 0 && status.phase != CyclePhase.REGLES) {
                    Text(
                        "Jour $day du cycle",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .background(scheme.onTertiaryContainer.copy(alpha = 0.1f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                if (problem != null) {
                    Text(problem, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
    }
}

@Composable
private fun EventsSection(upcoming: List<UpcomingEventUi>, onOpenCalendar: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("Prochains événements")
        if (upcoming.isEmpty()) {
            CompactEmptyState("Rien de prévu pour l’instant.")
        } else {
            ListCard {
                upcoming.forEachIndexed { index, event ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    UpcomingRow(event)
                }
            }
        }
        LinkButton("Voir le calendrier", onOpenCalendar)
    }
}

@Composable
private fun UpcomingRow(event: UpcomingEventUi) {
    val colors = rememberPersonColors(event.colorHex)
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Dot(colors.accent, size = 12.dp)
        Text(
            event.title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            event.countdown,
            style = MaterialTheme.typography.labelLarge,
            color = colors.onContainer,
            modifier = Modifier
                .background(colors.container, CircleShape)
                .padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun TasksSection(tasks: List<TaskRowUi>, onToggle: (TaskRowUi) -> Unit, onOpenTasks: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("Tâches en cours")
        // Dernière tâche cochée : la carte laisse place à l'état vide pendant le repli.
        val motion = MaterialTheme.motionScheme
        AnimatedContent(
            targetState = tasks.all { it.leaving },
            transitionSpec = {
                (fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()))
                    .using(SizeTransform(clip = false) { _, _ -> motion.defaultSpatialSpec() })
            },
            label = "tasks"
        ) { allDone ->
            if (allDone) {
                CompactEmptyState("Tout est fait ✨")
            } else {
                ListCard { TaskCheckRows(tasks, onToggle) }
            }
        }
        LinkButton("Voir toutes les tâches", onOpenTasks)
    }
}

@Composable
private fun LastNoteSection(note: JournalNoteUi?, onOpenJournal: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("Dernière note")
        if (note == null) {
            CompactEmptyState("Aucune note pour l’instant.")
        } else {
            val author = rememberPersonColors(note.authorColorHex)
            ListCard {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        note.entry.content,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            note.author,
                            style = MaterialTheme.typography.labelLarge,
                            color = author.onContainer,
                            modifier = Modifier
                                .background(author.container, CircleShape)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                        Text(note.date, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        LinkButton("Ouvrir le journal", onOpenJournal)
    }
}

@Composable
private fun LinkButton(label: String, onClick: () -> Unit) {
    TextButton(shapes = ButtonDefaults.shapes(), onClick = onClick) {
        Text(label)
        Spacer(Modifier.width(6.dp))
        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
    }
}
