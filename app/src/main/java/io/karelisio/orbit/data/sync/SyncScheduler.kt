package io.karelisio.orbit.data.sync

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/**
 * Planifie [SyncWorker] (WorkManager, initialisation par défaut via App
 * Startup). Tous les travaux exigent un réseau connecté : une modification
 * faite hors ligne part dès son retour, même appli fermée.
 */
class SyncScheduler(context: Context) {
    private val appContext = context.applicationContext

    /** File en attente et Worker injoignable : un passage dès que le réseau revient (un seul à la fois). */
    fun scheduleOnNetwork() = enqueue(WORK_NETWORK, ExistingWorkPolicy.KEEP, expedited = false)

    /** Push FCM "sync" : passage immédiat (expedited, sinon normal si le quota est épuisé). */
    fun syncNowExpedited() = enqueue(WORK_PUSH, ExistingWorkPolicy.REPLACE, expedited = true)

    /** Filet si un push se perd : un passage par heure, réseau connecté (gardé s'il existe déjà). */
    fun schedulePeriodic() {
        val request = PeriodicWorkRequestBuilder<SyncWorker>(PERIOD_HOURS, TimeUnit.HOURS)
            .setConstraints(connected())
            .build()
        runCatching {
            WorkManager.getInstance(appContext)
                .enqueueUniquePeriodicWork(WORK_PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
        }.onFailure { Log.w(TAG, "Planification de la sync horaire impossible", it) }
    }

    /** Espace quitté / téléphone délié : plus rien à synchroniser. */
    fun cancelAll() {
        runCatching {
            val workManager = WorkManager.getInstance(appContext)
            workManager.cancelUniqueWork(WORK_NETWORK)
            workManager.cancelUniqueWork(WORK_PUSH)
            workManager.cancelUniqueWork(WORK_PERIODIC)
        }.onFailure { Log.w(TAG, "Annulation de la sync planifiée impossible", it) }
    }

    private fun connected() = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    private fun enqueue(name: String, policy: ExistingWorkPolicy, expedited: Boolean) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(connected())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
            .apply { if (expedited) setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST) }
            .build()
        runCatching { WorkManager.getInstance(appContext).enqueueUniqueWork(name, policy, request) }
            .onFailure { Log.w(TAG, "Planification de la sync ($name) impossible", it) }
    }

    companion object {
        const val WORK_NETWORK = "sync-network"
        const val WORK_PUSH = "sync-push"
        const val WORK_PERIODIC = "sync-periodic"
        private const val PERIOD_HOURS = 1L
        private const val BACKOFF_SECONDS = 30L
        private const val TAG = "OrbitSync"
    }
}
