package io.karelisio.orbit.data.sync

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import io.karelisio.orbit.OrbitApp
import io.karelisio.orbit.R
import kotlinx.coroutines.CancellationException

/**
 * Sync en arrière-plan (WorkManager), app ouverte ou fermée : retour du réseau
 * après une modification hors ligne ("sync-network"), push FCM ("sync-push",
 * expedited) ou passage horaire ("sync-periodic"). Voir [SyncScheduler].
 */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = try {
        val container = (applicationContext as OrbitApp).container
        if (container.sessionStore.session.value == null) {
            Result.success()
        } else {
            val sync = container.syncManager
            sync.flush()
            val decision = SyncWorkPolicy.afterFlush(
                hasSession = container.sessionStore.session.value != null,
                pendingCount = sync.queue.count(),
                unreachable = sync.unreachable.value
            )
            when (decision) {
                SyncWorkResult.RETRY -> Result.retry()
                SyncWorkResult.SUCCESS -> Result.success()
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Processus de l'appli : une exception ici la ferait planter.
        Log.w(TAG, "Sync en arrière-plan échouée", e)
        Result.success()
    }

    /**
     * Exigé par le travail expedited avant Android 12, où WorkManager le lance
     * en service de premier plan. Canal discret ; sans POST_NOTIFICATIONS
     * accordée, la notification n'est simplement pas affichée.
     */
    override suspend fun getForegroundInfo(): ForegroundInfo {
        val context = applicationContext
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.sync_channel_name),
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = context.getString(R.string.sync_channel_description)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_orbit)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(context.getString(R.string.sync_notification_text))
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .setSilent(true)
            .build()
        return ForegroundInfo(NOTIFICATION_ID, notification)
    }

    private companion object {
        const val CHANNEL_ID = "sync"
        const val NOTIFICATION_ID = 4201
        const val TAG = "OrbitSync"
    }
}
