package io.karelisio.orbit

import android.app.Application
import android.util.Log
import androidx.lifecycle.ProcessLifecycleOwner
import io.karelisio.orbit.data.AppContainer

class OrbitApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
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
    }

    private companion object {
        const val TAG = "OrbitApp"
    }
}
