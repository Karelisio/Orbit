package io.karelisio.orbit.data

import io.karelisio.orbit.data.model.QueueEntryEntity
import io.karelisio.orbit.data.model.SyncTable
import io.karelisio.orbit.data.model.rowId
import io.karelisio.orbit.data.sync.QueueKey
import io.karelisio.orbit.data.sync.QueueStorage
import io.karelisio.orbit.data.sync.SyncStore
import io.karelisio.orbit.data.sync.TransactionRunner
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Transaction factice : exécute le bloc (les tests sont mono-thread). */
object DirectTransactions : TransactionRunner {
    override suspend fun <T> inTransaction(block: suspend () -> T): T = block()
}

/** File en mémoire, mêmes règles que la table Room (seq auto, (table,row_id) unique). */
class InMemoryQueueStorage : QueueStorage {
    private val entries = mutableListOf<QueueEntryEntity>()
    private var nextSeq = 1L

    val all: List<QueueEntryEntity> get() = entries.sortedBy { it.seq }

    override suspend fun find(tableName: String, rowId: String) =
        entries.firstOrNull { it.tableName == tableName && it.rowId == rowId }

    override suspend fun insert(entry: QueueEntryEntity): Long {
        check(find(entry.tableName, entry.rowId) == null) { "UNIQUE(table_name,row_id) violé" }
        val seq = nextSeq++
        entries += entry.copy(seq = seq)
        return seq
    }

    override suspend fun update(entry: QueueEntryEntity) {
        val index = entries.indexOfFirst { it.seq == entry.seq }
        check(index >= 0)
        entries[index] = entry
    }

    override suspend fun deleteIfVersion(tableName: String, rowId: String, version: String): Int {
        val before = entries.size
        entries.removeAll { it.tableName == tableName && it.rowId == rowId && it.version == version }
        return before - entries.size
    }

    override suspend fun first(limit: Int) = all.take(limit)
    override suspend fun count() = entries.size
    override suspend fun keys() = entries.map { QueueKey(it.tableName, it.rowId) }
    override suspend fun clear() = entries.clear()
}

class FakeSyncStore : SyncStore, TransactionRunner by DirectTransactions {
    var cursorValue = 0L
    val rows: Map<SyncTable, MutableMap<String, JsonObject>> = SyncTable.entries.associateWith { mutableMapOf() }
    val errors = mutableListOf<Triple<String, String, String>>()

    override suspend fun cursor() = cursorValue
    override suspend fun setCursor(cursor: Long) {
        cursorValue = cursor
    }

    override suspend fun upsertServerRows(table: SyncTable, rows: List<JsonObject>) {
        for (row in rows) this.rows.getValue(table)[row.rowId()!!] = row
    }

    override suspend fun deleteRow(table: SyncTable, id: String) {
        rows.getValue(table).remove(id)
    }

    override suspend fun logError(tableName: String, rowId: String, message: String) {
        errors += Triple(tableName, rowId, message)
    }
}

/** Ligne `orbit_events` telle que le Worker la renvoie. */
fun eventRow(id: String, title: String = "Événement $id", updatedAt: String = "2026-01-01T00:00:00.000Z") =
    buildJsonObject {
        put("id", id)
        put("couple_id", "h1")
        put("title", title)
        put("description", null as String?)
        put("location", null as String?)
        put("category", "Autre")
        put("color", null as String?)
        put("starts_at", "2026-03-01T09:00:00.000Z")
        put("ends_at", null as String?)
        put("all_day", false)
        put("reminder_minutes_before", buildJsonArray { add(JsonPrimitive(15)) })
        put("assigned_to", null as String?)
        put("recurrence", "none")
        put("created_by", "m1")
        put("created_at", "2026-01-01T00:00:00.000Z")
        put("updated_at", updatedAt)
        put("deleted_at", null as String?)
    }

/** Ligne `orbit_tasks` telle que le Worker la renvoie. */
fun taskRow(id: String, title: String = "Tâche $id") =
    buildJsonObject {
        put("id", id)
        put("couple_id", "h1")
        put("title", title)
        put("notes", null as String?)
        put("assigned_to", null as String?)
        put("due_date", null as String?)
        put("recurrence", "none")
        put("recurrence_interval", 1)
        put("recurrence_day", null as Int?)
        put("done", false)
        put("done_at", null as String?)
        put("created_by", "m1")
        put("created_at", "2026-01-01T00:00:00.000Z")
        put("updated_at", "2026-01-01T00:00:00.000Z")
        put("deleted_at", null as String?)
    }

/** Ligne `orbit_event_categories` telle que le Worker la renvoie. */
fun categoryRow(id: String, name: String) =
    buildJsonObject {
        put("id", id)
        put("couple_id", "h1")
        put("name", name)
        put("color", "#6750a4")
        put("created_at", "2026-01-01T00:00:00.000Z")
        put("updated_at", "2026-01-01T00:00:00.000Z")
        put("deleted_at", null as String?)
    }

fun JsonObject.with(key: String, value: String) = JsonObject(this + (key to JsonPrimitive(value)))
