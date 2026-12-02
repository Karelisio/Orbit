@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.karelisio.orbit.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Barre de navigation flottante (Material 3 Expressive) : pilule au-dessus
 * du contenu, l'onglet courant s'élargit en bouton plein avec son libellé,
 * les autres restent des icônes.
 */
@Composable
fun FloatingNavBar(
    destinations: List<TopLevelDestination>,
    selected: TopLevelDestination?,
    onSelect: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val motion = MaterialTheme.motionScheme
    HorizontalFloatingToolbar(
        expanded = true,
        modifier = modifier,
        colors = FloatingToolbarDefaults.standardFloatingToolbarColors()
    ) {
        destinations.forEach { destination ->
            val isSelected = destination == selected
            ToggleButton(
                checked = isSelected,
                onCheckedChange = { onSelect(destination) },
                colors = ToggleButtonDefaults.colors(
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    checkedContainerColor = MaterialTheme.colorScheme.primary,
                    checkedContentColor = MaterialTheme.colorScheme.onPrimary
                ),
                // Icônes resserrées : cinq onglets tiennent sur un écran de 360 dp.
                contentPadding = PaddingValues(horizontal = if (isSelected) 16.dp else 10.dp),
                modifier = Modifier.semantics {
                    role = Role.Tab
                    this.selected = isSelected
                }
            ) {
                Icon(
                    if (isSelected) destination.selectedIcon else destination.icon,
                    contentDescription = if (isSelected) null else destination.label
                )
                // Libellé qui se déploie / se replie avec les ressorts du thème :
                // la pilule de l'onglet glisse d'une icône à l'autre sans à-coup.
                AnimatedVisibility(
                    visible = isSelected,
                    enter = fadeIn(motion.defaultEffectsSpec()) + expandHorizontally(motion.fastSpatialSpec()),
                    exit = fadeOut(motion.fastEffectsSpec()) + shrinkHorizontally(motion.fastSpatialSpec())
                ) {
                    Row {
                        Spacer(Modifier.width(8.dp))
                        Text(destination.label, maxLines = 1)
                    }
                }
            }
        }
    }
}
