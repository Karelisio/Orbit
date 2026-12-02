@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.karelisio.orbit.ui.onboarding

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.graphics.shapes.RoundedPolygon
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.karelisio.orbit.system.SystemSettings
import io.karelisio.orbit.ui.LocalAppContainer
import io.karelisio.orbit.ui.components.PermissionBadge
import io.karelisio.orbit.ui.components.PermissionStatus
import io.karelisio.orbit.ui.components.OrbitingStars
import io.karelisio.orbit.ui.components.ShapeBadge
import io.karelisio.orbit.ui.components.rememberNotificationRequest
import io.karelisio.orbit.ui.components.rememberPermissionStatus
import io.karelisio.orbit.ui.pairing.PairingScreen
import io.karelisio.orbit.ui.theme.LocalAnimationsEnabled
import kotlin.math.absoluteValue
import kotlinx.coroutines.launch

/**
 * Premier lancement d'une installation neuve : présentation, création ou
 * rejoint de l'espace, puis une page par autorisation (chacune pouvant être
 * remise à plus tard, état relu au retour dans l'appli) et page finale.
 * [onDone] → l'appli.
 */
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val session by LocalAppContainer.current.sessionStore.session.collectAsStateWithLifecycle()
    val paired = session != null
    val pages = remember(paired) { onboardingPages(Build.VERSION.SDK_INT, paired) }
    val pagerState = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    val permissions = rememberPermissionStatus()
    val animations = LocalAnimationsEnabled.current
    val pageSpec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    val goTo: (Int) -> Unit = { page ->
        scope.launch {
            if (animations) pagerState.animateScrollToPage(page, animationSpec = pageSpec) else pagerState.scrollToPage(page)
        }
    }

    // Espace créé ou rejoint sur la page d'appairage : page suivante d'office.
    var wasPaired by rememberSaveable { mutableStateOf(paired) }
    LaunchedEffect(paired) {
        if (paired && !wasPaired) {
            val next = pages.indexOf(OnboardingPage.PAIRING) + 1
            if (pagerState.currentPage == next - 1 && next in pages.indices) {
                if (animations) pagerState.animateScrollToPage(next, animationSpec = pageSpec) else pagerState.scrollToPage(next)
            }
        }
        wasPaired = paired
    }
    BackHandler(enabled = pagerState.currentPage > 0) { goTo(pagerState.currentPage - 1) }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                flingBehavior = PagerDefaults.flingBehavior(
                    state = pagerState,
                    snapAnimationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()
                )
            ) { index ->
                val page = pages[index]
                val offset = if (animations) pagerState.offsetOf(index) else 0f
                if (page == OnboardingPage.PAIRING && !paired) {
                    // L'écran d'appairage défile déjà lui-même.
                    Box(Modifier.fillMaxSize().pageTransition(offset)) {
                        PairingScreen(
                            title = "Votre espace",
                            subtitle = "Créez-le sur un premier téléphone, puis rejoignez-le avec un code sur l’autre."
                        )
                    }
                } else {
                    OnboardingPageContent(page = page, permissions = permissions, pageOffset = offset)
                }
            }
            val page = pages[pagerState.currentPage.coerceIn(pages.indices)]
            BottomBar(
                pagerState = pagerState,
                action = onboardingAction(page, paired, permissions.grantedFor(page)),
                onNext = { goTo(pagerState.currentPage + 1) },
                onDone = onDone
            )
        }
    }
}

/** Autorisation demandée par [page] : accordée ou non, null pour une page sans autorisation. */
private fun PermissionStatus.grantedFor(page: OnboardingPage): Boolean? = when (page) {
    OnboardingPage.NOTIFICATIONS -> notifications
    OnboardingPage.EXACT_ALARMS -> exactAlarms
    OnboardingPage.INSTALL -> canInstallPackages
    OnboardingPage.BATTERY -> ignoringBatteryOptimizations
    else -> null
}

/** Décalage signé de la page [page] par rapport à l'écran (0 = centrée, ±1 = hors champ). */
private fun PagerState.offsetOf(page: Int): Float = (currentPage - page) + currentPageOffsetFraction

/** Page qui s'éloigne : légèrement réduite et estompée. */
private fun Modifier.pageTransition(pageOffset: Float): Modifier = graphicsLayer {
    val distance = pageOffset.absoluteValue.coerceIn(0f, 1f)
    val scale = lerp(1f, 0.88f, distance)
    scaleX = scale
    scaleY = scale
    alpha = lerp(1f, 0.3f, distance)
}

@Composable
private fun OnboardingPageContent(page: OnboardingPage, permissions: PermissionStatus, pageOffset: Float) {
    val context = LocalContext.current
    val requestNotifications = rememberNotificationRequest()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .pageTransition(pageOffset)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically)
    ) {
        val (shape, icon) = page.illustration()
        ShapeBadge(
            polygon = shape,
            color = MaterialTheme.colorScheme.primaryContainer,
            size = 176.dp,
            // Parallaxe : l'illustration glisse plus vite que le texte.
            modifier = Modifier.graphicsLayer { translationX = pageOffset * size.width * 0.5f }
        ) {
            if (icon == null) {
                // Bienvenue : la signature d'Orbit, les deux astres en orbite.
                OrbitingStars(
                    size = 150.dp,
                    ringColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f),
                    bigStarColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    smallStarColor = MaterialTheme.colorScheme.tertiary
                )
            } else {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(64.dp))
            }
        }
        when (page) {
            OnboardingPage.WELCOME -> {
                PageTitle("Bienvenue dans Orbit")
                PageText("Votre calendrier à deux : événements, tâches, budget et journal partagés entre vos deux téléphones.")
            }
            OnboardingPage.PAIRING -> {
                PageTitle("Espace relié")
                PageText("Ce téléphone est relié à votre espace. Encore quelques réglages pour que les rappels arrivent à l’heure.")
            }
            OnboardingPage.NOTIFICATIONS -> {
                PageTitle("Rappels d’événements")
                PageText("Orbit vous prévient avant un rendez-vous ou un anniversaire. Android demande d’autoriser ses notifications.")
                PermissionAction(
                    granted = permissions.notifications,
                    grantedText = "Notifications autorisées",
                    actionLabel = "Autoriser",
                    onAction = requestNotifications
                )
            }
            OnboardingPage.EXACT_ALARMS -> {
                PageTitle("Rappels à l’heure")
                PageText(
                    "Pour économiser la batterie, Android peut retarder un rappel. Le réglage « Alarmes et rappels » " +
                        "permet à Orbit de le faire sonner à l’heure exacte, même téléphone en veille."
                )
                PermissionAction(
                    granted = permissions.exactAlarms,
                    grantedText = "Rappels à l’heure exacte",
                    actionLabel = "Autoriser",
                    onAction = { SystemSettings.openExactAlarmSettings(context) }
                )
            }
            OnboardingPage.INSTALL -> {
                PageTitle("Mises à jour intégrées")
                PageText(
                    "Orbit n’est pas sur le Play Store : les nouvelles versions s’installent depuis l’appli. " +
                        "Android demande pour ça d’autoriser Orbit à installer des applis."
                )
                PermissionAction(
                    granted = permissions.canInstallPackages,
                    grantedText = "Orbit peut installer ses mises à jour",
                    actionLabel = "Autoriser",
                    onAction = { SystemSettings.openUnknownSources(context) }
                )
            }
            OnboardingPage.BATTERY -> {
                PageTitle("Synchro et widgets à jour")
                PageText(
                    "Pour que les ajouts de l’autre arrivent tout de suite et que les widgets suivent, Orbit doit " +
                        "échapper à l’optimisation de la batterie. Elle consomme très peu : elle ne se réveille " +
                        "que quand quelque chose change."
                )
                if (permissions.honorLike) {
                    PageText(
                        "Sur Honor / Huawei (MagicOS), c’est indispensable : sans ça, l’appli est fermée en arrière-plan. " +
                            "Autorise aussi le lancement automatique et l’activité en arrière-plan dans les réglages de lancement."
                    )
                }
                PermissionAction(
                    granted = permissions.ignoringBatteryOptimizations,
                    grantedText = "Optimisation de la batterie désactivée pour Orbit",
                    actionLabel = "Désactiver l’optimisation",
                    onAction = { SystemSettings.openBatteryOptimization(context) }
                )
                if (permissions.honorLike) {
                    OutlinedButton(
                        shapes = ButtonDefaults.shapes(),
                        onClick = { SystemSettings.openHonorStartupManager(context) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("Réglages de lancement Honor") }
                }
            }
            OnboardingPage.READY -> {
                PageTitle("Tout est prêt")
                PageText("Les autorisations restent modifiables dans Réglages › Autorisations.")
            }
        }
    }
}

private fun OnboardingPage.illustration(): Pair<RoundedPolygon, ImageVector?> = when (this) {
    OnboardingPage.WELCOME -> MaterialShapes.Cookie12Sided to null
    OnboardingPage.PAIRING -> MaterialShapes.Clover4Leaf to Icons.Rounded.Favorite
    OnboardingPage.NOTIFICATIONS -> MaterialShapes.SoftBurst to Icons.Rounded.Notifications
    OnboardingPage.EXACT_ALARMS -> MaterialShapes.Cookie9Sided to Icons.Rounded.Alarm
    OnboardingPage.INSTALL -> MaterialShapes.Flower to Icons.Rounded.SystemUpdate
    OnboardingPage.BATTERY -> MaterialShapes.Clover8Leaf to Icons.Rounded.BatteryChargingFull
    OnboardingPage.READY -> MaterialShapes.Sunny to Icons.Rounded.Done
}

@Composable
private fun PageTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.headlineMedium,
        textAlign = TextAlign.Center,
        modifier = Modifier.widthIn(max = 420.dp).semantics { heading() }
    )
}

@Composable
private fun PageText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.widthIn(max = 420.dp)
    )
}

/** Bouton d'autorisation, remplacé par « ✓ … » une fois accordée (relu au retour des réglages). */
@Composable
private fun PermissionAction(granted: Boolean, grantedText: String, actionLabel: String, onAction: () -> Unit) {
    AnimatedContent(
        targetState = granted,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "permission-action"
    ) { ok ->
        if (ok) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(grantedText, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PermissionBadge(granted = false)
                FilledTonalButton(shapes = ButtonDefaults.shapes(), onClick = onAction, modifier = Modifier.heightIn(min = 48.dp)) { Text(actionLabel) }
            }
        }
    }
}

@Composable
private fun BottomBar(pagerState: PagerState, action: OnboardingAction, onNext: () -> Unit, onDone: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 80.dp)
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PageIndicator(pagerState, Modifier.weight(1f))
        when (action) {
            OnboardingAction.NONE -> Unit
            OnboardingAction.DONE -> Button(shapes = ButtonDefaults.shapes(), onClick = onDone, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Commencer")
            }
            OnboardingAction.LATER -> TextButton(shapes = ButtonDefaults.shapes(), onClick = onNext, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Plus tard")
            }
            OnboardingAction.NEXT -> Button(shapes = ButtonDefaults.shapes(), onClick = onNext, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Suivant")
            }
        }
    }
}

/** Points de page : celui de la page courante s'allonge. */
@Composable
private fun PageIndicator(pagerState: PagerState, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.semantics {
            contentDescription = "Page ${pagerState.currentPage + 1} sur ${pagerState.pageCount}"
        },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(pagerState.pageCount) { index ->
            val selected = pagerState.currentPage == index
            val width by animateDpAsState(if (selected) 28.dp else 8.dp, label = "dot-width")
            val color by animateColorAsState(
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                label = "dot-color"
            )
            Box(
                Modifier
                    .size(width = width, height = 8.dp)
                    .background(color, CircleShape)
            )
        }
    }
}
