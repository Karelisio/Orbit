/**
 * Logique pure de la sync avec le Worker (aucun accès réseau ni stockage ici,
 * testée par scripts/smoke-test.ts) : copie serveur, file d'écritures et vue
 * affichée = copie serveur + écritures encore en file par-dessus.
 */

export const SYNC_TABLES = [
  "orbit_events",
  "orbit_tasks",
  "orbit_journal_entries",
  "orbit_expenses",
  "orbit_event_categories",
] as const;
export type SyncTable = (typeof SYNC_TABLES)[number];

export type SyncRow = Record<string, unknown> & { id: string };

/** Une écriture en attente : ligne complète (création) ou partielle (modification), toujours avec id et updated_at. */
export interface QueuedChange {
  qid: string;
  table: SyncTable;
  row: SyncRow & { updated_at: string };
}

export type ServerCopy = Record<SyncTable, Record<string, SyncRow>>;

export function emptyServerCopy(): ServerCopy {
  return Object.fromEntries(SYNC_TABLES.map((t) => [t, {}])) as ServerCopy;
}

export function isSyncTable(value: unknown): value is SyncTable {
  return typeof value === "string" && (SYNC_TABLES as readonly string[]).includes(value);
}

/**
 * Applique des lignes reçues du serveur (pull ou conflits) à la copie
 * serveur : une ligne supprimée (deleted_at) en sort, les autres la
 * remplacent. Renvoie une nouvelle copie (l'ancienne n'est pas modifiée).
 */
export function applyServerRows(copy: ServerCopy, rows: Partial<Record<string, unknown[]>>): ServerCopy {
  const next = { ...copy };
  for (const [table, list] of Object.entries(rows)) {
    if (!isSyncTable(table) || !Array.isArray(list) || list.length === 0) continue;
    const tableCopy = { ...next[table] };
    for (const raw of list) {
      const row = raw as SyncRow;
      if (!row || typeof row.id !== "string") continue;
      if (row.deleted_at) delete tableCopy[row.id];
      else tableCopy[row.id] = row;
    }
    next[table] = tableCopy;
  }
  return next;
}

/** Lignes affichées d'une table : copie serveur, puis écritures en file appliquées dans l'ordre (fusion des champs). */
export function buildView(copy: ServerCopy, queue: readonly QueuedChange[], table: SyncTable): SyncRow[] {
  const rows = new Map<string, SyncRow>(Object.entries(copy[table] ?? {}));
  for (const change of queue) {
    if (change.table !== table) continue;
    const merged = { ...(rows.get(change.row.id) ?? {}), ...change.row } as SyncRow;
    if (merged.deleted_at) rows.delete(change.row.id);
    else rows.set(change.row.id, merged);
  }
  return [...rows.values()];
}
