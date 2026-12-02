package io.karelisio.orbit.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.util.Log
import androidx.core.content.edit
import io.karelisio.orbit.data.model.OrbitEvent
import io.karelisio.orbit.data.model.toReminderEvent
import io.karelisio.orbit.logic.PlannedReminder
import io.karelisio.orbit.logic.planReminders
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Rappels d'événements de CE téléphone (portage de src/lib/notifications.ts) :
 * alarmes AlarmManager exactes quand Android l'autorise (« Alarmes et
 * rappels »), sinon inexactes. Chaque téléphone programme tous les rappels de
 * la liste partagée, y compris pour un événement créé, déplacé ou supprimé
 * sur l'autre : [start] suit les événements de Room (modifications locales
 * comme sync reçue). Jamais de programmation au coup par coup.
 */
class ReminderScheduler(
    private val context: Context,
    private val prefs: SharedPreferences,
    private val events: Flow<List<OrbitEvent>>,
    private val scope: CoroutineScope,
) {
    private val alarms: AlarmManager? = context.getSystemService(AlarmManager::class.java)
    private val mutex = Mutex()

    /**
     * Vrai tant qu'aucune passe complète n'a eu lieu dans ce processus : un
     * arrêt forcé efface les alarmes sans effacer l'ensemble mémorisé.
     */
    @Volatile
    private var fullPending = true

    /** Resynchro à chaque changement des événements (debounce 1,5 s), tant que le processus vit. */
    @OptIn(FlowPreview::class)
    fun start() {
        scope.launch {
            events
                .distinctUntilChanged()
                .debounce(DEBOUNCE_MS)
                .catch { Log.w(TAG, "Suivi des rappels interrompu", it) }
                .collect { list ->
                    try {
                        resync(list)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Resynchro des rappels impossible", e)
                    }
                }
        }
    }

    /** Redémarrage, mise à jour, heure changée : tout reprogrammer depuis Room. */
    suspend fun resyncFromDatabase() {
        resync(events.first(), full = true)
    }

    /**
     * Aligne les alarmes sur [events] : annule celles qui ne sont plus voulues
     * (jamais un rappel imminent), programme celles qui manquent ou ont changé.
     */
    suspend fun resync(events: List<OrbitEvent>, full: Boolean = false) = mutex.withLock {
        val plan = planReminders(events.mapNotNull { it.toReminderEvent() })
        val remembered = prefs.getStringSet(KEY_SCHEDULED, null).orEmpty()
        val changes = diffReminders(remembered, plan, full = full || fullPending)
        changes.toCancel.forEach(::cancel)
        changes.toSchedule.forEach(::schedule)
        prefs.edit { putStringSet(KEY_SCHEDULED, changes.remembered) }
        fullPending = false
    }

    /** Espace quitté, téléphone délié : toutes les alarmes annulées, ensemble mémorisé vidé. */
    suspend fun cancelAll() = mutex.withLock {
        prefs.getStringSet(KEY_SCHEDULED, null).orEmpty().mapNotNull(::reminderEntryId).forEach(::cancel)
        prefs.edit { remove(KEY_SCHEDULED) }
        fullPending = true
    }

    private fun schedule(reminder: PlannedReminder) {
        val manager = alarms ?: return
        val intent = alarmIntent()
            .putExtra(EXTRA_ID, reminder.id)
            .putExtra(EXTRA_BODY, reminder.body)
            .putExtra(EXTRA_OCCURRENCE, reminder.occurrence.toEpochMilli())
        val pending = PendingIntent.getBroadcast(
            context, reminder.id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val at = reminder.triggerAt.toEpochMilli()
        try {
            if (canScheduleExact(manager)) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            }
        } catch (e: SecurityException) {
            // Autorisation retirée entre la vérification et l'appel.
            Log.w(TAG, "Alarme exacte refusée, rappel inexact", e)
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        }
    }

    private fun cancel(id: Int) {
        val pending = PendingIntent.getBroadcast(
            context, id, alarmIntent(), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        alarms?.cancel(pending)
        pending.cancel()
    }

    /** Même intent pour programmer et annuler (le requestCode = id distingue les alarmes). */
    private fun alarmIntent(): Intent = Intent(context, ReminderReceiver::class.java).setAction(ACTION_REMINDER)

    private fun canScheduleExact(manager: AlarmManager): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) manager.canScheduleExactAlarms() else true

    companion object {
        const val PREFS_NAME = "orbit_reminders"
        const val ACTION_REMINDER = "io.karelisio.orbit.action.REMINDER"
        const val EXTRA_ID = "io.karelisio.orbit.extra.REMINDER_ID"
        const val EXTRA_BODY = "io.karelisio.orbit.extra.REMINDER_BODY"
        const val EXTRA_OCCURRENCE = "io.karelisio.orbit.extra.REMINDER_OCCURRENCE"
        private const val KEY_SCHEDULED = "scheduled"
        private const val DEBOUNCE_MS = 1_500L
        private const val TAG = "OrbitReminders"
    }
}
