package io.karelisio.orbit.widget

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.compose.runtime.Composable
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
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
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
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import io.karelisio.orbit.MainActivity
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

/** Hauteur de l'en-tête (flèches, mois, repère du jour, initiales). */
private const val CALENDAR_HEADER_DP = 62f
private const val CALENDAR_PADDING_DP = 8f
private const val DAY_NUMBER_DP = 22f
private const val CHIP_HEIGHT_DP = 12f

/**
 * Mini-calendrier du mois : aujourd'hui en pastille primaire, point « tâche »
 * et point « règles » (plein = enregistrées, contour = prévues), pastilles
 * des événements si la case est assez haute ; ‹ › par widget, tap sur un
 * jour → appli sur ce jour (lien profond), tap sur le mois → appli.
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
        val openApp = actionStartActivity(openAppIntent(context))

        Column(modifier = tileModifier().padding(CALENDAR_PADDING_DP.dp)) {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "‹",
                    style = textStyle(17.sp, bold = true, align = TextAlign.Center),
                    modifier = GlanceModifier.size(34.dp, 30.dp)
                        .clickable(actionRunCallback<ChangeMonthAction>(actionParametersOf(ChangeMonthAction.DELTA to -1)))
                )
                Text(
                    text = state.monthLabel,
                    style = textStyle(13.sp, bold = true, align = TextAlign.Center),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight().clickable(openApp)
                )
                Text(
                    text = "›",
                    style = textStyle(17.sp, bold = true, align = TextAlign.Center),
                    modifier = GlanceModifier.size(34.dp, 30.dp)
                        .clickable(actionRunCallback<ChangeMonthAction>(actionParametersOf(ChangeMonthAction.DELTA to 1)))
                )
            }
            // Repère du jour réel ; sur un autre mois, le toucher ramène au mois courant.
            Text(
                text = state.todayLabel,
                style = textStyle(10.sp, color = GlanceTheme.colors.onSurfaceVariant, align = TextAlign.Center),
                maxLines = 1,
                modifier = GlanceModifier.fillMaxWidth().clickable(
                    if (state.isCurrentMonth) {
                        openApp
                    } else {
                        actionRunCallback<ChangeMonthAction>(actionParametersOf(ChangeMonthAction.DELTA to 0))
                    }
                )
            )
            Row(modifier = GlanceModifier.fillMaxWidth().padding(top = 2.dp)) {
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
 * Compteur des tâches en attente. Tuile basse : compteur, libellé et
 * première tâche, police agrandie avec la tuile ; tuile haute : compteur puis
 * liste courte (titre, échéance). Tap → appli.
 */
class OrbitTasksWidget : OrbitGlanceWidget() {

    @Composable
    override fun Body(snapshot: WidgetSnapshot) {
        val context = LocalContext.current
        val state = safeState { tasksWidgetState(snapshot, ZonedDateTime.now()) }
        if (state == null) {
            ErrorContent()
            return
        }
        val height = LocalSize.current.height
        val modifier = tileModifier().padding(12.dp).clickable(actionStartActivity(openAppIntent(context)))
        if (height < LIST_MIN_HEIGHT.dp || state.count == 0) {
            val scale = widgetTextScale(height.value, TASKS_BASELINE_HEIGHT_DP, snapshot.userFontScale)
            Column(
                modifier = modifier,
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(state.count.toString(), style = textStyle(scaled(28f, scale), bold = true, align = TextAlign.Center), maxLines = 1)
                Text(state.countLabel, style = textStyle(scaled(12f, scale), align = TextAlign.Center), maxLines = 1)
                Text(
                    text = if (state.count == 0) ALL_TASKS_DONE else state.lines.first().title,
                    style = textStyle(scaled(11f, scale), align = TextAlign.Center),
                    maxLines = 1,
                    modifier = GlanceModifier.padding(top = 4.dp)
                )
            }
        } else {
            val user = snapshot.userFontScale
            val lineHeight = 18f * user
            val room = height.value - 24f - 40f * user
            val shown = (room / lineHeight).toInt().coerceIn(1, state.lines.size)
            Column(modifier = modifier) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(state.count.toString(), style = textStyle(scaled(28f, user), bold = true), maxLines = 1)
                    Spacer(GlanceModifier.width(8.dp))
                    Text(state.countLabel, style = textStyle(scaled(12f, user)), maxLines = 1)
                }
                state.lines.take(shown).forEach { line ->
                    Row(modifier = GlanceModifier.fillMaxWidth().padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("• " + line.title, style = textStyle(scaled(12f, user)), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                        if (line.due != null) {
                            Spacer(GlanceModifier.width(6.dp))
                            Text(line.due, style = textStyle(scaled(11f, user), color = GlanceTheme.colors.onSurfaceVariant), maxLines = 1)
                        }
                    }
                }
            }
        }
    }

    private companion object {
        /** En dessous (une ligne de grille), la liste n'a pas la place. */
        const val LIST_MIN_HEIGHT = 100
    }
}

// --- Fusion ---------------------------------------------------------------------------------

/** Prochain événement, tâches en attente et dernière note sur une seule tuile. Tap → appli. */
class OrbitCombinedWidget : OrbitGlanceWidget() {

    @Composable
    override fun Body(snapshot: WidgetSnapshot) {
        val context = LocalContext.current
        val state = safeState { combinedWidgetState(snapshot, ZonedDateTime.now()) }
        if (state == null) {
            ErrorContent()
            return
        }
        val scale = widgetTextScale(LocalSize.current.height.value, COMBINED_BASELINE_HEIGHT_DP, snapshot.userFontScale)
        // Aligné en haut : sur une tuile trop courte, seule la dernière ligne est rognée.
        Column(
            modifier = tileModifier().padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 10.dp)
                .clickable(actionStartActivity(openAppIntent(context)))
        ) {
            Text(state.eventLine, style = textStyle(scaled(12f, scale), bold = true), maxLines = 1)
            Text(state.tasksLine, style = textStyle(scaled(12f, scale)), maxLines = 1, modifier = GlanceModifier.padding(top = 3.dp))
            if (state.journalLine != null) {
                Text(state.journalLine, style = textStyle(scaled(12f, scale)), maxLines = 1, modifier = GlanceModifier.padding(top = 3.dp))
            }
        }
    }
}

// --- Journal ----------------------------------------------------------------------------------

/** Dernière note du couple (extrait, auteur, « Il y a 3 j »). Tap → appli. */
class OrbitJournalWidget : OrbitGlanceWidget() {

    @Composable
    override fun Body(snapshot: WidgetSnapshot) {
        val context = LocalContext.current
        val state = safeState { journalWidgetState(snapshot, ZonedDateTime.now()) }
        if (state == null) {
            ErrorContent()
            return
        }
        val scale = widgetTextScale(LocalSize.current.height.value, JOURNAL_BASELINE_HEIGHT_DP, snapshot.userFontScale)
        Column(
            modifier = tileModifier().padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 10.dp)
                .clickable(actionStartActivity(openAppIntent(context)))
        ) {
            Text("📝 Journal", style = textStyle(scaled(11f, scale), bold = true), maxLines = 1)
            // Le contenu prend la place restante : le pied reste toujours visible.
            Text(
                text = state.content ?: EMPTY_JOURNAL,
                style = textStyle(scaled(12f, scale)),
                maxLines = 4,
                modifier = GlanceModifier.fillMaxWidth().defaultWeight().padding(top = 3.dp)
            )
            if (state.footer.isNotEmpty()) {
                Text(
                    text = state.footer,
                    style = textStyle(scaled(10f, scale), color = GlanceTheme.colors.onSurfaceVariant),
                    maxLines = 1,
                    modifier = GlanceModifier.padding(top = 3.dp)
                )
            }
        }
    }
}
