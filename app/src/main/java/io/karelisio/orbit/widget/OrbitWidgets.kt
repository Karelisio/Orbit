package io.karelisio.orbit.widget

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.CheckBox
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.RowScope
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import io.karelisio.orbit.MainActivity
import io.karelisio.orbit.OrbitApp
import io.karelisio.orbit.R
import io.karelisio.orbit.deeplink.calendarLink
import io.karelisio.orbit.logic.WEEKDAY_INITIALS
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.CancellationException

private const val TAG = "OrbitWidgets"

/** Calcul d'un état sans jamais lever (null : repli [ErrorContent]). */
private inline fun <T> safeState(block: () -> T): T? = try {
    block()
} catch (e: Exception) {
    Log.w(TAG, "État du widget incalculable", e)
    null
}

// --- Calendrier ---------------------------------------------------------------------

/** Mois affiché par CE widget, en décalage du mois courant (état Glance par widget). */
internal val MONTH_OFFSET = intPreferencesKey("month_offset")

/** Hauteur de l'en-tête (titre + sous-titre, boutons, initiales des jours). */
private const val CALENDAR_HEADER_DP = 66f
private const val CALENDAR_PADDING_DP = 12f
private const val DAY_NUMBER_DP = 22f
private const val CHIP_HEIGHT_DP = 12f

/**
 * Mini-calendrier du mois : en-tête (mois, « 3 aujourd'hui », ‹ ›, bouton
 * rond d'ouverture), aujourd'hui en pastille primaire, point « tâche » et
 * point « règles » (plein = enregistrées, contour = prévues), pastilles des
 * événements si la case est assez haute ; ‹ › par widget, tap sur un jour →
 * appli sur ce jour (lien profond), tap sur le mois → appli (ou retour au
 * mois courant depuis un autre mois).
 */
class OrbitCalendarWidget : OrbitGlanceWidget() {

    @Composable
    override fun Body(snapshot: WidgetSnapshot) {
        val context = LocalContext.current
        val offset = currentState<Preferences>()[MONTH_OFFSET] ?: 0
        val now = ZonedDateTime.now()
        val state = safeState { calendarWidgetState(snapshot, calendarMonth(now.toLocalDate(), offset), now) }
        if (state == null) {
            ErrorContent()
            return
        }
        val size = LocalSize.current
        val gridHeight = size.height.value - CALENDAR_HEADER_DP - 2 * CALENDAR_PADDING_DP
        val cellHeight = gridHeight / state.weeks.size.coerceAtLeast(1)
        val chipsFit = ((cellHeight - DAY_NUMBER_DP - 7f) / CHIP_HEIGHT_DP).toInt().coerceIn(0, MAX_CHIPS_PER_DAY)

        Column(modifier = tileModifier().padding(CALENDAR_PADDING_DP.dp)) {
            WidgetHeader(
                title = state.monthLabel,
                subtitle = state.subtitle,
                fontScale = 1f,
                // Sur un autre mois, le toucher ramène au mois courant.
                onTitle = if (state.isCurrentMonth) null else changeMonth(0),
            ) {
                MonthArrow("‹", "Mois précédent", -1)
                MonthArrow("›", "Mois suivant", 1)
            }
            Row(modifier = GlanceModifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp)) {
                WEEKDAY_INITIALS.forEach { initial ->
                    Text(
                        text = initial,
                        style = textStyle(10.sp, color = GlanceTheme.colors.onSurfaceVariant, bold = true, align = TextAlign.Center),
                        modifier = GlanceModifier.defaultWeight()
                    )
                }
            }
            Column(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                state.weeks.forEach { week ->
                    Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                        week.forEach { day -> DayCell(context, day, chipsFit) }
                    }
                }
            }
        }
    }

    @Composable
    private fun MonthArrow(symbol: String, description: String, delta: Int) {
        Box(
            // Libellé pour TalkBack (le texte « ‹ » seul ne dit rien).
            modifier = GlanceModifier.size(32.dp).clickable(changeMonth(delta)).semantics { contentDescription = description },
            contentAlignment = Alignment.Center
        ) {
            Text(symbol, style = textStyle(20.sp, bold = true, align = TextAlign.Center), maxLines = 1)
        }
    }

    @Composable
    private fun RowScope.DayCell(context: Context, day: CalendarDay?, chipsFit: Int) {
        val cell = GlanceModifier.defaultWeight().fillMaxHeight().padding(0.5.dp)
        if (day == null) {
            Spacer(cell)
            return
        }
        Column(
            modifier = cell.background(ImageProvider(R.drawable.widget_cell_grid))
                .padding(horizontal = 1.dp)
                .clickable(actionStartActivity(dayIntent(context, day.date))),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val number = day.date.dayOfMonth.toString()
            if (day.isToday) {
                Box(
                    modifier = GlanceModifier.size(DAY_NUMBER_DP.dp).background(
                        ImageProvider(R.drawable.widget_circle),
                        colorFilter = ColorFilter.tint(GlanceTheme.colors.primary)
                    ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(number, style = textStyle(12.sp, color = GlanceTheme.colors.onPrimary, align = TextAlign.Center), maxLines = 1)
                }
            } else {
                Box(modifier = GlanceModifier.size(DAY_NUMBER_DP.dp), contentAlignment = Alignment.Center) {
                    Text(number, style = textStyle(12.sp, color = GlanceTheme.colors.onSurface, align = TextAlign.Center), maxLines = 1)
                }
            }
            if (day.period != PeriodMark.NONE || day.hasTask) {
                Row(modifier = GlanceModifier.padding(top = 1.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (day.period != PeriodMark.NONE) {
                        Image(
                            provider = ImageProvider(
                                if (day.period == PeriodMark.RECORDED) R.drawable.widget_period_dot else R.drawable.widget_period_dot_predicted
                            ),
                            contentDescription = null,
                            modifier = GlanceModifier.size(5.dp)
                        )
                    }
                    if (day.period != PeriodMark.NONE && day.hasTask) Spacer(GlanceModifier.width(2.dp))
                    if (day.hasTask) {
                        Image(
                            provider = ImageProvider(R.drawable.widget_circle),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
                            modifier = GlanceModifier.size(5.dp)
                        )
                    }
                }
            }
            day.chips.take(chipsFit).forEach { chip ->
                Spacer(GlanceModifier.height(1.dp))
                Text(
                    text = chip.title,
                    style = textStyle(8.sp, color = fixedColor(WHITE), align = TextAlign.Center),
                    maxLines = 1,
                    modifier = GlanceModifier.fillMaxWidth()
                        .background(ImageProvider(R.drawable.widget_chip), colorFilter = ColorFilter.tint(fixedColor(chip.colorArgb)))
                        .padding(horizontal = 2.dp)
                )
            }
        }
    }

    private companion object {
        const val WHITE = 0xFFFFFFFF.toInt()

        /** ‹ / › ([delta] -1 / +1) ou retour au mois courant (0). */
        fun changeMonth(delta: Int): Action =
            actionRunCallback<ChangeMonthAction>(actionParametersOf(ChangeMonthAction.DELTA to delta))

        /** io.karelisio.orbit://calendar?date=… : l'appli s'ouvre sur ce jour (MainActivity.handleDeepLink). */
        fun dayIntent(context: Context, date: LocalDate): Intent =
            Intent(Intent.ACTION_VIEW, calendarLink(date).toUri(), context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}

/** ‹ / › du widget Calendrier ([DELTA] -1 / +1), 0 : retour au mois courant. */
class ChangeMonthAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        // Tourne dans le processus de l'appli : une exception la fermerait.
        try {
            val delta = parameters[DELTA] ?: 0
            updateAppWidgetState(context, glanceId) { prefs ->
                val current = prefs[MONTH_OFFSET] ?: 0
                prefs[MONTH_OFFSET] = if (delta == 0) 0 else (current + delta).coerceIn(-MAX_OFFSET, MAX_OFFSET)
            }
            OrbitCalendarWidget().update(context, glanceId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.w(TAG, "Changement de mois du widget impossible", e)
        }
    }

    companion object {
        val DELTA = ActionParameters.Key<Int>("delta")
        private const val MAX_OFFSET = 120
    }
}

// --- Tâches -------------------------------------------------------------------------------

/**
 * Tâches en attente : en-tête (« 2 restantes », bouton rond), puis liste
 * aérée qui défile, une case à cocher par tâche (coche = tâche faite, comme
 * dans l'appli) et son échéance. Tuile basse : en-tête seul.
 */
class OrbitTasksWidget : OrbitGlanceWidget() {

    @Composable
    override fun Body(snapshot: WidgetSnapshot) {
        val state = safeState { tasksWidgetState(snapshot, ZonedDateTime.now()) }
        if (state == null) {
            ErrorContent()
            return
        }
        val user = snapshot.userFontScale
        val compact = LocalSize.current.height < LIST_MIN_HEIGHT.dp || state.lines.isEmpty()
        Column(
            // Liste : pas de marge basse (elle est dans la liste, qui défile jusqu'au bord).
            modifier = tileModifier().padding(
                start = TILE_PADDING,
                end = TILE_PADDING,
                top = TILE_PADDING,
                bottom = if (compact) TILE_PADDING else 0.dp
            ),
            verticalAlignment = if (compact) Alignment.CenterVertically else Alignment.Top
        ) {
            WidgetHeader(title = "Tâches", subtitle = state.subtitle, fontScale = user)
            if (!compact) {
                Spacer(GlanceModifier.height(6.dp))
                LazyColumn(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                    items(state.lines, itemId = { stableId(it.id) }) { line -> TaskRow(line, user) }
                    // Marge basse dans la liste : la dernière tâche défile jusqu'au bord.
                    item(itemId = BOTTOM_SPACER_ID) { Spacer(GlanceModifier.height(TILE_PADDING)) }
                }
            }
        }
    }

    @Composable
    private fun TaskRow(line: TaskLine, fontScale: Float) {
        val toggle = actionRunCallback<ToggleTaskAction>(actionParametersOf(ToggleTaskAction.TASK_ID to line.id))
        Row(
            modifier = GlanceModifier.fillMaxWidth().padding(vertical = 2.dp).clickable(toggle),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CheckBox(
                checked = false,
                onCheckedChange = toggle,
                text = line.title,
                style = textStyle(scaled(14f, fontScale)),
                maxLines = 2,
                modifier = GlanceModifier.defaultWeight()
            )
            if (line.due != null) {
                Spacer(GlanceModifier.width(8.dp))
                Text(line.due, style = textStyle(scaled(12f, fontScale), color = GlanceTheme.colors.onSurfaceVariant), maxLines = 1)
            }
        }
    }

    private companion object {
        /** En dessous (une ligne de grille), la liste n'a pas la place : en-tête seul. */
        const val LIST_MIN_HEIGHT = 100

        // Ids négatifs proches de 0 : jamais produits par stableId (>= 0), et hors de la plage
        // réservée par Glance (< -2^62).
        const val BOTTOM_SPACER_ID = -1L

        /** Id de ligne stable et positif pour la liste Glance. */
        fun stableId(id: String): Long = id.hashCode().toLong() and 0x7FFFFFFFL
    }
}

/**
 * Case cochée dans le widget Tâches : même écriture que dans l'appli (Room +
 * file de sync), sync WorkManager planifiée (le processus n'est réveillé que
 * le temps de ce rappel), puis widget redessiné.
 */
class ToggleTaskAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        // Tourne dans le processus de l'appli : une exception la fermerait.
        try {
            val taskId = parameters[TASK_ID] ?: return
            val container = (context.applicationContext as OrbitApp).container
            container.repository.toggleTask(taskId)
            container.syncScheduler.scheduleOnNetwork()
            OrbitTasksWidget().update(context, glanceId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.w(TAG, "Coche depuis le widget impossible", e)
        }
    }

    companion object {
        val TASK_ID = ActionParameters.Key<String>("task_id")
    }
}

// --- Fusion ---------------------------------------------------------------------------------

/**
 * Prochain événement, tâches en attente et dernière note. Tuile haute :
 * en-tête (« Orbit », date du jour, bouton rond) puis les trois lignes
 * espacées ; tuile basse : les lignes et le bouton rond. Tap → appli.
 */
class OrbitCombinedWidget : OrbitGlanceWidget() {

    @Composable
    override fun Body(snapshot: WidgetSnapshot) {
        val context = LocalContext.current
        val state = safeState { combinedWidgetState(snapshot, ZonedDateTime.now()) }
        if (state == null) {
            ErrorContent()
            return
        }
        val height = LocalSize.current.height
        val lines = listOfNotNull(state.eventLine, state.tasksLine, state.journalLine)
        if (height >= HEADER_MIN_HEIGHT.dp) {
            val user = snapshot.userFontScale
            Column(
                modifier = tileModifier().padding(TILE_PADDING).clickable(actionStartActivity(openAppIntent(context)))
            ) {
                WidgetHeader(title = "Orbit", subtitle = state.dateLabel, fontScale = user)
                lines.forEach { line ->
                    Text(line, style = textStyle(scaled(13f, user)), maxLines = 1, modifier = GlanceModifier.padding(top = 8.dp))
                }
            }
        } else {
            val scale = widgetTextScale(height.value, COMBINED_BASELINE_HEIGHT_DP, snapshot.userFontScale)
            CompactTile(height) {
                lines.forEachIndexed { index, line ->
                    Text(
                        line,
                        style = textStyle(scaled(12f, scale), bold = index == 0),
                        maxLines = 1,
                        modifier = GlanceModifier.padding(top = if (index == 0) 0.dp else 3.dp)
                    )
                }
            }
        }
    }

    private companion object {
        /** À partir d'ici (deux lignes de grille), l'en-tête et les trois lignes tiennent. */
        const val HEADER_MIN_HEIGHT = 130
    }
}

// --- Journal ----------------------------------------------------------------------------------

/**
 * Dernière note du couple. Tuile haute : en-tête (« Journal », auteur et
 * date, bouton rond) puis l'extrait ; tuile basse : extrait, pied et bouton
 * rond. Tap → appli.
 */
class OrbitJournalWidget : OrbitGlanceWidget() {

    @Composable
    override fun Body(snapshot: WidgetSnapshot) {
        val context = LocalContext.current
        val state = safeState { journalWidgetState(snapshot, ZonedDateTime.now()) }
        if (state == null) {
            ErrorContent()
            return
        }
        val height = LocalSize.current.height
        val content = state.content ?: EMPTY_JOURNAL
        if (height >= HEADER_MIN_HEIGHT.dp) {
            val user = snapshot.userFontScale
            Column(
                modifier = tileModifier().padding(TILE_PADDING).clickable(actionStartActivity(openAppIntent(context)))
            ) {
                WidgetHeader(title = "Journal", subtitle = state.footer.ifEmpty { null }, fontScale = user)
                Text(
                    text = content,
                    style = textStyle(scaled(14f, user)),
                    maxLines = 5,
                    modifier = GlanceModifier.fillMaxWidth().defaultWeight().padding(top = 8.dp)
                )
            }
        } else {
            val scale = widgetTextScale(height.value, JOURNAL_BASELINE_HEIGHT_DP, snapshot.userFontScale)
            CompactTile(height) {
                Text(content, style = textStyle(scaled(12f, scale)), maxLines = 2)
                if (state.footer.isNotEmpty()) {
                    Text(
                        text = state.footer,
                        style = textStyle(scaled(10f, scale), color = GlanceTheme.colors.onSurfaceVariant),
                        maxLines = 1,
                        modifier = GlanceModifier.padding(top = 2.dp)
                    )
                }
            }
        }
    }

    private companion object {
        /** À partir d'ici (deux lignes de grille), l'en-tête et l'extrait tiennent. */
        const val HEADER_MIN_HEIGHT = 110
    }
}

// --- Tuile basse commune ------------------------------------------------------------------------

/**
 * Tuile d'une ligne de grille : contenu à gauche, bouton rond d'ouverture à
 * droite s'il a la place ; tuile entière cliquable vers l'appli.
 */
@Composable
private fun CompactTile(height: Dp, content: @Composable () -> Unit) {
    val context = LocalContext.current
    Row(
        modifier = tileModifier().padding(horizontal = TILE_PADDING, vertical = 8.dp)
            .clickable(actionStartActivity(openAppIntent(context))),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = GlanceModifier.defaultWeight()) { content() }
        if (height >= COMPACT_BUTTON_MIN_HEIGHT.dp) {
            Spacer(GlanceModifier.width(8.dp))
            OpenAppButton(COMPACT_BUTTON_SIZE)
        }
    }
}

/** Bouton rond de la tuile basse (40dp ne tient pas sur une ligne de 40dp). */
private val COMPACT_BUTTON_SIZE = 36.dp
private const val COMPACT_BUTTON_MIN_HEIGHT = 56
