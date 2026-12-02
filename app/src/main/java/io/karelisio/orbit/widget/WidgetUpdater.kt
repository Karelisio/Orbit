package io.karelisio.orbit.widget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.karelisio.orbit.OrbitApp
import io.karelisio.orbit.OrbitCalendarWidgetProvider
import io.karelisio.orbit.OrbitCombinedWidgetProvider
import io.karelisio.orbit.OrbitJournalWidgetProvider
import io.karelisio.orbit.OrbitTasksWidgetProvider
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private const val TAG = "OrbitWidgets"

/** Les quatre widgets et leur récepteur (noms de classe figés : widgets déjà posés). */
object OrbitWidgets {
    private val widgets: List<Pair<Class<out GlanceAppWidgetReceiver>, () -> GlanceAppWidget>> = listOf(
        OrbitCalendarWidgetProvider::class.java to ::OrbitCalendarWidget,
        OrbitTasksWidgetProvider::class.java to ::OrbitTasksWidget,
        OrbitCombinedWidgetProvider::class.java to ::OrbitCombinedWidget,
        OrbitJournalWidgetProvider::class.java to ::OrbitJournalWidget,
    )

    /**
     * Redessine chaque widget posé. Ids lus directement auprès
     * d'AppWidgetManager (et non `updateAll`, qui ne connaît un récepteur
     * qu'après son premier `onUpdate`) : les widgets posés par l'ancienne
     * appli sont donc redessinés dès le premier lancement de la 2.0.
     * Une erreur sur un widget n'empêche pas les suivants.
     */
    suspend fun refreshAll(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext) ?: return
        val glanceManager = GlanceAppWidgetManager(appContext)
        for ((receiver, widget) in widgets) {
            val ids = try {
                manager.getAppWidgetIds(ComponentName(appContext, receiver))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.w(TAG, "Widgets ${receiver.simpleName} introuvables", e)
                continue
            }
            for (id in ids ?: IntArray(0)) {
                try {
                    widget().update(appContext, glanceManager.getGlanceIdBy(id))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    Log.w(TAG, "Widget $id non redessiné", e)
                }
            }
        }
    }
}

/**
 * Redessine les widgets à chaque changement de leurs données (Room,
 * session, résumé Wenn, réglages des widgets), une rafale ne donnant qu'un
 * passage. Démarré par `OrbitApp.onCreate` : tourne aussi quand le processus
 * est réveillé en arrière-plan (push, WorkManager, mise à jour de l'appli).
 */
class WidgetUpdater(
    private val snapshots: Flow<WidgetSnapshot>,
    private val scope: CoroutineScope,
    private val refresh: suspend () -> Unit,
    private val debounceMs: Long = DEBOUNCE_MS,
) {
    @OptIn(FlowPreview::class)
    fun start() {
        scope.launch {
            snapshots
                .distinctUntilChanged()
                .debounce(debounceMs)
                .catch { Log.w(TAG, "Suivi des widgets interrompu", it) }
                .collectLatest {
                    try {
                        refresh()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        Log.w(TAG, "Mise à jour des widgets impossible", e)
                    }
                }
        }
    }

    companion object {
        const val DEBOUNCE_MS = 300L
        private const val WORK_PERIODIC = "widgets-refresh"
        private const val PERIOD_MINUTES = 30L

        /**
         * Libellés relatifs (« Demain » → « Aujourd'hui »), case du jour et
         * événement suivant du widget Fusion recalculés toutes les 30 min,
         * appli fermée comprise. Aucune contrainte réseau : lecture locale.
         */
        fun schedulePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(PERIOD_MINUTES, TimeUnit.MINUTES).build()
            runCatching {
                WorkManager.getInstance(context.applicationContext)
                    .enqueueUniquePeriodicWork(WORK_PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
            }.onFailure { Log.w(TAG, "Rafraîchissement périodique des widgets non planifié", it) }
        }
    }
}

/** Passage périodique : redessine les widgets (relit Room, jamais le réseau). */
class WidgetRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        try {
            OrbitWidgets.refreshAll(applicationContext)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.w(TAG, "Rafraîchissement périodique des widgets impossible", e)
        }
        return Result.success()
    }
}

/**
 * Mise à jour de l'appli (1.1.x → 2.0 : widgets déjà posés redessinés tout
 * de suite), date, heure ou fuseau changés : widgets redessinés.
 */
class WidgetRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in HANDLED_ACTIONS) return
        val pending = goAsync()
        try {
            val container = (context.applicationContext as OrbitApp).container
            container.appScope.launch {
                try {
                    OrbitWidgets.refreshAll(context)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    Log.w(TAG, "Widgets non redessinés (${intent.action})", e)
                } finally {
                    pending.finish()
                }
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Widgets non redessinés (${intent.action})", e)
            pending.finish()
        }
    }

    private companion object {
        val HANDLED_ACTIONS = setOf(
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
        )
    }
}
