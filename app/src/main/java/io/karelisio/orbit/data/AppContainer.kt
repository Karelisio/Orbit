package io.karelisio.orbit.data

import android.content.Context
import android.util.Log
import io.karelisio.orbit.BuildConfig
import io.karelisio.orbit.crash.CrashLog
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
import io.karelisio.orbit.deeplink.CalendarOpenRequests
import io.karelisio.orbit.push.PushTokenManager
import io.karelisio.orbit.push.fetchFcmToken
import io.karelisio.orbit.push.isFirebaseReady
import io.karelisio.orbit.reminders.ReminderScheduler
import io.karelisio.orbit.update.ApkDownloader
import io.karelisio.orbit.update.ApkInstaller
import io.karelisio.orbit.update.UpdateChecker
import io.karelisio.orbit.update.UpdateManager
import io.karelisio.orbit.wenn.WennApi
import io.karelisio.orbit.wenn.WennRepository
import io.karelisio.orbit.widget.OrbitWidgets
import io.karelisio.orbit.widget.WidgetUpdater
import io.karelisio.orbit.widget.widgetSnapshots
import java.io.File
import kotlinx.coroutines.CancellationException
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
            // Rappels de cet espace annulés, lien profond en attente oublié.
            store.addWipeListener { reminderScheduler.cancelAll() }
            store.addWipeListener { calendarRequests.clear() }
        }
    }

    /**
     * Enregistre un nettoyeur appelé après chaque effacement local de l'espace
     * (`SessionStore.wipeLocal`) : widgets, rappels.
     */
    fun addLocalDataCleaner(cleaner: suspend () -> Unit) = sessionStore.addWipeListener(cleaner)

    /** Espace courant (nom, « ensemble depuis », membres), gardé pour le hors ligne. */
    val spaceStore: SpaceStore by lazy {
        SpaceStore(appContext.getSharedPreferences(SpaceStore.PREFS_NAME, Context.MODE_PRIVATE))
    }

    /** Jeton `orb_…` de liaison avec Wenn. */
    val wennTokenStore: WennTokenStore by lazy {
        WennTokenStore(appContext.getSharedPreferences(WennTokenStore.PREFS_NAME, Context.MODE_PRIVATE))
    }

    /** Résumé du cycle lu depuis l'API de Wenn (dernier résumé en cache pour le hors ligne). */
    val wennRepository: WennRepository by lazy {
        WennRepository(
            prefs = appContext.getSharedPreferences(WennTokenStore.PREFS_NAME, Context.MODE_PRIVATE),
            tokenStore = wennTokenStore,
            client = WennApi(BuildConfig.WENN_API_URL),
            fcmToken = { pushTokens.currentToken() },
            scope = appScope
        )
    }

    /** Rappels d'événements (AlarmManager), alignés sur les événements de Room. */
    val reminderScheduler: ReminderScheduler by lazy {
        ReminderScheduler(
            context = appContext,
            prefs = appContext.getSharedPreferences(ReminderScheduler.PREFS_NAME, Context.MODE_PRIVATE),
            events = repository.events,
            scope = appScope
        )
    }

    /** Redessine les quatre widgets à chaque changement de leurs données (Room, réglages, Wenn). */
    val widgetUpdater: WidgetUpdater by lazy {
        WidgetUpdater(widgetSnapshots(this), appScope, refresh = { OrbitWidgets.refreshAll(appContext) })
    }

    /** Lien profond io.karelisio.orbit://calendar?date=… en attente (widget, rappel). */
    val calendarRequests: CalendarOpenRequests by lazy { CalendarOpenRequests() }

    /** Dernière fermeture brutale (écrite par [CrashLog.install]). */
    val crashLog: CrashLog by lazy {
        CrashLog(
            file = CrashLog.file(appContext),
            prefs = appContext.getSharedPreferences(CrashLog.PREFS_NAME, Context.MODE_PRIVATE)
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

    /** Jeton FCM → Worker (push "sync") et Wenn (push "cycle"). */
    val pushTokens: PushTokenManager by lazy {
        PushTokenManager(
            prefs = appContext.getSharedPreferences(PushTokenManager.PREFS_NAME, Context.MODE_PRIVATE),
            session = sessionStore.session,
            scope = appScope,
            firebaseReady = { isFirebaseReady(appContext) },
            fetchToken = { fetchFcmToken() },
            sendToken = { apiClient.putFcmToken(it) }
        ).also { manager ->
            // Chaque jeton connu (lancement appairé, nouveau jeton) part aussi chez Wenn si relié.
            manager.addTokenListener { wennRepository.registerFcm(it) }
        }
    }

    val capacitorMigration: CapacitorMigration by lazy {
        CapacitorMigration(
            appContext, sessionStore, wennTokenStore,
            // Session reprise : jeton FCM toujours renvoyé une fois.
            onSessionRestored = { pushTokens.clearSent() }
        )
    }

    /** Mises à jour in-app (releases GitHub, PackageInstaller). */
    val updateManager: UpdateManager by lazy {
        val http = UpdateChecker.httpClient()
        UpdateManager(
            context = appContext,
            prefs = prefsStore,
            checker = UpdateChecker(BuildConfig.GITHUB_REPO, http),
            downloader = ApkDownloader(http, File(appContext.cacheDir, "updates")),
            installer = ApkInstaller(appContext),
            scope = appScope,
            currentVersion = BuildConfig.VERSION_NAME
        )
    }

    /** Réaction au push `{type:"cycle"}` de Wenn : relecture du résumé. */
    @Volatile
    var cycleChangedHandler: () -> Unit = { wennRepository.refreshAsync() }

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

    /**
     * Espace manquant alors que le téléphone est relié (reprise de la 1.1.x,
     * données effacées, sync en échec) : relu tout de suite (`GET /me`) au
     * lancement et à chaque appairage, sans attendre une sync réussie. Sans
     * lui, l'autre membre est inconnu (« Pour qui », couleurs, budget).
     * Hors ligne : nouvel essai à la prochaine sync (qui renvoie l'espace).
     */
    fun refreshSpaceWhenMissing() {
        appScope.launch {
            sessionStore.session.map { it?.token }.distinctUntilChanged().collect { token ->
                if (token == null || spaceStore.space.value != null) return@collect
                try {
                    val space = apiClient.me()
                    // Réponse d'une session déjà quittée : ignorée.
                    if (sessionStore.session.value?.token == token) applySpace(space)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Lecture de l'espace impossible", e)
                }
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
