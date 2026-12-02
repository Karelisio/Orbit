package io.karelisio.orbit.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import io.karelisio.orbit.data.model.MetaEntry
import io.karelisio.orbit.data.model.OrbitEvent
import io.karelisio.orbit.data.model.OrbitEventCategory
import io.karelisio.orbit.data.model.OrbitExpense
import io.karelisio.orbit.data.model.OrbitJournalEntry
import io.karelisio.orbit.data.model.OrbitTask
import io.karelisio.orbit.data.model.QueueEntryEntity
import io.karelisio.orbit.data.model.SyncErrorEntity
import io.karelisio.orbit.data.sync.QueueKey
import io.karelisio.orbit.data.sync.QueueStorage
import kotlinx.coroutines.flow.Flow

// Lectures pour l'UI : lignes vivantes (deleted_at IS NULL), mêmes tris que
// les hooks de l'appli web (useEvents, useTasks, useExpenses, useJournal,
// useEventCategories).

@Dao
interface EventDao {
    @Query("SELECT * FROM orbit_events WHERE deleted_at IS NULL ORDER BY starts_at ASC, id ASC")
    fun observeLive(): Flow<List<OrbitEvent>>

    @Query("SELECT * FROM orbit_events WHERE id = :id")
    suspend fun get(id: String): OrbitEvent?

    @Upsert
    suspend fun upsert(rows: List<OrbitEvent>)

    @Query("DELETE FROM orbit_events WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface TaskDao {
    /** Non faites d'abord, puis échéance croissante (sans échéance après), puis plus récentes. */
    @Query(
        "SELECT * FROM orbit_tasks WHERE deleted_at IS NULL " +
            "ORDER BY done ASC, due_date IS NULL ASC, due_date ASC, created_at DESC, id ASC"
    )
    fun observeLive(): Flow<List<OrbitTask>>

    @Query("SELECT * FROM orbit_tasks WHERE id = :id")
    suspend fun get(id: String): OrbitTask?

    @Upsert
    suspend fun upsert(rows: List<OrbitTask>)

    @Query("DELETE FROM orbit_tasks WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface JournalDao {
    @Query("SELECT * FROM orbit_journal_entries WHERE deleted_at IS NULL ORDER BY created_at DESC, id ASC")
    fun observeLive(): Flow<List<OrbitJournalEntry>>

    @Query("SELECT * FROM orbit_journal_entries WHERE id = :id")
    suspend fun get(id: String): OrbitJournalEntry?

    @Upsert
    suspend fun upsert(rows: List<OrbitJournalEntry>)

    @Query("DELETE FROM orbit_journal_entries WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM orbit_expenses WHERE deleted_at IS NULL ORDER BY spent_at DESC, created_at DESC, id ASC")
    fun observeLive(): Flow<List<OrbitExpense>>

    @Query("SELECT * FROM orbit_expenses WHERE id = :id")
    suspend fun get(id: String): OrbitExpense?

    @Upsert
    suspend fun upsert(rows: List<OrbitExpense>)

    @Query("DELETE FROM orbit_expenses WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface EventCategoryDao {
    @Query("SELECT * FROM orbit_event_categories WHERE deleted_at IS NULL ORDER BY created_at ASC, id ASC")
    fun observeLive(): Flow<List<OrbitEventCategory>>

    @Query("SELECT * FROM orbit_event_categories WHERE deleted_at IS NULL")
    suspend fun live(): List<OrbitEventCategory>

    @Query("SELECT * FROM orbit_event_categories WHERE id = :id")
    suspend fun get(id: String): OrbitEventCategory?

    @Upsert
    suspend fun upsert(rows: List<OrbitEventCategory>)

    @Query("DELETE FROM orbit_event_categories WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface QueueDao : QueueStorage {
    @Query("SELECT * FROM sync_queue WHERE table_name = :tableName AND row_id = :rowId")
    override suspend fun find(tableName: String, rowId: String): QueueEntryEntity?

    @Insert
    override suspend fun insert(entry: QueueEntryEntity): Long

    @Update
    override suspend fun update(entry: QueueEntryEntity)

    @Query("DELETE FROM sync_queue WHERE table_name = :tableName AND row_id = :rowId AND version = :version")
    override suspend fun deleteIfVersion(tableName: String, rowId: String, version: String): Int

    @Query("SELECT * FROM sync_queue ORDER BY seq ASC LIMIT :limit")
    override suspend fun first(limit: Int): List<QueueEntryEntity>

    @Query("SELECT COUNT(*) FROM sync_queue")
    override suspend fun count(): Int

    @Query("SELECT table_name AS tableName, row_id AS rowId FROM sync_queue")
    override suspend fun keys(): List<QueueKey>

    @Query("DELETE FROM sync_queue")
    override suspend fun clear()

    @Query("SELECT COUNT(*) FROM sync_queue")
    fun observeCount(): Flow<Int>
}

@Dao
interface SyncErrorDao {
    @Insert
    suspend fun insert(error: SyncErrorEntity)

    /** Ne garde que les [keep] erreurs les plus récentes. */
    @Query("DELETE FROM sync_errors WHERE id NOT IN (SELECT id FROM sync_errors ORDER BY id DESC LIMIT :keep)")
    suspend fun trim(keep: Int)

    @Query("SELECT * FROM sync_errors ORDER BY id DESC")
    fun observeAll(): Flow<List<SyncErrorEntity>>

    @Query("DELETE FROM sync_errors")
    suspend fun clear()
}

@Dao
interface MetaDao {
    @Query("SELECT value FROM sync_meta WHERE `key` = :key")
    suspend fun get(key: String): String?

    @Upsert
    suspend fun put(entry: MetaEntry)
}
