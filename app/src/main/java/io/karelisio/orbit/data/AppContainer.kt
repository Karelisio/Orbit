package io.karelisio.orbit.data

import android.content.Context
import android.util.Log
import io.karelisio.orbit.BuildConfig
import io.karelisio.orbit.data.api.ApiClient
import io.karelisio.orbit.data.api.SpaceInfo
import io.karelisio.orbit.data.db.OrbitDatabase
import io.karelisio.orbit.data.legacy.CapacitorMigration
import io.karelisio.orbit.data.model.Role
import io.karelisio.orbit.data.prefs.PrefsStore
import io.karelisio.orbit.data.prefs.SessionStore
import io.karelisio.orbit.data.prefs.SpaceStore
import io.karelisio.orbit.data.prefs.ThemeImageStore
import io.karelisio.orbit.data.prefs.WennTokenStore
import io.karelisio.orbit.data.repo.OrbitRepository
import io.karelisio.orbit.data.sync.NetworkMonitor
import io.karelisio.orbit.data.sync.SyncManager
import io.karelisio.orbit.data.sync.SyncQueue
import io.karelisio.orbit.data.sync.SyncScheduler
import io.karelisio.orbit.data.sync.SyncTriggers
import io.karelisio.orbit.push.PushTokenManager
import io.karelisio.orbit.push.fetchFcmToken
import io.karelisio.orbit.push.isFirebaseReady
import io.karelisio.orbit.wenn.WennRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * DI manuelle : dépendances de l'app, créées à la demande. Accès :
 * `(context.applicationContext as OrbitApp).container`.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    /** Scope applicatif (syncs en arrière-plan, nettoyages) : vit autant que le processus. */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: OrbitDatabase by lazy { OrbitDatabase.build(appContext) }

    val sessionStore: SessionStore by lazy {
        SessionStore(
            prefs = appContext.getSharedPreferences(SessionStore.PREFS_NAME, Context.MODE_PRIVATE),
            api = { apiClient },
            wipeData = { withContext(Dispatchers.IO) { database.clearAllTables() } }
        ).also { store ->
            // Téléphone délié / espace quitté : espace oublié, syncs planifiées
            // annulées, jeton FCM à renvoyer au prochain appairage.
            store.addWipeListener { spaceStore.clear() }
            store.addWipeListener { syncScheduler.cancelAll() }
            store.addWipeListener { pushTokens.clearSent() }
        }
    }

    /**
     * Enregistre un nettoyeur appelé après chaque effacement local de l'espace
     * (`SessionStore.wipeLocal`) : widgets et rappels s'y brancheront.
     */
    fun addLocalDataCleaner(cleaner: suspend () -> Unit) = sessionStore.addWipeListener(cleaner)

    /** Espace courant (nom, « ensemble depuis », membres), gardé pour le hors ligne. */
    val spaceStore: SpaceStore by lazy {
        SpaceStore(appContext.getSharedPreferences(SpaceStore.PREFS_NAME, Context.MODE_PRIVATE))
    }

    /** Jeton `orb_…` de liaison avec Wenn (lecture du cycle au jalon 5). */
    val wennTokenStore: WennTokenStore by lazy {
        WennTokenStore(appContext.getSharedPreferences(WennTokenStore.PREFS_NAME, Context.MODE_PRIVATE))
    }

    /** Résumé du cycle (cache du dernier résumé de Wenn ; réseau au jalon 5). */
    val wennRepository: WennRepository by lazy {
        WennRepository(
            prefs = appContext.getSharedPreferences(WennTokenStore.PREFS_NAME, Context.MODE_PRIVATE),
            tokenStore = wennTokenStore,
            scope = appScope
        )
    }

    /** Réglages de l'appareil (thème, sections, onglets...) : gardés quand l'espace est quitté. */
    val prefsStore: PrefsStore by lazy {
        PrefsStore(appContext.getSharedPreferences(PrefsStore.PREFS_NAME, Context.MODE_PRIVATE))
    }

    /** Image de thème choisie sur ce téléphone (fichier privé + couleur source). */
    val themeImageStore: ThemeImageStore by lazy { ThemeImageStore(appContext, prefsStore) }

    val apiClient: ApiClient by lazy {
        ApiClient(
            baseUrl = BuildConfig.API_URL,
            tokenProvider = { sessionStore.session.value?.token },
            // Jeton refusé (téléphone délié, espace supprimé) : retour à l'appairage.
            onUnauthorized = { appScope.launch { sessionStore.wipeLocal() } }
        )
    }

    val syncQueue: SyncQueue by lazy { SyncQueue(database.queueDao(), database.transactionRunner) }

    val networkMonitor: NetworkMonitor by lazy { NetworkMonitor(appContext) }

    /** Syncs WorkManager : retour du réseau, push FCM, passage horaire. */
    val syncScheduler: SyncScheduler by lazy { SyncScheduler(appContext) }

    val syncManager: SyncManager by lazy {
        SyncManager(
            db = database,
            queue = syncQueue,
            api = apiClient,
            scope = appScope,
            sessionKey = { sessionStore.session.value?.token },
            online = networkMonitor.online,
            onSpace = ::applySpace,
            scheduleOnNetwork = { syncScheduler.scheduleOnNetwork() }
        )
    }

    val repository: OrbitRepository by lazy {
        OrbitRepository(
            db = database,
            queue = syncQueue,
            session = { sessionStore.session.value },
            sessionStore = sessionStore,
            api = { apiClient },
            onSpace = ::applySpace,
            flushSync = { syncManager.flush() },
            requestSync = syncManager::requestSyncAfterLocalChange
        )
    }

    /** Sync au lancement, au retour au premier plan, au retour du réseau et toutes les 60 s appli visible. */
    val syncTriggers: SyncTriggers by lazy {
        SyncTriggers(
            flush = { syncManager.flush() },
            sessionKey = sessionStore.session.map { it?.token },
            online = networkMonitor.online
        )
    }

    /** Jeton FCM → Worker (push "sync") et, plus tard, Wenn (push "cycle"). */
    val pushTokens: PushTokenManager by lazy {
        PushTokenManager(
            prefs = appContext.getSharedPreferences(PushTokenManager.PREFS_NAME, Context.MODE_PRIVATE),
            session = sessionStore.session,
            scope = appScope,
            firebaseReady = { isFirebaseReady(appContext) },
            fetchToken = { fetchFcmToken() },
            sendToken = { apiClient.putFcmToken(it) }
        )
    }

    val capacitorMigration: CapacitorMigration by lazy {
        CapacitorMigration(
            appContext, sessionStore, wennTokenStore,
            // Session reprise : jeton FCM toujours renvoyé une fois.
            onSessionRestored = { pushTokens.clearSent() }
        )
    }

    /** Réaction au push `{type:"cycle"}` de Wenn (relecture du résumé : jalon 5). */
    @Volatile
    var cycleChangedHandler: () -> Unit = {}

    fun onCycleChanged() {
        try {
            cycleChangedHandler()
        } catch (e: Exception) {
            Log.w(TAG, "Relecture du cycle impossible", e)
        }
    }

    /** Sync horaire WorkManager planifiée tant qu'un espace est relié (annulée par `wipeLocal`). */
    fun startPeriodicSync() {
        appScope.launch {
            sessionStore.session.map { it != null }.distinctUntilChanged().collect { paired ->
                if (paired) syncScheduler.schedulePeriodic()
            }
        }
    }

    /** Espace renvoyé par le Worker : gardé, et rôle du téléphone aligné. */
    private fun applySpace(space: SpaceInfo) {
        spaceStore.save(space)
        Role.fromWire(space.role)?.let(sessionStore::updateRole)
    }

    private companion object {
        const val TAG = "OrbitApp"
    }
}
