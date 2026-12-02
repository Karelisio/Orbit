// Logique pure de la sync (aucun accès D1 ici, testée par test/sync.test.ts) :
// validation/normalisation d'une écriture envoyée par un appareil, règles
// d'accès (espace, champs figés, auteur du journal) et arbitrage
// last-write-wins. Les deux membres (titulaire et partenaire) écrivent tout,
// sauf une note du journal, que seul·e son auteur·ice modifie ou supprime.

export type Table = 'orbit_events' | 'orbit_tasks' | 'orbit_journal_entries' | 'orbit_expenses' | 'orbit_event_categories';
export const TABLES: readonly Table[] = [
  'orbit_events',
  'orbit_tasks',
  'orbit_journal_entries',
  'orbit_expenses',
  'orbit_event_categories',
];

export type Role = 'owner' | 'partner';

type ColumnKind =
  | 'id'
  | 'nullableId'
  | 'title'
  | 'shortText'
  | 'nullableShortText'
  | 'longText'
  | 'nullableLongText'
  | 'color'
  | 'nullableColor'
  | 'date'
  | 'nullableDate'
  | 'iso'
  | 'nullableIso'
  | 'bool'
  | 'minutesArray'
  | 'eventRecurrence'
  | 'taskRecurrence'
  | 'interval'
  | 'nullableMonthDay'
  | 'amount';

// Colonnes qu'un appareil peut envoyer (id, auteur et created_by sont posés ici).
const SPECS: Record<Table, Record<string, ColumnKind>> = {
  orbit_events: {
    title: 'title',
    description: 'nullableLongText',
    location: 'nullableShortText',
    category: 'shortText',
    color: 'nullableColor',
    starts_at: 'iso',
    ends_at: 'nullableIso',
    all_day: 'bool',
    reminder_minutes_before: 'minutesArray',
    assigned_to: 'nullableId',
    recurrence: 'eventRecurrence',
    created_at: 'iso',
    updated_at: 'iso',
    deleted_at: 'nullableIso',
  },
  orbit_tasks: {
    title: 'title',
    notes: 'nullableLongText',
    assigned_to: 'nullableId',
    due_date: 'nullableDate',
    recurrence: 'taskRecurrence',
    recurrence_interval: 'interval',
    recurrence_day: 'nullableMonthDay',
    done: 'bool',
    done_at: 'nullableIso',
    created_at: 'iso',
    updated_at: 'iso',
    deleted_at: 'nullableIso',
  },
  orbit_journal_entries: {
    content: 'longText',
    created_at: 'iso',
    updated_at: 'iso',
    deleted_at: 'nullableIso',
  },
  orbit_expenses: {
    description: 'title',
    amount: 'amount',
    category: 'shortText',
    paid_by: 'id',
    spent_at: 'date',
    created_at: 'iso',
    updated_at: 'iso',
    deleted_at: 'nullableIso',
  },
  orbit_event_categories: {
    name: 'shortText',
    color: 'color',
    created_at: 'iso',
    updated_at: 'iso',
    deleted_at: 'nullableIso',
  },
};

// Colonnes stockées (hors household_id et rev, ajoutés à part).
export const COLUMNS: Record<Table, string[]> = {
  orbit_events: [
    'id',
    'title',
    'description',
    'location',
    'category',
    'color',
    'starts_at',
    'ends_at',
    'all_day',
    'reminder_minutes_before',
    'assigned_to',
    'recurrence',
    'created_by',
    'created_at',
    'updated_at',
    'deleted_at',
  ],
  orbit_tasks: [
    'id',
    'title',
    'notes',
    'assigned_to',
    'due_date',
    'recurrence',
    'recurrence_interval',
    'recurrence_day',
    'done',
    'done_at',
    'created_by',
    'created_at',
    'updated_at',
    'deleted_at',
  ],
  orbit_journal_entries: ['id', 'author_id', 'content', 'created_at', 'updated_at', 'deleted_at'],
  orbit_expenses: ['id', 'description', 'amount', 'category', 'paid_by', 'spent_at', 'created_by', 'created_at', 'updated_at', 'deleted_at'],
  orbit_event_categories: ['id', 'name', 'color', 'created_at', 'updated_at', 'deleted_at'],
};

const DEFAULTS: Record<Table, Record<string, unknown>> = {
  orbit_events: {
    description: null,
    location: null,
    category: 'Autre',
    color: null,
    ends_at: null,
    all_day: 0,
    reminder_minutes_before: '[]',
    assigned_to: null,
    recurrence: 'none',
    deleted_at: null,
  },
  orbit_tasks: {
    notes: null,
    assigned_to: null,
    due_date: null,
    recurrence: 'none',
    recurrence_interval: 1,
    recurrence_day: null,
    done: 0,
    done_at: null,
    deleted_at: null,
  },
  orbit_journal_entries: { deleted_at: null },
  orbit_expenses: { category: 'autre', deleted_at: null },
  orbit_event_categories: { deleted_at: null },
};

// Colonnes obligatoires d'une ligne complète (après fusion).
const REQUIRED: Record<Table, string[]> = {
  orbit_events: ['title', 'starts_at'],
  orbit_tasks: ['title'],
  orbit_journal_entries: ['content'],
  orbit_expenses: ['description', 'amount', 'paid_by', 'spent_at'],
  orbit_event_categories: ['name', 'color'],
};

// Colonnes qu'une mise à jour ne peut jamais changer (reprises de la ligne existante).
const FROZEN: Record<Table, string[]> = {
  orbit_events: ['created_by', 'created_at'],
  orbit_tasks: ['created_by', 'created_at'],
  orbit_journal_entries: ['author_id', 'created_at'],
  orbit_expenses: ['created_by', 'created_at'],
  orbit_event_categories: ['created_at'],
};

// Colonne d'auteur posée par le serveur à la création.
const AUTHOR_COLUMN: Partial<Record<Table, string>> = {
  orbit_events: 'created_by',
  orbit_tasks: 'created_by',
  orbit_journal_entries: 'author_id',
  orbit_expenses: 'created_by',
};

export const BOOL_COLUMNS = new Set(['all_day', 'done']);
export const JSON_COLUMNS = new Set(['reminder_minutes_before']);

const MAX_TITLE = 200;
const MAX_SHORT_TEXT = 200;
const MAX_LONG_TEXT = 10000;
const MAX_REMINDERS = 20;

export type DbRow = Record<string, unknown> & { id: string; household_id: string; updated_at: string };

export interface Change {
  table: string;
  row: unknown;
}

export type ChangeResult = 'ok' | 'stale' | 'rejected';

export interface SyncCtx {
  householdId: string;
  memberId: string;
  role: Role;
  // Heure serveur (ISO) : un updated_at dans le futur (horloge du téléphone en
  // avance) y est ramené, sinon cette ligne gagnerait tous les conflits.
  now: string;
}

export type Plan =
  | { result: 'ok'; table: Table; row: DbRow }
  | { result: Exclude<ChangeResult, 'ok'>; table: Table | null; id: string | null; reason: string };

export function isTable(value: unknown): value is Table {
  return typeof value === 'string' && (TABLES as readonly string[]).includes(value);
}

export function isValidDate(value: unknown): value is string {
  if (typeof value !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(value)) return false;
  const [y, m, d] = value.split('-').map(Number);
  const date = new Date(Date.UTC(y, m - 1, d));
  return date.getUTCFullYear() === y && date.getUTCMonth() === m - 1 && date.getUTCDate() === d;
}

function normalizeIso(value: unknown): string | null {
  if (typeof value !== 'string' || value.length > 40) return null;
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? null : date.toISOString();
}

function isId(value: unknown): value is string {
  return typeof value === 'string' && /^[A-Za-z0-9_:-]{1,64}$/.test(value);
}

function text(value: unknown, max: number, nullable: boolean): unknown {
  if (value === null) return nullable ? null : undefined;
  if (typeof value !== 'string' || value.length > max) return undefined;
  if (!nullable && value.trim().length === 0) return undefined;
  return value;
}

// undefined = valeur invalide.
function coerce(kind: ColumnKind, value: unknown): unknown {
  switch (kind) {
    case 'id':
      return isId(value) ? value : undefined;
    case 'nullableId':
      return value === null ? null : isId(value) ? value : undefined;
    case 'title':
      return text(value, MAX_TITLE, false);
    case 'shortText':
      return text(value, MAX_SHORT_TEXT, false);
    case 'nullableShortText':
      return text(value, MAX_SHORT_TEXT, true);
    case 'longText':
      return text(value, MAX_LONG_TEXT, false);
    case 'nullableLongText':
      return text(value, MAX_LONG_TEXT, true);
    case 'color':
      return typeof value === 'string' && /^#[0-9a-fA-F]{6}$/.test(value) ? value : undefined;
    case 'nullableColor':
      return value === null ? null : coerce('color', value);
    case 'date':
      return isValidDate(value) ? value : undefined;
    case 'nullableDate':
      return value === null ? null : isValidDate(value) ? value : undefined;
    case 'iso':
      return normalizeIso(value) ?? undefined;
    case 'nullableIso':
      return value === null ? null : (normalizeIso(value) ?? undefined);
    case 'bool':
      return typeof value === 'boolean' ? (value ? 1 : 0) : undefined;
    case 'minutesArray':
      if (
        !Array.isArray(value) ||
        value.length > MAX_REMINDERS ||
        !value.every((v) => typeof v === 'number' && Number.isInteger(v) && v >= 0 && v <= 60 * 24 * 60)
      ) {
        return undefined;
      }
      return JSON.stringify(value);
    case 'eventRecurrence':
      return value === 'none' || value === 'yearly' ? value : undefined;
    case 'taskRecurrence':
      return value === 'none' || value === 'daily' || value === 'weekly' || value === 'monthly' ? value : undefined;
    case 'interval':
      return typeof value === 'number' && Number.isInteger(value) && value >= 1 && value <= 365 ? value : undefined;
    case 'nullableMonthDay':
      if (value === null) return null;
      return typeof value === 'number' && Number.isInteger(value) && value >= 1 && value <= 31 ? value : undefined;
    case 'amount':
      if (typeof value !== 'number' || !Number.isFinite(value) || value <= 0 || value > 10_000_000) return undefined;
      return Math.round(value * 100) / 100;
  }
}

/** Id de la ligne visée (null si la demande est illisible). */
export function rowKey(change: Change): string | null {
  if (!isTable(change?.table) || !change.row || typeof change.row !== 'object') return null;
  const id = (change.row as Record<string, unknown>).id;
  return isId(id) ? id : null;
}

function reject(table: Table | null, id: string | null, reason: string, result: Exclude<ChangeResult, 'ok'> = 'rejected'): Plan {
  return { result, table, id, reason };
}

/**
 * Décide du sort d'une écriture. `existing` : ligne actuelle (en base, ou déjà
 * modifiée plus haut dans le même lot), null si absente. Une écriture peut ne
 * porter que certains champs : les autres sont repris de la ligne existante.
 * L'écriture réelle reste conditionnée en SQL (updated_at) : deux lots
 * concurrents ne peuvent pas faire gagner le plus ancien.
 */
export function planChange(change: Change, existing: DbRow | null, ctx: SyncCtx): Plan {
  if (!isTable(change?.table)) return reject(null, null, 'table inconnue');
  const table = change.table;
  if (!change.row || typeof change.row !== 'object') return reject(table, null, 'ligne invalide');
  const incoming = change.row as Record<string, unknown>;
  const id = rowKey(change);
  if (!id) return reject(table, null, 'id invalide');

  if (existing && existing.household_id !== ctx.householdId) return reject(table, id, 'ligne d’un autre espace');

  const sanitized: Record<string, unknown> = {};
  for (const [column, kind] of Object.entries(SPECS[table])) {
    if (!(column in incoming) || incoming[column] === undefined) continue;
    const value = coerce(kind, incoming[column]);
    if (value === undefined) return reject(table, id, `colonne ${column} invalide`);
    sanitized[column] = value;
  }
  if (!sanitized.updated_at) return reject(table, id, 'updated_at manquant');
  if ((sanitized.updated_at as string) > ctx.now) sanitized.updated_at = ctx.now;

  const merged: Record<string, unknown> = { ...DEFAULTS[table], ...(existing ?? {}), ...sanitized, id };
  const author = AUTHOR_COLUMN[table];
  if (existing) {
    for (const column of FROZEN[table]) merged[column] = existing[column];
  } else {
    if (!merged.created_at) merged.created_at = merged.updated_at;
    if (author) merged[author] = ctx.memberId;
  }
  merged.household_id = ctx.householdId;

  for (const column of REQUIRED[table]) {
    if (merged[column] === null || merged[column] === undefined) return reject(table, id, `colonne ${column} manquante`);
  }
  if (table === 'orbit_journal_entries' && existing && existing.author_id !== ctx.memberId) {
    return reject(table, id, 'seul·e l’auteur·ice modifie cette note');
  }

  if (existing && existing.updated_at > (merged.updated_at as string)) {
    return reject(table, id, 'version serveur plus récente', 'stale');
  }
  return { result: 'ok', table, row: merged as DbRow };
}

// INSERT ou mise à jour conditionnelle (last-write-wins atomique), avec la
// révision courante du compteur global (incrémenté en tête de lot).
export function upsertSql(table: Table): string {
  const cols = [...COLUMNS[table], 'household_id'];
  const updates = [...cols.filter((c) => c !== 'id'), 'rev'].map((c) => `${c} = excluded.${c}`).join(', ');
  return (
    `INSERT INTO ${table} (${cols.join(', ')}, rev) ` +
    `VALUES (${cols.map(() => '?').join(', ')}, (SELECT rev FROM sync_state WHERE id = 1)) ` +
    `ON CONFLICT(id) DO UPDATE SET ${updates} ` +
    `WHERE ${table}.updated_at <= excluded.updated_at AND ${table}.household_id = excluded.household_id`
  );
}

export function upsertValues(table: Table, row: DbRow): unknown[] {
  return [...COLUMNS[table], 'household_id'].map((c) => row[c] ?? null);
}

function parseJsonArray(value: unknown): unknown[] {
  try {
    const parsed: unknown = JSON.parse(typeof value === 'string' ? value : '[]');
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

// Ligne telle que l'app la manipule (mêmes champs que l'ancienne API Supabase :
// couple_id, booléens, tableaux), sans colonnes internes.
export function toApiRow(row: Record<string, unknown>): Record<string, unknown> {
  const out: Record<string, unknown> = {};
  for (const [key, value] of Object.entries(row)) {
    if (key === 'rev') continue;
    if (key === 'household_id') out.couple_id = value;
    else if (BOOL_COLUMNS.has(key)) out[key] = value === 1 || value === true;
    else if (JSON_COLUMNS.has(key)) out[key] = parseJsonArray(value);
    else out[key] = value;
  }
  return out;
}
