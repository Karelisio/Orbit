package io.karelisio.orbit.wenn

import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.karelisio.orbit.data.prefs.WennTokenStore
import io.karelisio.orbit.logic.WennSummary
import io.karelisio.orbit.ui.OFFLINE_MESSAGE
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Réponse de `GET /orbit/summary` de Wenn, telle qu'envoyée (et gardée en
 * cache). Les moyennes peuvent être décimales : arrondies à l'entier le plus
 * proche pour la logique du cycle.
 */
@Serializable
data class WennSummaryDto(
    val today: String,
    val phase: String? = null,
    @SerialName("cycle_day") val cycleDay: Int? = null,
    @SerialName("next_period_start") val nextPeriodStart: String? = null,
    @SerialName("days_until_next_period") val daysUntilNextPeriod: Int? = null,
    @SerialName("last_period_start") val lastPeriodStart: String? = null,
    @SerialName("average_cycle_length") val averageCycleLength: Double? = null,
    @SerialName("average_period_length") val averagePeriodLength: Double? = null,
    @SerialName("ovulation_date") val ovulationDate: String? = null,
    @SerialName("fertile_window_start") val fertileWindowStart: String? = null,
    @SerialName("fertile_window_end") val fertileWindowEnd: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
) {
    fun toSummary() = WennSummary(
        today = today,
        phase = phase,
        cycleDay = cycleDay,
        nextPeriodStart = nextPeriodStart,
        daysUntilNextPeriod = daysUntilNextPeriod,
        lastPeriodStart = lastPeriodStart,
        averageCycleLength = averageCycleLength.roundedOr(DEFAULT_CYCLE_LENGTH),
        averagePeriodLength = averagePeriodLength.roundedOr(DEFAULT_PERIOD_LENGTH),
        ovulationDate = ovulationDate,
        fertileWindowStart = fertileWindowStart,
        fertileWindowEnd = fertileWindowEnd,
        updatedAt = updatedAt,
    )
}

private const val DEFAULT_CYCLE_LENGTH = 28
private const val DEFAULT_PERIOD_LENGTH = 5

/** Moyenne arrondie à l'entier le plus proche ; absente ou aberrante : valeur par défaut. */
private fun Double?.roundedOr(default: Int): Int =
    if (this == null || !isFinite() || this < 1) default else roundToInt()

private val WennJson = Json { ignoreUnknownKeys = true; explicitNulls = false }

/** Résumé JSON (réponse de Wenn ou cache) ; null s'il est illisible. */
fun parseWennSummary(json: String?): WennSummary? =
    json?.let { runCatching { WennJson.decodeFromString(WennSummaryDto.serializer(), it).toSummary() }.getOrNull() }

/** Lecture du résumé, d'après la réponse de Wenn (logique pure). */
sealed interface SummaryOutcome {
    /** 200 et résumé lisible ([json] gardé tel quel en cache). */
    data class Ok(val json: String) : SummaryOutcome
    /** 401 : jeton inconnu ou révoqué. */
    data object Revoked : SummaryOutcome
    /** 403 : jeton valable mais pas pour cette route (pas un jeton « Lier à Orbit »). */
    data object WrongToken : SummaryOutcome
    /** Pas de réseau, Wenn injoignable. */
    data object Offline : SummaryOutcome
    /** Toute autre réponse (5xx, corps illisible). */
    data class Failed(val status: Int) : SummaryOutcome
}

fun summaryOutcome(response: WennResponse): SummaryOutcome = when (response.status) {
    0 -> SummaryOutcome.Offline
    401 -> SummaryOutcome.Revoked
    403 -> SummaryOutcome.WrongToken
    200 -> response.body?.takeIf { parseWennSummary(it) != null }?.let(SummaryOutcome::Ok)
        ?: SummaryOutcome.Failed(200)
    else -> SummaryOutcome.Failed(response.status)
}

/** Messages affichés dans Réglages et sur la carte cycle de l'Accueil. */
object WennMessages {
    const val NOT_A_TOKEN = "Ce n’est pas un jeton Wenn : il commence par « orb_ » (Wenn → Réglages → « Lier à Orbit »)."
    const val REVOKED = "Le lien avec Wenn a été révoqué. Génère un nouveau jeton dans Wenn (Réglages → « Lier à Orbit ») pour relier."
    const val WRONG_TOKEN = "Ce jeton n’est pas le bon (jeton Orbit de Wenn attendu)."
    const val UNKNOWN_TOKEN = "Jeton inconnu ou révoqué : génère-en un nouveau dans Wenn."

    fun failed(status: Int) = "Wenn ne répond pas correctement (HTTP $status)."
}

/**
 * Résumé du cycle de la titulaire, lu depuis l'API de Wenn (jamais depuis une
 * base) : relu au retour au premier plan (lancement compris, [start]) et sur
 * push `{type:"cycle"}` ([refreshAsync]). Dernier résumé gardé en cache (clé
 * "summary" des SharedPreferences "orbit_wenn", à côté du jeton) pour le hors
 * ligne. 401 : jeton et cache effacés, « Relier à Wenn » ; 403 : jeton gardé,
 * message ; hors ligne : le cache reste. Sans jeton, aucun résumé.
 *
 * @param fcmToken jeton FCM courant de ce téléphone (null sans Firebase).
 */
class WennRepository(
    private val prefs: SharedPreferences,
    private val tokenStore: WennTokenStore,
    private val client: WennClient,
    private val fcmToken: suspend () -> String?,
    private val scope: CoroutineScope,
) {
    private val cacheJson = MutableStateFlow(prefs.getString(KEY_SUMMARY, null))
    private val _problem = MutableStateFlow(prefs.getString(KEY_PROBLEM, null))
    private val mutex = Mutex()

    /** Wenn relié sur ce téléphone (jeton `orb_…` présent). */
    val linked: StateFlow<Boolean> = tokenStore.token
        .map { it != null }
        .stateIn(scope, SharingStarted.Eagerly, tokenStore.token.value != null)

    val summary: StateFlow<WennSummary?> = combine(tokenStore.token, cacheJson) { token, json ->
        if (token == null) null else parseWennSummary(json)
    }.stateIn(
        scope,
        SharingStarted.Eagerly,
        if (tokenStore.token.value == null) null else parseWennSummary(cacheJson.value)
    )

    /** Problème du lien à afficher (révoqué, mauvais jeton) ; null si tout va bien. Gardé d'un lancement à l'autre. */
    val problem: StateFlow<String?> = _problem.asStateFlow()

    /** Relecture à chaque passage au premier plan (lancement compris). */
    fun start(owner: LifecycleOwner) {
        owner.lifecycleScope.launch {
            owner.repeatOnLifecycle(Lifecycle.State.STARTED) { refreshSafely() }
        }
    }

    /** Push `{type:"cycle"}` de Wenn. */
    fun refreshAsync() {
        scope.launch { refreshSafely() }
    }

    /** Relit le résumé. Sans jeton : rien ; sans réseau : le cache reste. */
    suspend fun refresh() = mutex.withLock {
        val token = tokenStore.token.value ?: return@withLock
        val outcome = summaryOutcome(client.summary(token))
        // Délié ou relié autrement pendant l'appel : réponse périmée.
        if (tokenStore.token.value != token) return@withLock
        when (outcome) {
            is SummaryOutcome.Ok -> {
                saveSummaryJson(outcome.json)
                setProblem(null)
            }
            SummaryOutcome.Revoked -> {
                forget()
                setProblem(WennMessages.REVOKED)
            }
            SummaryOutcome.WrongToken -> setProblem(WennMessages.WRONG_TOKEN)
            SummaryOutcome.Offline, is SummaryOutcome.Failed -> Unit
        }
    }

    /**
     * Relie Wenn avec un jeton collé : vérifié par une première lecture du
     * résumé, enregistré seulement si elle réussit, puis jeton FCM envoyé à
     * Wenn. Renvoie le message d'erreur, ou null une fois relié.
     */
    suspend fun link(raw: String): String? {
        val candidate = raw.trim()
        if (!WennTokenStore.isWennToken(candidate)) return WennMessages.NOT_A_TOKEN
        val error = mutex.withLock {
            when (val outcome = summaryOutcome(client.summary(candidate))) {
                is SummaryOutcome.Ok -> {
                    saveSummaryJson(outcome.json)
                    prefs.edit { remove(KEY_REGISTERED_FCM) }
                    tokenStore.set(candidate)
                    setProblem(null)
                    null
                }
                SummaryOutcome.Offline -> OFFLINE_MESSAGE
                SummaryOutcome.Revoked -> WennMessages.UNKNOWN_TOKEN
                SummaryOutcome.WrongToken -> WennMessages.WRONG_TOKEN
                is SummaryOutcome.Failed -> WennMessages.failed(outcome.status)
            }
        }
        if (error == null) currentFcmToken()?.let { registerFcm(it) }
        return error
    }

    /** Délie : retire le jeton FCM côté Wenn (au mieux), puis oublie le jeton et le cache. */
    suspend fun unlink() {
        val token = tokenStore.token.value
        if (token != null) {
            currentFcmToken()?.let { client.unregister(token, it) }
        }
        mutex.withLock {
            forget()
            setProblem(null)
        }
    }

    /** Jeton FCM de ce téléphone envoyé à Wenn (à chaque nouveau jeton), s'il n'y est pas déjà. */
    suspend fun registerFcm(fcm: String) {
        val token = tokenStore.token.value ?: return
        if (prefs.getString(KEY_REGISTERED_FCM, null) == fcm) return
        val response = client.register(token, fcm)
        if (response.status in 200..299 && tokenStore.token.value == token) {
            prefs.edit { putString(KEY_REGISTERED_FCM, fcm) }
        }
    }

    /** Garde le résumé reçu de Wenn (JSON brut de la réponse). */
    private fun saveSummaryJson(json: String) {
        prefs.edit { putString(KEY_SUMMARY, json) }
        cacheJson.value = json
    }

    private fun forget() {
        tokenStore.clear()
        prefs.edit {
            remove(KEY_SUMMARY)
            remove(KEY_REGISTERED_FCM)
        }
        cacheJson.value = null
    }

    private fun setProblem(message: String?) {
        prefs.edit { if (message == null) remove(KEY_PROBLEM) else putString(KEY_PROBLEM, message) }
        _problem.value = message
    }

    private suspend fun currentFcmToken(): String? = try {
        fcmToken()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Jeton FCM indisponible", e)
        null
    }

    private suspend fun refreshSafely() {
        try {
            refresh()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Relecture du cycle impossible", e)
        }
    }

    private companion object {
        const val KEY_SUMMARY = "summary"
        const val KEY_PROBLEM = "problem"
        const val KEY_REGISTERED_FCM = "registered_fcm"
        const val TAG = "OrbitWenn"
    }
}
