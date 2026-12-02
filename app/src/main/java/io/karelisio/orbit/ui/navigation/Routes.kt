package io.karelisio.orbit.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.karelisio.orbit.data.prefs.NavTab
import kotlin.reflect.KClass
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

/** Calendrier, ouvert sur [date] (« aaaa-mm-jj », lien profond du widget) ou sur aujourd'hui. */
@Serializable
data class CalendarRoute(val date: String? = null)

@Serializable
data object TasksRoute

@Serializable
data object BudgetRoute

@Serializable
data object JournalRoute

@Serializable
data object SettingsRoute

/** Destinations de la barre de navigation ([tab] null : toujours affichée). */
enum class TopLevelDestination(
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
    val routeClass: KClass<*>,
    val tab: NavTab?,
) {
    HOME("Accueil", Icons.Outlined.Home, Icons.Rounded.Home, HomeRoute::class, null),
    CALENDAR("Calendrier", Icons.Outlined.CalendarMonth, Icons.Rounded.CalendarMonth, CalendarRoute::class, NavTab.CALENDAR),
    TASKS("Tâches", Icons.Outlined.TaskAlt, Icons.Rounded.TaskAlt, TasksRoute::class, NavTab.TASKS),
    BUDGET("Budget", Icons.Outlined.Savings, Icons.Rounded.Savings, BudgetRoute::class, NavTab.BUDGET),
    JOURNAL("Journal", Icons.Outlined.AutoStories, Icons.Rounded.AutoStories, JournalRoute::class, NavTab.JOURNAL);

    /** Route à ouvrir depuis la barre. */
    val route: Any
        get() = when (this) {
            HOME -> HomeRoute
            CALENDAR -> CalendarRoute()
            TASKS -> TasksRoute
            BUDGET -> BudgetRoute
            JOURNAL -> JournalRoute
        }
}

/** Destinations visibles selon les onglets choisis (l'Accueil toujours en tête). */
fun visibleDestinations(tabs: Set<NavTab>): List<TopLevelDestination> =
    TopLevelDestination.entries.filter { it.tab == null || it.tab in tabs }

/**
 * Hauteur à laisser libre en bas d'un écran défilant pour que son contenu
 * passe au-dessus de la barre flottante (barre de navigation système comprise).
 */
val LocalBottomBarSpace = compositionLocalOf { 0.dp }

/** Hauteur de la barre flottante et ses marges (hors barre système). */
val FLOATING_BAR_SPACE: Dp = 96.dp
