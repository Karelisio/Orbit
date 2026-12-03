package io.karelisio.orbit.widget

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.Image
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProviders
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.RowScope
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.material3.ColorProviders as materialColorProviders
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.materialkolor.dynamicColorScheme
import io.karelisio.orbit.MainActivity
import io.karelisio.orbit.OrbitApp
import io.karelisio.orbit.R
import io.karelisio.orbit.ui.theme.BRAND_SEED
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

private const val TAG = "OrbitWidgets"

/**
 * Base des quatre widgets Glance. Données lues dans Room et les réglages
 * locaux ([widgetSnapshots]), suivies tant que la session Glance est
 * ouverte ; redessinés par [WidgetUpdater] ou [OrbitWidgets.refreshAll]
 * sinon. Un widget tourne dans le processus de l'appli : aucune erreur de
 * lecture ou de rendu ne doit remonter (elle fermerait Orbit), d'où un état
 * de repli lisible ([ErrorContent]) à la place.
 */
abstract class OrbitGlanceWidget : GlanceAppWidget() {

    /** Taille exacte : cases du calendrier et police adaptées à la tuile réellement accordée. */
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshots = safeSnapshots(context)
        // Premier état lu avant la composition (pas d'écran vide).
        val initial = try {
            snapshots.first()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.w(TAG, "Lecture des données du widget impossible", e)
            null
        }
        provideContent {
            val snapshot by snapshots.collectAsState(initial)
            WidgetTheme(snapshot?.themeSeed) {
                val current = snapshot
                when {
                    current == null -> ErrorContent()
                    !current.paired -> MessageContent("Ouvrez Orbit pour relier ce téléphone")
                    else -> Body(current)
                }
            }
        }
    }

    /** Contenu d'un téléphone appairé. */
    @Composable
    protected abstract fun Body(snapshot: WidgetSnapshot)

    override fun onCompositionError(context: Context, glanceId: GlanceId, appWidgetId: Int, throwable: Throwable) {
        Log.w(TAG, "Rendu du widget $appWidgetId impossible", throwable)
        try {
            // Mise en page d'erreur de Glance (tuile cliquable vers rien de cassé).
            super.onCompositionError(context, glanceId, appWidgetId, throwable)
        } catch (e: Throwable) {
            Log.w(TAG, "Mise en page d'erreur du widget impossible", e)
        }
    }

    private fun safeSnapshots(context: Context): Flow<WidgetSnapshot?> = try {
        widgetSnapshots((context.applicationContext as OrbitApp).container)
            .map<WidgetSnapshot, WidgetSnapshot?> { it }
            .catch {
                Log.w(TAG, "Données du widget interrompues", it)
                emit(null)
            }
    } catch (e: Throwable) {
        Log.w(TAG, "Données du widget indisponibles", e)
        flowOf(null)
    }
}

// --- Thème ----------------------------------------------------------------------------

private val seedColors = ConcurrentHashMap<Int, ColorProviders>()

/** Palettes claire/sombre calculées depuis une couleur source (violet de marque, image de thème). */
private fun seedColorProviders(seed: Int): ColorProviders = seedColors.getOrPut(seed) {
    materialColorProviders(
        light = dynamicColorScheme(seedColor = Color(seed), isDark = false),
        dark = dynamicColorScheme(seedColor = Color(seed), isDark = true)
    )
}

/**
 * Image de thème préférée sur ce téléphone : sa palette ; sinon couleurs
 * dynamiques du système (Android 12+, suivies par le lanceur même appli
 * fermée) ; sinon violet de marque. Clair/sombre = mode nuit du lanceur.
 */
@Composable
private fun WidgetTheme(themeSeed: Int?, content: @Composable () -> Unit) {
    val colors = when {
        themeSeed != null -> seedColorProviders(themeSeed)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> GlanceTheme.colors
        else -> seedColorProviders(BRAND_SEED)
    }
    GlanceTheme(colors = colors, content = content)
}

/**
 * Fond de tuile : dégradé du fond neutre vers une teinte de l'accent
 * (R.drawable.widget_background, clair / sombre selon le mode nuit), grands
 * coins arrondis (rayon du système à partir d'Android 12, 24dp avant).
 */
internal fun tileModifier(): GlanceModifier {
    val base = GlanceModifier.fillMaxSize().appWidgetBackground().background(ImageProvider(R.drawable.widget_background))
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        base.cornerRadius(android.R.dimen.system_app_widget_background_radius)
    } else {
        base
    }
}

/** Marge intérieure des tuiles (comme le widget de Mago). */
internal val TILE_PADDING = 14.dp

/** Bouton rond « ouvrir Orbit » : fond primaryContainer, coins de 20dp (disque de 40dp). */
@Composable
internal fun OpenAppButton(size: Dp = OPEN_BUTTON_SIZE) {
    val context = LocalContext.current
    Box(
        modifier = GlanceModifier.size(size)
            .background(ImageProvider(R.drawable.widget_circle), colorFilter = ColorFilter.tint(GlanceTheme.colors.primaryContainer))
            .clickable(actionStartActivity(openAppIntent(context))),
        contentAlignment = Alignment.Center
    ) {
        Image(
            provider = ImageProvider(R.drawable.widget_ic_open),
            contentDescription = "Ouvrir Orbit",
            colorFilter = ColorFilter.tint(GlanceTheme.colors.onPrimaryContainer),
            modifier = GlanceModifier.size(size / 2)
        )
    }
}

internal val OPEN_BUTTON_SIZE = 40.dp

/**
 * En-tête commun : titre en gras, sous-titre discret (« 2 restantes »,
 * « 3 aujourd'hui »), boutons éventuels ([actions]) puis bouton rond
 * d'ouverture. [onTitle] : action du toucher sur le titre (appli par défaut).
 */
@Composable
internal fun WidgetHeader(
    title: String,
    subtitle: String?,
    fontScale: Float,
    onTitle: Action? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val context = LocalContext.current
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = GlanceModifier.defaultWeight().clickable(onTitle ?: actionStartActivity(openAppIntent(context)))) {
            Text(title, style = textStyle(scaled(16f, fontScale), bold = true), maxLines = 1)
            if (subtitle != null) {
                Text(subtitle, style = textStyle(scaled(12f, fontScale), color = GlanceTheme.colors.onSurfaceVariant), maxLines = 1)
            }
        }
        actions()
        Spacer(GlanceModifier.width(6.dp))
        OpenAppButton()
    }
}

/** Couleur fixe (pastille d'événement, texte blanc). */
internal fun fixedColor(argb: Int): ColorProvider = ColorProvider(Color(argb))

internal fun scaled(baseSp: Float, scale: Float): TextUnit = (baseSp * scale).sp

@Composable
internal fun textStyle(
    size: TextUnit,
    color: ColorProvider = GlanceTheme.colors.onSurface,
    bold: Boolean = false,
    align: TextAlign = TextAlign.Start,
): TextStyle = TextStyle(
    color = color,
    fontSize = size,
    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
    textAlign = align
)

// --- Intents ----------------------------------------------------------------------------

/** Ouvre l'appli là où elle en était. */
internal fun openAppIntent(context: Context): Intent =
    Intent(context, MainActivity::class.java)
        .setAction(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_LAUNCHER)

// --- États génériques ----------------------------------------------------------------------

/** Message centré (non appairé), tuile entière cliquable vers l'appli. */
@Composable
internal fun MessageContent(message: String) {
    val context = LocalContext.current
    val tall = LocalSize.current.height >= 70.dp
    Column(
        modifier = tileModifier().padding(horizontal = TILE_PADDING, vertical = 6.dp)
            .clickable(actionStartActivity(openAppIntent(context))),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (tall) {
            Text("Orbit", style = textStyle(16.sp, bold = true, align = TextAlign.Center), maxLines = 1)
        }
        Text(
            message,
            style = textStyle(13.sp, color = GlanceTheme.colors.onSurfaceVariant, align = TextAlign.Center),
            maxLines = if (tall) 3 else 2
        )
    }
}

/** Repli après une erreur de lecture ou de calcul : jamais de tuile vide ni de fermeture d'Orbit. */
@Composable
internal fun ErrorContent() = MessageContent("Touchez pour ouvrir Orbit")
