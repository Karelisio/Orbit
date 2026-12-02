package io.karelisio.orbit

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import io.karelisio.orbit.widget.OrbitCalendarWidget
import io.karelisio.orbit.widget.OrbitCombinedWidget
import io.karelisio.orbit.widget.OrbitJournalWidget
import io.karelisio.orbit.widget.OrbitTasksWidget

// Récepteurs des quatre widgets. Leurs noms complets
// (io.karelisio.orbit.Orbit*WidgetProvider) sont ceux de l'appli Capacitor :
// les garder à l'identique conserve les widgets déjà posés sur l'écran
// d'accueil lors de la mise à jour (sinon le lanceur les supprime).

/**
 * Base commune : un récepteur tourne dans le processus de l'appli, une
 * exception non rattrapée la fermerait entièrement.
 */
abstract class OrbitWidgetReceiver : GlanceAppWidgetReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        try {
            super.onReceive(context, intent)
        } catch (e: Throwable) {
            Log.w("OrbitWidgets", "Widget : ${intent.action} non traité", e)
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        try {
            super.onUpdate(context, appWidgetManager, appWidgetIds)
        } catch (e: Throwable) {
            Log.w("OrbitWidgets", "Widget : mise à jour non traitée", e)
        }
    }
}

/** Widget Calendrier (mini-grille du mois). */
class OrbitCalendarWidgetProvider : OrbitWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = OrbitCalendarWidget()
}

/** Widget Tâches (tâches en attente). */
class OrbitTasksWidgetProvider : OrbitWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = OrbitTasksWidget()
}

/** Widget Fusion (prochain événement, tâches, dernière note). */
class OrbitCombinedWidgetProvider : OrbitWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = OrbitCombinedWidget()
}

/** Widget Journal (dernière note). */
class OrbitJournalWidgetProvider : OrbitWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = OrbitJournalWidget()
}
