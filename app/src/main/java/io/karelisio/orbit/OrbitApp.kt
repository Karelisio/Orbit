package io.karelisio.orbit

import android.app.Application
import android.util.Log
import androidx.lifecycle.ProcessLifecycleOwner
import io.karelisio.orbit.crash.CrashLog
import io.karelisio.orbit.data.AppContainer
import io.karelisio.orbit.reminders.ReminderNotifications

class OrbitApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        // En tout premier : toute fermeture brutale, même pendant le démarrage, est enregistrée.
        CrashLog.install(this)
        super.onCreate()
        // Reprise unique d'une installation Capacitor (appairage, jeton Wenn),
        // avant tout le reste : la session doit être là avant la première sync.
        val migration = container.capacitorMigration
        if (migration.hasLegacyData()) {
            try {
                migration.run()
            } catch (e: Exception) {
                // Clés conservées : nouvel essai au prochain démarrage.
                Log.e(TAG, "Reprise Capacitor échouée", e)
            }
        }
        container.syncTriggers.start(ProcessLifecycleOwner.get())
        container.startPeriodicSync()
        // Jeton FCM envoyé au Worker si besoin (démarrage appairé, puis à chaque appairage).
        container.pushTokens.start()
        // Résumé du cycle relu à chaque passage au premier plan (le push "cycle" relit aussi).
        container.wennRepository.start(ProcessLifecycleOwner.get())
        // Rappels : canal créé, puis alarmes alignées sur chaque changement des
        // événements (y compris ceux de l'autre téléphone reçus par la sync).
        ReminderNotifications.createChannel(this)
        container.reminderScheduler.start()
    }

    private companion object {
        const val TAG = "OrbitApp"
    }
}
