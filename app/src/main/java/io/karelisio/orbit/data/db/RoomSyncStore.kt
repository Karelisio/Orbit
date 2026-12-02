package io.karelisio.orbit.data.db

import io.karelisio.orbit.data.model.MetaEntry
import io.karelisio.orbit.data.model.OrbitEvent
import io.karelisio.orbit.data.model.OrbitEventCategory
import io.karelisio.orbit.data.model.OrbitExpense
import io.karelisio.orbit.data.model.OrbitJournalEntry
import io.karelisio.orbit.data.model.OrbitJson
import io.karelisio.orbit.data.model.OrbitTask
import io.karelisio.orbit.data.model.SyncErrorEntity
import io.karelisio.orbit.data.model.SyncTable
import io.karelisio.orbit.data.model.isoTimestamp
import io.karelisio.orbit.data.sync.SyncStore
import io.karelisio.orbit.data.sync.TransactionRunner
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonObject

/** [SyncStore] sur Room : lignes, curseur (table `sync_meta`) et journal d'erreurs. */
class RoomSyncStore(private val db: OrbitDatabase) : SyncStore, TransactionRunner by db.transactionRunner {

    override suspend fun cursor(): Long = db.metaDao().get(KEY_CURSOR)?.toLongOrNull() ?: 0L

    override suspend fun setCursor(cursor: Long) = db.metaDao().put(MetaEntry(KEY_CURSOR, cursor.toString()))

    override suspend fun upsertServerRows(table: SyncTable, rows: List<JsonObject>) {
        when (table) {
            SyncTable.EVENTS -> db.eventDao().upsert(decodeAll(rows, OrbitEvent.serializer()))
            SyncTable.TASKS -> db.taskDao().upsert(decodeAll(rows, OrbitTask.serializer()))
            SyncTable.JOURNAL -> db.journalDao().upsert(decodeAll(rows, OrbitJournalEntry.serializer()))
            SyncTable.EXPENSES -> db.expenseDao().upsert(decodeAll(rows, OrbitExpense.serializer()))
            SyncTable.EVENT_CATEGORIES -> db.eventCategoryDao().upsert(decodeAll(rows, OrbitEventCategory.serializer()))
        }
    }

    override suspend fun deleteRow(table: SyncTable, id: String) {
        when (table) {
            SyncTable.EVENTS -> db.eventDao().delete(id)
            SyncTable.TASKS -> db.taskDao().delete(id)
            SyncTable.JOURNAL -> db.journalDao().delete(id)
            SyncTable.EXPENSES -> db.expenseDao().delete(id)
            SyncTable.EVENT_CATEGORIES -> db.eventCategoryDao().delete(id)
        }
    }

    override suspend fun logError(tableName: String, rowId: String, message: String) {
        db.syncErrorDao().insert(
            SyncErrorEntity(at = isoTimestamp(), tableName = tableName, rowId = rowId, message = message)
        )
        db.syncErrorDao().trim(MAX_ERRORS)
    }

    companion object {
        const val KEY_CURSOR = "sync_cursor"
        const val MAX_ERRORS = 20

        /** Lignes JSON → entités ; une ligne illisible (colonne manquante…) est ignorée. */
        fun <T> decodeAll(rows: List<JsonObject>, serializer: KSerializer<T>): List<T> =
            rows.mapNotNull { row -> runCatching { OrbitJson.decodeFromJsonElement(serializer, row) }.getOrNull() }
    }
}
