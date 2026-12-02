package io.karelisio.orbit.data.api

import io.karelisio.orbit.data.model.SyncTable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/**
 * Erreur du Worker : [status] = code HTTP, 0 si le serveur est injoignable
 * (réseau absent, délai dépassé) — jamais traité comme un refus.
 */
class ApiException(val status: Int, message: String, cause: Throwable? = null) : Exception(message, cause) {
    val isNetwork: Boolean get() = status == 0
}

/** `POST /pair/create` et `POST /pair/join`. */
@Serializable
data class PairResponse(
    val token: String,
    @SerialName("member_id") val memberId: String,
    @SerialName("household_id") val householdId: String,
    val role: String
)

@Serializable
data class PairCode(
    val code: String,
    /** Expiration (ms depuis l'epoch). */
    @SerialName("expires_at") val expiresAt: Long
)

/** Espace (`GET /me`, `PUT /couple`, champ `space` de `POST /sync`). */
@Serializable
data class SpaceInfo(
    @SerialName("member_id") val memberId: String,
    val role: String,
    val couple: CoupleInfo
)

@Serializable
data class CoupleInfo(
    val id: String,
    val name: String,
    /** « aaaa-mm-jj » ou null. */
    @SerialName("together_since") val togetherSince: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("owner_id") val ownerId: String? = null,
    @SerialName("partner_id") val partnerId: String? = null
)

@Serializable
data class SyncChange(
    val table: String,
    val row: JsonObject
)

@Serializable
data class SyncRequest(
    val since: Long,
    val changes: List<SyncChange>
)

/** Lignes par table, telles que le Worker les renvoie (JSON brut). */
@Serializable
data class TableRows(
    @SerialName("orbit_events") val events: List<JsonObject> = emptyList(),
    @SerialName("orbit_tasks") val tasks: List<JsonObject> = emptyList(),
    @SerialName("orbit_journal_entries") val journal: List<JsonObject> = emptyList(),
    @SerialName("orbit_expenses") val expenses: List<JsonObject> = emptyList(),
    @SerialName("orbit_event_categories") val eventCategories: List<JsonObject> = emptyList()
) {
    operator fun get(table: SyncTable): List<JsonObject> = when (table) {
        SyncTable.EVENTS -> events
        SyncTable.TASKS -> tasks
        SyncTable.JOURNAL -> journal
        SyncTable.EXPENSES -> expenses
        SyncTable.EVENT_CATEGORIES -> eventCategories
    }
}

@Serializable
data class SyncResponse(
    /** "ok" | "stale" | "rejected", une valeur par écriture envoyée. */
    val results: List<String> = emptyList(),
    val reasons: List<String?> = emptyList(),
    val rows: TableRows = TableRows(),
    val conflicts: TableRows = TableRows(),
    val cursor: Long,
    val space: SpaceInfo? = null
)

@Serializable
internal data class ErrorBody(val error: String? = null)
