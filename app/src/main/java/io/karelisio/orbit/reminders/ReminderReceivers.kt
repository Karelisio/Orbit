package io.karelisio.orbit.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import io.karelisio.orbit.OrbitApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Alarme d'un rappel arrivée : notification affichée. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ReminderScheduler.ACTION_REMINDER) return
        try {
            val id = intent.getIntExtra(ReminderScheduler.EXTRA_ID, 0)
            val body = intent.getStringExtra(ReminderScheduler.EXTRA_BODY) ?: return
            val occurrence = intent.getLongExtra(ReminderScheduler.EXTRA_OCCURRENCE, System.currentTimeMillis())
            ReminderNotifications.post(context, id, body, occurrence)
        } catch (e: Exception) {
            // Le receveur tourne dans le processus de l'appli : ne jamais la faire planter.
            Log.w(TAG, "Rappel non affiché", e)
        }
    }
}

/**
 * Alarmes perdues ou décalées (redémarrage, mise à jour de l'appli, heure ou
 * fuseau changés, alarmes exactes tout juste autorisées) : tout est
 * reprogrammé depuis Room.
 */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in HANDLED_ACTIONS) return
        val container = (context.applicationContext as OrbitApp).container
        val pending = goAsync()
        container.appScope.launch {
            try {
                container.reminderScheduler.resyncFromDatabase()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Rappels non reprogrammés (${intent.action})", e)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val HANDLED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"
        )
    }
}

private const val TAG = "OrbitReminders"
