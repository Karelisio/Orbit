package io.karelisio.orbit.wenn

import android.content.SharedPreferences
import androidx.core.content.edit
import io.karelisio.orbit.data.prefs.WennTokenStore
import io.karelisio.orbit.logic.WennSummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Réponse de `GET /orbit/summary` de Wenn, telle qu'envoyée (et gardée en cache). */
@Serializable
data class WennSummaryDto(
    val today: String,
    val phase: String? = null,
    @SerialName("cycle_day") val cycleDay: Int? = null,
    @SerialName("next_period_start") val nextPeriodStart: String? = null,
    @SerialName("days_until_next_period") val daysUntilNextPeriod: Int? = null,
    @SerialName("last_period_start") val lastPeriodStart: String? = null,
    @SerialName("average_cycle_length") val averageCycleLength: Int = 28,
    @SerialName("average_period_length") val averagePeriodLength: Int = 5,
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
        averageCycleLength = averageCycleLength,
        averagePeriodLength = averagePeriodLength,
        ovulationDate = ovulationDate,
        fertileWindowStart = fertileWindowStart,
        fertileWindowEnd = fertileWindowEnd,
        updatedAt = updatedAt,
    )
}

private val WennJson = Json { ignoreUnknownKeys = true; explicitNulls = false }

/** Résumé JSON (réponse de Wenn ou cache) ; null s'il est illisible. */
fun parseWennSummary(json: String?): WennSummary? =
    json?.let { runCatching { WennJson.decodeFromString(WennSummaryDto.serializer(), it).toSummary() }.getOrNull() }

/**
 * Résumé du cycle de la titulaire, lu depuis Wenn (jamais depuis une base).
 * Pour l'instant : le dernier résumé gardé en cache (clé "summary" des
 * SharedPreferences "orbit_wenn", à côté du jeton) ; la lecture réseau
 * arrive au jalon 5. Sans jeton (Wenn non relié), aucun résumé.
 */
class WennRepository(
    private val prefs: SharedPreferences,
    tokenStore: WennTokenStore,
    scope: CoroutineScope,
) {
    private val cacheJson = MutableStateFlow(prefs.getString(KEY_SUMMARY, null))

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

    /** Garde le résumé reçu de Wenn (JSON brut de la réponse). */
    fun saveSummaryJson(json: String) {
        prefs.edit { putString(KEY_SUMMARY, json) }
        cacheJson.value = json
    }

    /** Lien rompu (401) ou Wenn délié : cache vidé. */
    fun clearCache() {
        prefs.edit { remove(KEY_SUMMARY) }
        cacheJson.value = null
    }

    private companion object {
        const val KEY_SUMMARY = "summary"
    }
}
