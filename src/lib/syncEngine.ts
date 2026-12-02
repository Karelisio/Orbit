import { api } from "./api";
import { showToast } from "./toast";
import {
  applyServerRows,
  buildView,
  emptyServerCopy,
  type QueuedChange,
  type ServerCopy,
  type SyncRow,
  type SyncTable,
} from "./syncState";

/**
 * Sync avec le Worker Orbit (un seul espace à la fois, module sans React) :
 * - copie serveur + curseur `rev` gardés en localStorage (lancement hors ligne) ;
 * - toute écriture passe par une file locale (elle aussi gardée), affichée
 *   tout de suite par-dessus la copie serveur, puis envoyée par POST /sync
 *   (lots de 200, une sync à la fois) ; sans réponse du serveur elle reste ;
 * - last-write-wins sur updated_at (heure de la saisie), arbitré par le Worker.
 * Déclencheurs (CoupleContext) : montage, `online`, retour au premier plan,
 * push FCM {type:"sync"}, et chaque nouvelle écriture.
 */

export const SYNC_PREFIX = "orbit-sync-";
export const QUEUE_PREFIX = "orbit-queue-";
const BATCH = 200;

export interface SpaceInfo {
  member_id: string;
  role: "owner" | "partner";
  couple: {
    id: string;
    name: string;
    together_since: string | null;
    created_at: string;
    owner_id: string | null;
    partner_id: string | null;
  };
}

interface SyncResponse {
  results: ("ok" | "stale" | "rejected")[];
  rows: Partial<Record<SyncTable, SyncRow[]>>;
  conflicts: Partial<Record<SyncTable, SyncRow[]>>;
  cursor: number;
  space: SpaceInfo;
}

interface Config {
  householdId: string;
  token: string;
  onSpace: (space: SpaceInfo) => void;
  onUnauthorized: () => void;
}

let config: Config | null = null;
let server: ServerCopy = emptyServerCopy();
let cursor = 0;
let queue: QueuedChange[] = [];
/** Vrai dès qu'une copie (locale ou serveur) existe : sinon l'écran attend la première sync. */
let ready = false;
let running = false;
let again = false;
let timer: ReturnType<typeof setTimeout> | undefined;
const views = new Map<SyncTable, SyncRow[]>();
const listeners = new Set<() => void>();

function read<T>(key: string): T | null {
  try {
    const raw = localStorage.getItem(key);
    return raw ? (JSON.parse(raw) as T) : null;
  } catch {
    return null;
  }
}

function write(key: string, value: unknown): void {
  try {
    localStorage.setItem(key, JSON.stringify(value));
  } catch {
    // stockage indisponible : la copie hors ligne ne sera pas à jour
  }
}

function emit(): void {
  views.clear();
  for (const listener of listeners) listener();
}

function saveServer(): void {
  if (config) write(`${SYNC_PREFIX}${config.householdId}`, { cursor, server });
}

function saveQueue(): void {
  if (config) write(`${QUEUE_PREFIX}${config.householdId}`, queue);
}

/** Démarre la sync d'un espace (ou ne fait rien si c'est déjà lui). */
export function configureSync(next: Config): void {
  if (config && config.householdId === next.householdId && config.token === next.token) {
    config = next;
    return;
  }
  config = next;
  const saved = read<{ cursor: number; server: ServerCopy }>(`${SYNC_PREFIX}${next.householdId}`);
  server = { ...emptyServerCopy(), ...(saved?.server ?? {}) };
  cursor = saved?.cursor ?? 0;
  ready = saved !== null;
  queue = read<QueuedChange[]>(`${QUEUE_PREFIX}${next.householdId}`) ?? [];
  emit();
}

export function stopSync(): void {
  config = null;
  server = emptyServerCopy();
  cursor = 0;
  queue = [];
  ready = false;
  clearTimeout(timer);
  emit();
}

export function subscribeSync(listener: () => void): () => void {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

export function isSyncReady(): boolean {
  return ready;
}

/** Lignes affichées d'une table (même référence tant que rien ne change, pour useSyncExternalStore). */
export function getRows(table: SyncTable): SyncRow[] {
  let view = views.get(table);
  if (!view) {
    view = buildView(server, queue, table);
    views.set(table, view);
  }
  return view;
}

export function pendingChangesCount(): number {
  return queue.length;
}

/**
 * Met une écriture en file (création : ligne complète ; modification :
 * champs changés ; suppression : { id, deleted_at }) et lance la sync.
 * updated_at = maintenant, posé ici.
 */
export function enqueueChange(table: SyncTable, row: SyncRow): void {
  if (!config) return;
  const now = new Date().toISOString();
  queue = [...queue, { qid: crypto.randomUUID(), table, row: { ...row, updated_at: now } }];
  saveQueue();
  emit();
  requestSync(0);
}

export function requestSync(delayMs = 300): void {
  clearTimeout(timer);
  timer = setTimeout(() => void syncNow(), delayMs);
}

export async function syncNow(): Promise<void> {
  if (!config) return;
  if (running) {
    again = true;
    return;
  }
  running = true;
  try {
    let more = true;
    while (more) {
      again = false;
      more = await syncOnce();
    }
  } finally {
    running = false;
  }
}

/** Un aller-retour : envoie au plus BATCH écritures et récupère ce qui a changé. Faux si on doit s'arrêter. */
async function syncOnce(): Promise<boolean> {
  const current = config;
  if (!current) return false;
  const batch = queue.slice(0, BATCH);
  const res = await api<SyncResponse>("POST", "/sync", {
    token: current.token,
    body: { since: cursor, changes: batch.map((c) => ({ table: c.table, row: c.row })) },
  });
  if (config !== current) return false;
  if (res.status === 401) {
    current.onUnauthorized();
    return false;
  }
  if (!res.data) return false;

  const data = res.data;
  server = applyServerRows(applyServerRows(server, data.rows ?? {}), data.conflicts ?? {});
  cursor = typeof data.cursor === "number" ? data.cursor : cursor;
  ready = true;
  // Toute écriture envoyée sort de la file dès que le serveur a répondu
  // (acceptée, plus ancienne qu'une autre, ou refusée).
  const sent = new Set(batch.map((c) => c.qid));
  queue = queue.filter((c) => !sent.has(c.qid));
  if (data.results?.some((r) => r === "rejected")) showToast("Une modification a été refusée par le serveur.");
  saveServer();
  saveQueue();
  emit();
  if (data.space) current.onSpace(data.space);
  return queue.length > 0 || again;
}
