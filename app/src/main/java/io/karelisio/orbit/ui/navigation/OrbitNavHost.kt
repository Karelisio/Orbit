@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.karelisio.orbit.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import io.karelisio.orbit.ui.LocalAppContainer
import io.karelisio.orbit.ui.budget.BudgetScreen
import io.karelisio.orbit.ui.calendar.CalendarScreen
import io.karelisio.orbit.ui.home.HomeScreen
import io.karelisio.orbit.ui.journal.JournalScreen
import io.karelisio.orbit.ui.settings.SettingsScreen
import io.karelisio.orbit.ui.tasks.TasksScreen
import kotlinx.coroutines.flow.filterNotNull

/**
 * Navigation de l'appli appairée : onglets (Accueil, Calendrier, Tâches,
 * Budget, Journal) sous une barre flottante, Réglages par-dessus l'Accueil.
 * Le geste retour prédictif est géré par navigation-compose : les
 * transitions « pop » (voir [predictiveBackExit]) sont jouées au rythme du
 * geste ; depuis un onglet, retour à l'Accueil.
 */
@Composable
fun OrbitNavHost() {
    val navController = rememberNavController()
    val container = LocalAppContainer.current
    val tabs by container.prefsStore.navTabs.collectAsStateWithLifecycle()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    val barVisible = destination != null && !destination.hasRoute<SettingsRoute>()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomSpace = navBarBottom + if (barVisible) FLOATING_BAR_SPACE else 16.dp

    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalBottomBarSpace provides bottomSpace) {
            NavHost(
                navController = navController,
                startDestination = HomeRoute,
                enterTransition = { fadeThroughIn() },
                exitTransition = { fadeThroughOut() },
                popEnterTransition = { fadeThroughIn() },
                // Retour (geste prédictif compris) : l'onglet rétrécit au rythme du doigt.
                popExitTransition = { predictiveBackExit() }
            ) {
                composable<HomeRoute>(
                    exitTransition = {
                        if (targetState.destination.hasRoute<SettingsRoute>()) sharedAxisXOut(forward = true) else fadeThroughOut()
                    },
                    popEnterTransition = {
                        if (initialState.destination.hasRoute<SettingsRoute>()) sharedAxisXIn(forward = false) else fadeThroughIn()
                    }
                ) { entry ->
                    HomeScreen(
                        onOpenSettings = { if (entry.isResumed()) navController.navigate(SettingsRoute) },
                        onOpenCalendar = { if (entry.isResumed()) navController.navigateTopLevel(TopLevelDestination.CALENDAR) },
                        onOpenTasks = { if (entry.isResumed()) navController.navigateTopLevel(TopLevelDestination.TASKS) },
                        onOpenJournal = { if (entry.isResumed()) navController.navigateTopLevel(TopLevelDestination.JOURNAL) }
                    )
                }
                composable<CalendarRoute> { entry ->
                    CalendarScreen(initialDate = entry.toRoute<CalendarRoute>().date)
                }
                composable<TasksRoute> { TasksScreen() }
                composable<BudgetRoute> { BudgetScreen() }
                composable<JournalRoute> { JournalScreen() }
                composable<SettingsRoute>(
                    enterTransition = { sharedAxisXIn(forward = true) },
                    popExitTransition = { predictiveBackExit() }
                ) {
                    SettingsScreen(onBack = dropUnlessResumed { navController.popBackStack() })
                }
            }
        }

        val motion = MaterialTheme.motionScheme
        AnimatedVisibility(
            visible = barVisible,
            enter = fadeIn(motion.defaultEffectsSpec()) + slideInVertically(motion.defaultSpatialSpec()) { it },
            exit = fadeOut(motion.fastEffectsSpec()) + slideOutVertically(motion.fastSpatialSpec()) { it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            FloatingNavBar(
                destinations = visibleDestinations(tabs),
                selected = destination?.topLevel(),
                onSelect = { navController.navigateTopLevel(it) }
            )
        }
    }

    // Lien profond io.karelisio.orbit://calendar?date=… (gardé jusqu'ici au
    // démarrage à froid) : onglet Calendrier ; le jour est sélectionné par le
    // CalendarViewModel, même si le calendrier est déjà affiché.
    val calendarRequests = container.calendarRequests
    LaunchedEffect(calendarRequests, navController) {
        calendarRequests.latest.filterNotNull().collect { request ->
            if (calendarRequests.claimNavigation(request)) navController.navigateTopLevel(TopLevelDestination.CALENDAR)
        }
    }
}

/** Onglet de la barre auquel appartient la destination courante. */
private fun NavDestination.topLevel(): TopLevelDestination? =
    TopLevelDestination.entries.firstOrNull { top -> hierarchy.any { it.hasRoute(top.routeClass) } }

/**
 * Ouvre un onglet : une seule copie de chaque, état gardé d'un onglet à
 * l'autre, et l'Accueil toujours en bas de pile (retour = Accueil).
 */
private fun NavHostController.navigateTopLevel(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** Évite les doubles navigations (double appui pendant une transition). */
private fun NavBackStackEntry.isResumed(): Boolean = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
