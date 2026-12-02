package io.karelisio.orbit.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.withTransaction
import io.karelisio.orbit.data.model.MetaEntry
import io.karelisio.orbit.data.model.OrbitEvent
import io.karelisio.orbit.data.model.OrbitEventCategory
import io.karelisio.orbit.data.model.OrbitExpense
import io.karelisio.orbit.data.model.OrbitJournalEntry
import io.karelisio.orbit.data.model.OrbitTask
import io.karelisio.orbit.data.model.QueueEntryEntity
import io.karelisio.orbit.data.model.SyncErrorEntity
import io.karelisio.orbit.data.sync.TransactionRunner

@Database(
    entities = [
        OrbitEvent::class,
        OrbitTask::class,
        OrbitJournalEntry::class,
        OrbitExpense::class,
        OrbitEventCategory::class,
        QueueEntryEntity::class,
        SyncErrorEntity::class,
        MetaEntry::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class OrbitDatabase : RoomDatabase() {
    abstract fun eventDao(): EventDao
    abstract fun taskDao(): TaskDao
    abstract fun journalDao(): JournalDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun eventCategoryDao(): EventCategoryDao
    abstract fun queueDao(): QueueDao
    abstract fun syncErrorDao(): SyncErrorDao
    abstract fun metaDao(): MetaDao

    /** Transactions Room (réentrantes) pour la logique pure (file, moteur de sync). */
    val transactionRunner: TransactionRunner = object : TransactionRunner {
        override suspend fun <T> inTransaction(block: suspend () -> T): T = withTransaction { block() }
    }

    companion object {
        fun build(context: Context): OrbitDatabase =
            Room.databaseBuilder(context.applicationContext, OrbitDatabase::class.java, "orbit.db")
                .build()
    }
}
