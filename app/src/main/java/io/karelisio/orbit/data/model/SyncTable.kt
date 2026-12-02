package io.karelisio.orbit.data.model

/** Tables synchronisées avec le Worker (noms identiques côté serveur : `worker/src/sync.ts`). */
enum class SyncTable(val wire: String) {
    EVENTS("orbit_events"),
    TASKS("orbit_tasks"),
    JOURNAL("orbit_journal_entries"),
    EXPENSES("orbit_expenses"),
    EVENT_CATEGORIES("orbit_event_categories");

    companion object {
        fun fromWire(value: String?): SyncTable? = entries.firstOrNull { it.wire == value }
    }
}

/** Clé d'une ligne dans la file / la base. */
data class RowKey(val table: SyncTable, val id: String)

/** Rôle du membre dans l'espace (Worker : 'owner' = titulaire, 'partner' = partenaire). */
enum class Role(val wire: String) {
    OWNER("owner"),
    PARTNER("partner");

    companion object {
        fun fromWire(value: String?): Role? = entries.firstOrNull { it.wire == value }
    }
}
