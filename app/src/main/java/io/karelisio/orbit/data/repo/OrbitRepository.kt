package io.karelisio.orbit.data.repo

import io.karelisio.orbit.data.api.ApiClient
import io.karelisio.orbit.data.api.ApiException
import io.karelisio.orbit.data.api.PairCode
import io.karelisio.orbit.data.api.SpaceInfo
import io.karelisio.orbit.data.db.OrbitDatabase
import io.karelisio.orbit.data.model.OrbitEvent
import io.karelisio.orbit.data.model.OrbitEventCategory
import io.karelisio.orbit.data.model.OrbitExpense
import io.karelisio.orbit.data.model.OrbitJournalEntry
import io.karelisio.orbit.data.model.OrbitJson
import io.karelisio.orbit.data.model.OrbitTask
import io.karelisio.orbit.data.model.RefusedException
import io.karelisio.orbit.data.model.SyncTable
import io.karelisio.orbit.data.model.isoTimestamp
import io.karelisio.orbit.data.prefs.Session
import io.karelisio.orbit.data.prefs.SessionStore
import io.karelisio.orbit.data.sync.SyncQueue
import io.karelisio.orbit.logic.EventRecurrence
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** Champs saisis d'un événement (création ou modification). */
data class EventDraft(
    val title: String,
    val description: String? = null,
    val location: String? = null,
    val category: String = "Autre",
    val color: String? = null,
    /** Début ISO UTC (`isoTimestamp`). */
    val startsAt: String,
    val endsAt: String? = null,
    val allDay: Boolean = false,
    val reminderMinutesBefore: List<Int> = emptyList(),
    val assignedTo: String? = null,
    val recurrence: EventRecurrence = EventRecurrence.NONE
)

/** Champs saisis d'une dépense. */
data class ExpenseDraft(
    val description: String,
    val amount: Double,
    val category: String,
    val paidBy: String,
    /** « aaaa-mm-jj ». */
    val spentAt: String
)

/**
 * Seul point d'écriture des données : chaque modification met à jour Room ET
 * la file de sync dans une même transaction, puis demande une sync en
 * arrière-plan. Les lectures (Flow) ne touchent que Room — affichage
 * immédiat, hors ligne compris. Les lignes partent complètes (le Worker
 * ignore les colonnes qu'il pose lui-même : auteur, couple_id).
 *
 * Règles reprises des hooks de l’appli web (src/hooks) et de CoupleContext.tsx.
 */
class OrbitRepository(
    private val db: OrbitDatabase,
    private val queue: SyncQueue,
    private val session: () -> Session?,
    private val sessionStore: SessionStore,
    private val api: () -> ApiClient,
    private val onSpace: (SpaceInfo) -> Unit,
    private val flushSync: suspend () -> Unit,
    private val requestSync: () -> Unit
) {
    // --- Lectures ---------------------------------------------------------

    val events: Flow<List<OrbitEvent>> = db.eventDao().observeLive()
    val tasks: Flow<List<OrbitTask>> = db.taskDao().observeLive()
    val expenses: Flow<List<OrbitExpense>> = db.expenseDao().observeLive()
    val journal: Flow<List<OrbitJournalEntry>> = db.journalDao().observeLive()
    val eventCategories: Flow<List<OrbitEventCategory>> = db.eventCategoryDao().observeLive()

    // --- Événements -------------------------------------------------------

    suspend fun createEvent(draft: EventDraft): OrbitEvent {
        val me = requireSession()
        val now = isoTimestamp()
        val event = OrbitEvent(
            id = newId(),
            coupleId = me.householdId,
            title = requireText(draft.title, EMPTY_TITLE),
            description = draft.description.blankToNull(),
            location = draft.location.blankToNull(),
            category = draft.category,
            color = draft.color,
            startsAt = draft.startsAt,
            endsAt = draft.endsAt,
            allDay = draft.allDay,
            reminderMinutesBefore = draft.reminderMinutesBefore.distinct().sorted(),
            assignedTo = draft.assignedTo,
            recurrence = draft.recurrence.wire,
            createdBy = me.memberId,
            createdAt = now,
            updatedAt = now
        )
        write { saveEvent(event) }
        return event
    }

    suspend fun updateEvent(id: String, draft: EventDraft) {
        val title = requireText(draft.title, EMPTY_TITLE)
        write {
            val event = db.eventDao().get(id)?.takeIf { it.deletedAt == null } ?: return@write
            saveEvent(
                event.copy(
                    title = title,
                    description = draft.description.blankToNull(),
                    location = draft.location.blankToNull(),
                    category = draft.category,
                    color = draft.color,
                    startsAt = draft.startsAt,
                    endsAt = draft.endsAt,
                    allDay = draft.allDay,
                    reminderMinutesBefore = draft.reminderMinutesBefore.distinct().sorted(),
                    assignedTo = draft.assignedTo,
                    recurrence = draft.recurrence.wire,
                    updatedAt = isoTimestamp()
                )
            )
        }
    }

    suspend fun deleteEvent(id: String) {
        write {
            val event = db.eventDao().get(id)?.takeIf { it.deletedAt == null } ?: return@write
            val now = isoTimestamp()
            saveEvent(event.copy(deletedAt = now, updatedAt = now))
        }
    }

    // --- Tâches -----------------------------------------------------------

    suspend fun createTask(draft: TaskDraft): OrbitTask {
        val me = requireSession()
        val now = isoTimestamp()
        val task = OrbitTask(
            id = newId(),
            coupleId = me.householdId,
            title = requireText(draft.title, EMPTY_TITLE),
            notes = draft.notes.blankToNull(),
            assignedTo = draft.assignedTo,
            dueDate = draft.dueDate,
            recurrence = draft.recurrence.wire,
            recurrenceInterval = draft.recurrenceInterval.coerceIn(1, MAX_INTERVAL),
            recurrenceDay = null,
            done = false,
            doneAt = null,
            createdBy = me.memberId,
            createdAt = now,
            updatedAt = now
        )
        write { saveTask(task) }
        return task
    }

    suspend fun updateTask(id: String, draft: TaskDraft) {
        val clean = draft.copy(
            title = requireText(draft.title, EMPTY_TITLE),
            recurrenceInterval = draft.recurrenceInterval.coerceIn(1, MAX_INTERVAL)
        )
        write {
            val task = db.taskDao().get(id)?.takeIf { it.deletedAt == null } ?: return@write
            saveTask(editedTask(task, clean, isoTimestamp()))
        }
    }

    /** Cocher / décocher ; une tâche récurrente avance à sa prochaine échéance ([toggledTask]). */
    suspend fun toggleTask(id: String) {
        write {
            val task = db.taskDao().get(id)?.takeIf { it.deletedAt == null } ?: return@write
            saveTask(toggledTask(task, isoTimestamp(), LocalDate.now()))
        }
    }

    suspend fun deleteTask(id: String) {
        write {
            val task = db.taskDao().get(id)?.takeIf { it.deletedAt == null } ?: return@write
            val now = isoTimestamp()
            saveTask(task.copy(deletedAt = now, updatedAt = now))
        }
    }

    // --- Dépenses ---------------------------------------------------------

    suspend fun createExpense(draft: ExpenseDraft): OrbitExpense {
        val me = requireSession()
        val now = isoTimestamp()
        val expense = OrbitExpense(
            id = newId(),
            coupleId = me.householdId,
            description = requireText(draft.description, EMPTY_DESCRIPTION),
            amount = requireAmount(draft.amount),
            category = draft.category,
            paidBy = draft.paidBy,
            spentAt = draft.spentAt,
            createdBy = me.memberId,
            createdAt = now,
            updatedAt = now
        )
        write { saveExpense(expense) }
        return expense
    }

    suspend fun updateExpense(id: String, draft: ExpenseDraft) {
        val description = requireText(draft.description, EMPTY_DESCRIPTION)
        val amount = requireAmount(draft.amount)
        write {
            val expense = db.expenseDao().get(id)?.takeIf { it.deletedAt == null } ?: return@write
            saveExpense(
                expense.copy(
                    description = description,
                    amount = amount,
                    category = draft.category,
                    paidBy = draft.paidBy,
                    spentAt = draft.spentAt,
                    updatedAt = isoTimestamp()
                )
            )
        }
    }

    suspend fun deleteExpense(id: String) {
        write {
            val expense = db.expenseDao().get(id)?.takeIf { it.deletedAt == null } ?: return@write
            val now = isoTimestamp()
            saveExpense(expense.copy(deletedAt = now, updatedAt = now))
        }
    }

    // --- Journal ----------------------------------------------------------

    suspend fun addJournalEntry(content: String): OrbitJournalEntry {
        val me = requireSession()
        val now = isoTimestamp()
        val entry = OrbitJournalEntry(
            id = newId(),
            coupleId = me.householdId,
            authorId = me.memberId,
            content = requireText(content, EMPTY_NOTE),
            createdAt = now,
            updatedAt = now
        )
        write { saveJournal(entry) }
        return entry
    }

    suspend fun updateJournalEntry(id: String, content: String) {
        val me = requireSession()
        val text = requireText(content, EMPTY_NOTE)
        write {
            val entry = db.journalDao().get(id)?.takeIf { it.deletedAt == null } ?: return@write
            if (!canEditJournalEntry(entry, me.memberId)) throw RefusedException(NOT_AUTHOR)
            saveJournal(entry.copy(content = text, updatedAt = isoTimestamp()))
        }
    }

    suspend fun deleteJournalEntry(id: String) {
        val me = requireSession()
        write {
            val entry = db.journalDao().get(id)?.takeIf { it.deletedAt == null } ?: return@write
            if (!canEditJournalEntry(entry, me.memberId)) throw RefusedException(NOT_AUTHOR)
            val now = isoTimestamp()
            saveJournal(entry.copy(deletedAt = now, updatedAt = now))
        }
    }

    // --- Catégories d'événements -----------------------------------------

    /** Nouvelle catégorie ; refusée si le nom existe déjà (casse ignorée). */
    suspend fun addEventCategory(name: String, color: String): OrbitEventCategory {
        val me = requireSession()
        val cleanName = requireText(name, EMPTY_CATEGORY)
        return write {
            if (isDuplicateCategoryName(cleanName, db.eventCategoryDao().live())) {
                throw RefusedException(DUPLICATE_CATEGORY)
            }
            val now = isoTimestamp()
            OrbitEventCategory(
                id = newId(),
                coupleId = me.householdId,
                name = cleanName,
                color = color,
                createdAt = now,
                updatedAt = now
            ).also { saveCategory(it) }
        }
    }

    // --- Espace -----------------------------------------------------------

    /** Relit l'espace (`GET /me`). */
    suspend fun refreshSpace(): SpaceInfo = api().me().also(onSpace)

    suspend fun renameSpace(name: String): SpaceInfo {
        val clean = requireText(name, EMPTY_SPACE_NAME)
        return api().renameSpace(clean).also(onSpace)
    }

    /** « Ensemble depuis » (« aaaa-mm-jj », null = effacée). */
    suspend fun setTogetherSince(date: String?): SpaceInfo = api().setTogetherSince(date).also(onSpace)

    /** Code à 6 chiffres (10 min) : pour le/la partenaire (titulaire), ou un autre téléphone à soi ([forMe]). */
    suspend fun pairingCode(forMe: Boolean): PairCode = api().pairCode(forMe)

    /**
     * Quitter l'espace (partenaire) ou le supprimer (titulaire ; jamais Wenn) :
     * la file part d'abord (10 s max), puis `POST /leave`. Refus ou hors ligne :
     * rien n'est effacé (l'erreur remonte) ; 401 = déjà fait ailleurs, on efface.
     */
    suspend fun leave() {
        if (session() == null) return
        withTimeoutOrNull(LEAVE_FLUSH_MS) { flushSync() }
        try {
            api().leave()
        } catch (e: ApiException) {
            if (e.status != 401) throw e
        }
        sessionStore.wipeLocal()
    }

    /**
     * Délie ce téléphone : la file part d'abord (10 s max), le Worker oublie
     * son jeton (best-effort 5 s), puis tout l'espace local est effacé.
     */
    suspend fun unlinkThisPhone() {
        if (session() != null) {
            withTimeoutOrNull(LEAVE_FLUSH_MS) { flushSync() }
            withTimeoutOrNull(UNLINK_DELETE_MS) {
                try {
                    api().deleteDevice()
                } catch (_: ApiException) {
                    // Hors ligne ou appareil déjà retiré : nettoyage local quand même.
                }
            }
        }
        sessionStore.wipeLocal()
    }

    // --- Interne ----------------------------------------------------------

    /** Écriture locale + mise en file dans une transaction, puis sync en arrière-plan. */
    private suspend fun <T> write(block: suspend () -> T): T {
        val result = db.transactionRunner.inTransaction(block)
        requestSync()
        return result
    }

    private suspend fun saveEvent(row: OrbitEvent) {
        db.eventDao().upsert(listOf(row))
        queue.enqueue(SyncTable.EVENTS, toJson(row, OrbitEvent.serializer()))
    }

    private suspend fun saveTask(row: OrbitTask) {
        db.taskDao().upsert(listOf(row))
        queue.enqueue(SyncTable.TASKS, toJson(row, OrbitTask.serializer()))
    }

    private suspend fun saveExpense(row: OrbitExpense) {
        db.expenseDao().upsert(listOf(row))
        queue.enqueue(SyncTable.EXPENSES, toJson(row, OrbitExpense.serializer()))
    }

    private suspend fun saveJournal(row: OrbitJournalEntry) {
        db.journalDao().upsert(listOf(row))
        queue.enqueue(SyncTable.JOURNAL, toJson(row, OrbitJournalEntry.serializer()))
    }

    private suspend fun saveCategory(row: OrbitEventCategory) {
        db.eventCategoryDao().upsert(listOf(row))
        queue.enqueue(SyncTable.EVENT_CATEGORIES, toJson(row, OrbitEventCategory.serializer()))
    }

    private fun requireSession(): Session = session() ?: throw RefusedException(NOT_PAIRED)

    private fun <T> toJson(value: T, serializer: KSerializer<T>): JsonObject =
        OrbitJson.encodeToJsonElement(serializer, value).jsonObject

    private companion object {
        const val LEAVE_FLUSH_MS = 10_000L
        const val UNLINK_DELETE_MS = 5_000L
        const val MAX_INTERVAL = 365
        const val MAX_AMOUNT = 10_000_000.0
        const val NOT_PAIRED = "Ce téléphone n’est relié à aucun espace."
        const val EMPTY_TITLE = "Le titre ne peut pas être vide."
        const val EMPTY_DESCRIPTION = "La description ne peut pas être vide."
        const val EMPTY_NOTE = "La note est vide."
        const val EMPTY_CATEGORY = "Le nom de la catégorie ne peut pas être vide."
        const val EMPTY_SPACE_NAME = "Le nom ne peut pas être vide."
        const val DUPLICATE_CATEGORY = "Cette catégorie existe déjà."
        const val NOT_AUTHOR = "Seul·e l’auteur·ice peut modifier cette note."
        const val INVALID_AMOUNT = "Montant invalide."

        fun newId(): String = UUID.randomUUID().toString()

        fun requireText(value: String, message: String): String =
            value.trim().ifEmpty { throw RefusedException(message) }

        fun requireAmount(amount: Double): Double {
            if (!amount.isFinite() || amount <= 0 || amount > MAX_AMOUNT) throw RefusedException(INVALID_AMOUNT)
            return Math.round(amount * 100) / 100.0
        }

        fun String?.blankToNull(): String? = this?.trim()?.takeIf { it.isNotEmpty() }
    }
}
