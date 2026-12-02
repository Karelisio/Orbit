package io.karelisio.orbit.data.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Lignes telles que le Worker les renvoie (worker/src/sync.ts, toApiRow) :
// mêmes noms de colonnes (snake_case) en base Room et en JSON, `couple_id`
// (id de l'espace), booléens true/false, reminder_minutes_before en tableau.
// updated_at = last-write-wins (ISO UTC), deleted_at = suppression douce
// (null = vivante). Les lignes supprimées restent en base, les DAO les
// filtrent. Auteur (created_by / author_id) posé par le Worker à la création.

@Serializable
@Entity(tableName = "orbit_events")
data class OrbitEvent(
    @PrimaryKey val id: String,
    @SerialName("couple_id") @ColumnInfo(name = "couple_id") val coupleId: String = "",
    val title: String,
    val description: String? = null,
    val location: String? = null,
    @ColumnInfo(defaultValue = "Autre") val category: String = "Autre",
    val color: String? = null,
    @SerialName("starts_at") @ColumnInfo(name = "starts_at") val startsAt: String,
    @SerialName("ends_at") @ColumnInfo(name = "ends_at") val endsAt: String? = null,
    @SerialName("all_day") @ColumnInfo(name = "all_day") val allDay: Boolean = false,
    @SerialName("reminder_minutes_before") @ColumnInfo(name = "reminder_minutes_before")
    val reminderMinutesBefore: List<Int> = emptyList(),
    @SerialName("assigned_to") @ColumnInfo(name = "assigned_to") val assignedTo: String? = null,
    @ColumnInfo(defaultValue = "none") val recurrence: String = "none",
    @SerialName("created_by") @ColumnInfo(name = "created_by") val createdBy: String? = null,
    @SerialName("created_at") @ColumnInfo(name = "created_at") val createdAt: String,
    @SerialName("updated_at") @ColumnInfo(name = "updated_at") val updatedAt: String,
    @SerialName("deleted_at") @ColumnInfo(name = "deleted_at") val deletedAt: String? = null
)

@Serializable
@Entity(tableName = "orbit_tasks")
data class OrbitTask(
    @PrimaryKey val id: String,
    @SerialName("couple_id") @ColumnInfo(name = "couple_id") val coupleId: String = "",
    val title: String,
    val notes: String? = null,
    @SerialName("assigned_to") @ColumnInfo(name = "assigned_to") val assignedTo: String? = null,
    /** Échéance « aaaa-mm-jj » (date locale). */
    @SerialName("due_date") @ColumnInfo(name = "due_date") val dueDate: String? = null,
    @ColumnInfo(defaultValue = "none") val recurrence: String = "none",
    @SerialName("recurrence_interval") @ColumnInfo(name = "recurrence_interval", defaultValue = "1")
    val recurrenceInterval: Int = 1,
    /** Jour d'ancrage d'une tâche mensuelle (« le 31 »), voir logic/TaskRecurrence.kt. */
    @SerialName("recurrence_day") @ColumnInfo(name = "recurrence_day") val recurrenceDay: Int? = null,
    val done: Boolean = false,
    @SerialName("done_at") @ColumnInfo(name = "done_at") val doneAt: String? = null,
    @SerialName("created_by") @ColumnInfo(name = "created_by") val createdBy: String? = null,
    @SerialName("created_at") @ColumnInfo(name = "created_at") val createdAt: String,
    @SerialName("updated_at") @ColumnInfo(name = "updated_at") val updatedAt: String,
    @SerialName("deleted_at") @ColumnInfo(name = "deleted_at") val deletedAt: String? = null
)

@Serializable
@Entity(tableName = "orbit_journal_entries")
data class OrbitJournalEntry(
    @PrimaryKey val id: String,
    @SerialName("couple_id") @ColumnInfo(name = "couple_id") val coupleId: String = "",
    @SerialName("author_id") @ColumnInfo(name = "author_id") val authorId: String? = null,
    val content: String,
    @SerialName("created_at") @ColumnInfo(name = "created_at") val createdAt: String,
    @SerialName("updated_at") @ColumnInfo(name = "updated_at") val updatedAt: String,
    @SerialName("deleted_at") @ColumnInfo(name = "deleted_at") val deletedAt: String? = null
)

@Serializable
@Entity(tableName = "orbit_expenses")
data class OrbitExpense(
    @PrimaryKey val id: String,
    @SerialName("couple_id") @ColumnInfo(name = "couple_id") val coupleId: String = "",
    val description: String,
    val amount: Double,
    @ColumnInfo(defaultValue = "autre") val category: String = "autre",
    @SerialName("paid_by") @ColumnInfo(name = "paid_by") val paidBy: String,
    /** Date de la dépense « aaaa-mm-jj » (date locale). */
    @SerialName("spent_at") @ColumnInfo(name = "spent_at") val spentAt: String,
    @SerialName("created_by") @ColumnInfo(name = "created_by") val createdBy: String? = null,
    @SerialName("created_at") @ColumnInfo(name = "created_at") val createdAt: String,
    @SerialName("updated_at") @ColumnInfo(name = "updated_at") val updatedAt: String,
    @SerialName("deleted_at") @ColumnInfo(name = "deleted_at") val deletedAt: String? = null
)

@Serializable
@Entity(tableName = "orbit_event_categories")
data class OrbitEventCategory(
    @PrimaryKey val id: String,
    @SerialName("couple_id") @ColumnInfo(name = "couple_id") val coupleId: String = "",
    val name: String,
    /** « #rrggbb ». */
    val color: String,
    @SerialName("created_at") @ColumnInfo(name = "created_at") val createdAt: String,
    @SerialName("updated_at") @ColumnInfo(name = "updated_at") val updatedAt: String,
    @SerialName("deleted_at") @ColumnInfo(name = "deleted_at") val deletedAt: String? = null
)

/**
 * Entrée de la file de sync hors ligne. `seq` = ordre d'envoi : une nouvelle
 * version d'une ligne déjà en file la remplace sur place (même `seq`), jamais
 * en fin de file. `row_json` = ligne JSON complète. `version` = UUID neuf à
 * chaque mise en file.
 */
@Entity(
    tableName = "sync_queue",
    indices = [Index(value = ["table_name", "row_id"], unique = true)]
)
data class QueueEntryEntity(
    @PrimaryKey(autoGenerate = true) val seq: Long = 0,
    @ColumnInfo(name = "table_name") val tableName: String,
    @ColumnInfo(name = "row_id") val rowId: String,
    @ColumnInfo(name = "row_json") val rowJson: String,
    val version: String,
    @ColumnInfo(name = "enqueued_at") val enqueuedAt: String
)

/** Journal des écritures refusées par le Worker (20 dernières). */
@Entity(tableName = "sync_errors")
data class SyncErrorEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: String,
    @ColumnInfo(name = "table_name") val tableName: String,
    @ColumnInfo(name = "row_id") val rowId: String,
    val message: String
)

/** Petites valeurs clé/valeur (curseur de sync). */
@Entity(tableName = "sync_meta")
data class MetaEntry(
    @PrimaryKey val key: String,
    val value: String
)
