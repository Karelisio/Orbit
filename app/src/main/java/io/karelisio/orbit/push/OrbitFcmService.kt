package io.karelisio.orbit.push

import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import io.karelisio.orbit.OrbitApp

/**
 * Seul service FCM de l'appli. Push data-only (réveil silencieux, aucune
 * notification affichée) : `{type:"sync"}` du Worker Orbit, `{type:"cycle"}`
 * du Worker de Wenn.
 */
class OrbitFcmService : FirebaseMessagingService() {
    private val container get() = (application as OrbitApp).container

    override fun onMessageReceived(message: RemoteMessage) {
        try {
            val data = message.data
            when {
                PushPolicy.isSyncRequest(data) -> container.syncScheduler.syncNowExpedited()
                PushPolicy.isCycleChange(data) -> container.onCycleChanged()
            }
        } catch (e: Exception) {
            // Le service tourne dans le processus de l'appli : ne jamais la faire planter.
            Log.w(TAG, "Push non traité", e)
        }
    }

    override fun onNewToken(token: String) {
        try {
            container.pushTokens.onNewToken(token)
        } catch (e: Exception) {
            Log.w(TAG, "Nouveau jeton FCM non traité", e)
        }
    }

    private companion object {
        const val TAG = "OrbitPush"
    }
}
