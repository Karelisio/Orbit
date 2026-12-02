package io.karelisio.orbit.push

import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import io.karelisio.orbit.data.api.ApiException
import io.karelisio.orbit.data.prefs.Session
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Jeton FCM du téléphone → Worker Orbit (`PUT /device/fcm`), pour recevoir
 * les push "sync". Envoyé au démarrage avec session, après chaque appairage
 * (nouvelle session) et à chaque nouveau jeton ([onNewToken]), seulement s'il
 * diffère du dernier envoyé pour cet appareil. Un échec (hors ligne) est
 * simplement réessayé au prochain lancement. Les [addTokenListener] reçoivent
 * aussi chaque jeton connu (enregistrement auprès de Wenn).
 *
 * @param firebaseReady false sans `google-services.json` (build local) : rien n'est fait.
 * @param fetchToken jeton courant de FirebaseMessaging.
 */
class PushTokenManager(
    private val prefs: SharedPreferences,
    private val session: StateFlow<Session?>,
    private val scope: CoroutineScope,
    private val firebaseReady: () -> Boolean,
    private val fetchToken: suspend () -> String?,
    private val sendToken: suspend (String) -> Unit
) {
    private val mutex = Mutex()
    private val tokenListeners = CopyOnWriteArrayList<suspend (String) -> Unit>()

    /** Hook appelé avec chaque jeton FCM connu (démarrage appairé, appairage, nouveau jeton). */
    fun addTokenListener(listener: suspend (String) -> Unit) {
        tokenListeners += listener
    }

    /** Suit la session : à chaque session (lancement appairé, appairage, reprise Capacitor), jeton envoyé si besoin. */
    fun start() {
        scope.launch {
            session.map { it?.token }.distinctUntilChanged().filterNotNull().collect { refresh() }
        }
    }

    /** `FirebaseMessagingService.onNewToken`. */
    fun onNewToken(token: String) {
        prefs.edit { putString(KEY_TOKEN, token) }
        scope.launch { deliver(token) }
    }

    /** Oublie le dernier envoi (espace quitté, reprise Capacitor) : le prochain appairage renvoie le jeton. */
    fun clearSent() {
        prefs.edit {
            remove(KEY_SENT_TOKEN)
            remove(KEY_SENT_FOR)
        }
    }

    /** Jeton FCM courant (dernier connu si Firebase ne répond pas) ; null sans Firebase. */
    suspend fun currentToken(): String? {
        if (!firebaseReady()) return null
        val token = try {
            fetchToken()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Jeton FCM indisponible", e)
            null
        } ?: return prefs.getString(KEY_TOKEN, null)
        prefs.edit { putString(KEY_TOKEN, token) }
        return token
    }

    private suspend fun refresh() {
        val token = currentToken() ?: return
        deliver(token)
    }

    private suspend fun deliver(token: String) {
        sendIfNeeded(token)
        for (listener in tokenListeners) {
            try {
                listener(token)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Jeton FCM non transmis", e)
            }
        }
    }

    private suspend fun sendIfNeeded(token: String) = mutex.withLock {
        val current = session.value ?: return@withLock
        val deviceKey = PushPolicy.deviceKey(current.token)
        val send = PushPolicy.shouldSendToken(
            token = token,
            lastSentToken = prefs.getString(KEY_SENT_TOKEN, null),
            lastSentFor = prefs.getString(KEY_SENT_FOR, null),
            deviceKey = deviceKey
        )
        if (!send) return@withLock
        try {
            sendToken(token)
            prefs.edit {
                putString(KEY_SENT_TOKEN, token)
                putString(KEY_SENT_FOR, deviceKey)
            }
        } catch (e: ApiException) {
            Log.w(TAG, "Envoi du jeton FCM échoué (${e.status}) : ${e.message}")
        }
    }

    companion object {
        const val PREFS_NAME = "orbit_push"
        private const val KEY_TOKEN = "fcm_token"
        private const val KEY_SENT_TOKEN = "sent_token"
        private const val KEY_SENT_FOR = "sent_for"
        private const val TAG = "OrbitPush"
    }
}
