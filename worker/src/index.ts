import { isStaleToken, parseServiceAccount, sendFcmData } from './fcm';
import {
  isValidDate,
  planChange,
  rowKey,
  toApiRow,
  upsertSql,
  upsertValues,
  TABLES,
  type Change,
  type ChangeResult,
  type DbRow,
  type Plan,
  type Role,
  type SyncCtx,
  type Table,
} from './sync';

// Données personnelles : aucun contenu (titres, notes, montants, noms...) ne
// doit partir dans les logs. Les console.* ci-dessous n'écrivent que des
// routes, statuts, tables et codes d'erreur.

export interface Env {
  DB: D1Database;
  FCM_SERVICE_ACCOUNT?: string;
}

interface Device {
  id: string;
  member_id: string;
  household_id: string;
  role: Role;
}

const CODE_TTL_MS = 10 * 60 * 1000;
const PAIR_WINDOW_MS = 10 * 60 * 1000;
const PAIR_MAX_FAILURES = 10;
const MAX_CHANGES = 200;
const MAX_BODY_BYTES = 1_000_000;
const MAX_NAME = 60;

// Catégories semées pour chaque nouvel espace (mêmes que DEFAULT_EVENT_CATEGORIES de l'app).
const DEFAULT_CATEGORIES: { name: string; color: string }[] = [
  { name: 'Rendez-vous', color: '#6750a4' },
  { name: 'Anniversaire', color: '#b3261e' },
  { name: 'Sortie', color: '#386a20' },
  { name: 'Voyage', color: '#0061a4' },
  { name: 'Autre', color: '#79747e' },
];

// Origines des WebViews de l'app (Android https://localhost, iOS
// capacitor://localhost) et du serveur de dev. Les requêtes natives (sans
// Origin) ne sont pas concernées : seul le jeton protège.
const ALLOWED_ORIGINS = new Set(['https://localhost', 'capacitor://localhost', 'http://localhost', 'http://localhost:5173']);

class HttpError extends Error {
  constructor(
    public status: number,
    message: string,
  ) {
    super(message);
  }
}

function corsHeaders(req: Request): Record<string, string> {
  const origin = req.headers.get('Origin');
  if (!origin || !ALLOWED_ORIGINS.has(origin)) return { Vary: 'Origin' };
  return {
    'Access-Control-Allow-Origin': origin,
    'Access-Control-Allow-Methods': 'GET, POST, PUT, DELETE, OPTIONS',
    'Access-Control-Allow-Headers': 'Authorization, Content-Type',
    'Access-Control-Max-Age': '86400',
    Vary: 'Origin',
  };
}

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json', 'Cache-Control': 'no-store' },
  });
}

async function readJson(req: Request): Promise<Record<string, unknown>> {
  if (Number(req.headers.get('Content-Length') ?? 0) > MAX_BODY_BYTES) throw new HttpError(413, 'Requête trop grosse');
  try {
    const text = await req.text();
    if (text.length > MAX_BODY_BYTES) throw new HttpError(413, 'Requête trop grosse');
    const body: unknown = text ? JSON.parse(text) : {};
    return body && typeof body === 'object' ? (body as Record<string, unknown>) : {};
  } catch (err) {
    if (err instanceof HttpError) throw err;
    return {};
  }
}

async function sha256Hex(value: string): Promise<string> {
  const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(value));
  return [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, '0')).join('');
}

function randomToken(): string {
  const bytes = crypto.getRandomValues(new Uint8Array(32));
  let bin = '';
  for (const b of bytes) bin += String.fromCharCode(b);
  return btoa(bin).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

function randomCode(): string {
  const [n] = crypto.getRandomValues(new Uint32Array(1));
  return String(n % 1_000_000).padStart(6, '0');
}

function bearer(req: Request): string {
  const match = /^Bearer (\S+)$/.exec(req.headers.get('Authorization') ?? '');
  if (!match) throw new HttpError(401, 'Jeton manquant');
  return match[1];
}

async function authenticate(req: Request, env: Env): Promise<Device> {
  const token = bearer(req);
  const device = await env.DB.prepare(
    'SELECT d.id, d.member_id, d.household_id, m.role FROM devices d JOIN members m ON m.id = d.member_id WHERE d.token_hash = ?',
  )
    .bind(await sha256Hex(token))
    .first<Device>();
  if (!device) throw new HttpError(401, 'Appareil inconnu');
  return device;
}

function requireOwner(device: Device) {
  if (device.role !== 'owner') throw new HttpError(403, 'Réservé à la titulaire');
}

function cleanName(value: unknown): string | null {
  if (typeof value !== 'string') return null;
  const name = value.trim();
  return name.length > 0 && name.length <= MAX_NAME ? name : null;
}

// Nouvel appareil rattaché à un membre : renvoie le jeton (en clair une
// seule fois, seul son hash est stocké).
async function newDeviceStatement(env: Env, memberId: string, householdId: string, now: string) {
  const token = randomToken();
  const stmt = env.DB.prepare(
    'INSERT INTO devices (id, member_id, household_id, token_hash, created_at, last_seen_at) VALUES (?, ?, ?, ?, ?, ?)',
  ).bind(crypto.randomUUID(), memberId, householdId, await sha256Hex(token), now, now);
  return { token, stmt };
}

async function pairCreate(req: Request, env: Env): Promise<Response> {
  const body = await readJson(req);
  const name = cleanName(body.name) ?? 'Notre orbite';
  const now = new Date().toISOString();
  const householdId = crypto.randomUUID();
  const memberId = crypto.randomUUID();
  const device = await newDeviceStatement(env, memberId, householdId, now);
  await env.DB.batch([
    env.DB.prepare('INSERT INTO households (id, name, created_at, updated_at) VALUES (?, ?, ?, ?)').bind(householdId, name, now, now),
    env.DB.prepare("INSERT INTO members (id, household_id, role, created_at) VALUES (?, ?, 'owner', ?)").bind(memberId, householdId, now),
    device.stmt,
    env.DB.prepare('UPDATE sync_state SET rev = rev + 1 WHERE id = 1'),
    ...DEFAULT_CATEGORIES.map((cat) =>
      env.DB.prepare(
        'INSERT INTO orbit_event_categories (id, household_id, name, color, created_at, updated_at, rev) ' +
          'VALUES (?, ?, ?, ?, ?, ?, (SELECT rev FROM sync_state WHERE id = 1))',
      ).bind(crypto.randomUUID(), householdId, cat.name, cat.color, now, now),
    ),
  ]);
  return json({ token: device.token, member_id: memberId, household_id: householdId, role: 'owner' });
}

// Titulaire : code pour lier son/sa partenaire (par défaut) ; tout le monde :
// code pour un autre appareil à soi (for_me).
async function pairCode(req: Request, env: Env): Promise<Response> {
  const device = await authenticate(req, env);
  const body = await readJson(req);
  const forMe = body.for_me === true;
  if (!forMe) requireOwner(device);
  const memberId = forMe ? device.member_id : null;
  const expiresAt = Date.now() + CODE_TTL_MS;
  await env.DB.prepare('DELETE FROM pairing_codes WHERE expires_at < ?').bind(Date.now()).run();
  for (let attempt = 0; attempt < 5; attempt++) {
    const code = randomCode();
    try {
      await env.DB.prepare('INSERT INTO pairing_codes (code, household_id, member_id, expires_at) VALUES (?, ?, ?, ?)')
        .bind(code, device.household_id, memberId, expiresAt)
        .run();
      return json({ code, expires_at: expiresAt });
    } catch {
      // Code déjà pris (rarissime) : on en tire un autre.
    }
  }
  throw new HttpError(503, 'Impossible de générer un code, réessaie');
}

async function pairJoin(req: Request, env: Env): Promise<Response> {
  const ip = req.headers.get('CF-Connecting-IP') ?? 'inconnue';
  const nowMs = Date.now();
  await env.DB.prepare('DELETE FROM pair_attempts WHERE at < ?').bind(nowMs - PAIR_WINDOW_MS).run();
  const failures = await env.DB.prepare('SELECT COUNT(*) AS n FROM pair_attempts WHERE ip = ?').bind(ip).first<{ n: number }>();
  if ((failures?.n ?? 0) >= PAIR_MAX_FAILURES) throw new HttpError(429, 'Trop d’essais, réessaie dans 10 minutes');

  const body = await readJson(req);
  const code = typeof body.code === 'string' ? body.code.replace(/\s/g, '') : '';
  const row = /^\d{6}$/.test(code)
    ? await env.DB.prepare('SELECT household_id, member_id FROM pairing_codes WHERE code = ? AND expires_at > ?')
        .bind(code, nowMs)
        .first<{ household_id: string; member_id: string | null }>()
    : null;
  if (!row) {
    await env.DB.prepare('INSERT INTO pair_attempts (ip, at) VALUES (?, ?)').bind(ip, nowMs).run();
    throw new HttpError(404, 'Code invalide ou expiré');
  }

  const now = new Date().toISOString();
  let memberId = row.member_id;
  let role: Role;
  const statements: D1PreparedStatement[] = [env.DB.prepare('DELETE FROM pairing_codes WHERE code = ?').bind(code)];
  if (memberId) {
    const member = await env.DB.prepare('SELECT role FROM members WHERE id = ? AND household_id = ?')
      .bind(memberId, row.household_id)
      .first<{ role: Role }>();
    if (!member) throw new HttpError(404, 'Code invalide ou expiré');
    role = member.role;
  } else {
    // Code partenaire : un seul membre partenaire par espace, réutilisé (nouveau
    // téléphone, réinstallation) ou créé.
    role = 'partner';
    const partner = await env.DB.prepare("SELECT id FROM members WHERE household_id = ? AND role = 'partner'")
      .bind(row.household_id)
      .first<{ id: string }>();
    memberId = partner?.id ?? crypto.randomUUID();
    if (!partner) {
      statements.push(
        env.DB.prepare("INSERT INTO members (id, household_id, role, created_at) VALUES (?, ?, 'partner', ?)").bind(
          memberId,
          row.household_id,
          now,
        ),
      );
    }
  }
  const device = await newDeviceStatement(env, memberId, row.household_id, now);
  statements.push(device.stmt);
  await env.DB.batch(statements);
  return json({ token: device.token, member_id: memberId, household_id: row.household_id, role });
}

async function spaceInfo(env: Env, device: Device) {
  const [household, members] = await env.DB.batch<Record<string, unknown>>([
    env.DB.prepare('SELECT id, name, together_since, created_at FROM households WHERE id = ?').bind(device.household_id),
    env.DB.prepare('SELECT id, role FROM members WHERE household_id = ?').bind(device.household_id),
  ]);
  const h = household.results[0];
  if (!h) throw new HttpError(401, 'Espace supprimé');
  const owner = members.results.find((m) => m.role === 'owner');
  const partner = members.results.find((m) => m.role === 'partner');
  return {
    member_id: device.member_id,
    role: device.role,
    couple: {
      id: h.id,
      name: h.name,
      together_since: h.together_since ?? null,
      created_at: h.created_at,
      owner_id: owner?.id ?? null,
      partner_id: partner?.id ?? null,
    },
  };
}

async function getMe(req: Request, env: Env): Promise<Response> {
  return json(await spaceInfo(env, await authenticate(req, env)));
}

// Nom de l'espace et/ou date « ensemble depuis » (les deux membres).
async function putCouple(req: Request, env: Env, ctx: ExecutionContext): Promise<Response> {
  const device = await authenticate(req, env);
  const body = await readJson(req);
  const sets: string[] = [];
  const values: unknown[] = [];
  if ('name' in body) {
    const name = cleanName(body.name);
    if (!name) throw new HttpError(400, 'Nom invalide');
    sets.push('name = ?');
    values.push(name);
  }
  if ('together_since' in body) {
    const date = body.together_since;
    if (date !== null && !isValidDate(date)) throw new HttpError(400, 'Date invalide');
    sets.push('together_since = ?');
    values.push(date);
  }
  if (sets.length === 0) throw new HttpError(400, 'Rien à modifier');
  await env.DB.prepare(`UPDATE households SET ${sets.join(', ')}, updated_at = ? WHERE id = ?`)
    .bind(...values, new Date().toISOString(), device.household_id)
    .run();
  ctx.waitUntil(notifyHousehold(env, device).catch(logPushError));
  return json(await spaceInfo(env, device));
}

async function putFcm(req: Request, env: Env): Promise<Response> {
  const device = await authenticate(req, env);
  const body = await readJson(req);
  const token = body.fcm_token;
  if (typeof token !== 'string' || token.length === 0 || token.length > 4096) throw new HttpError(400, 'fcm_token invalide');
  // Un même jeton FCM ne vit que sur un appareil (réinstallation, nouvel
  // appairage) : sinon le téléphone recevrait les push en double.
  await env.DB.batch([
    env.DB.prepare('UPDATE devices SET fcm_token = NULL WHERE fcm_token = ? AND id != ?').bind(token, device.id),
    env.DB.prepare('UPDATE devices SET fcm_token = ?, last_seen_at = ? WHERE id = ?').bind(token, new Date().toISOString(), device.id),
  ]);
  return json({ ok: true });
}

async function deleteDevice(req: Request, env: Env): Promise<Response> {
  const device = await authenticate(req, env);
  await env.DB.prepare('DELETE FROM devices WHERE id = ?').bind(device.id).run();
  return json({ ok: true });
}

// Partenaire : se délie (ses appareils et son membre ; les données partagées
// restent). Titulaire : supprime tout l'espace Orbit (événements, tâches,
// budget, journal, catégories, appareils). Les données de Wenn sont ailleurs
// (autre Worker, autre base) et ne sont jamais touchées.
async function leave(req: Request, env: Env, ctx: ExecutionContext): Promise<Response> {
  const device = await authenticate(req, env);
  const hh = device.household_id;
  if (device.role === 'partner') {
    await env.DB.batch([
      env.DB.prepare('DELETE FROM devices WHERE member_id = ?').bind(device.member_id),
      env.DB.prepare('DELETE FROM pairing_codes WHERE member_id = ? OR (household_id = ? AND member_id IS NULL)').bind(
        device.member_id,
        hh,
      ),
      env.DB.prepare('DELETE FROM members WHERE id = ?').bind(device.member_id),
    ]);
    ctx.waitUntil(notifyHousehold(env, device).catch(logPushError));
    return json({ ok: true });
  }
  // Prévenir l'autre téléphone avant d'effacer ses jetons : il recevra un 401
  // à sa prochaine sync et videra sa copie locale.
  await notifyHousehold(env, device).catch(logPushError);
  await env.DB.batch(
    [...TABLES, 'pairing_codes', 'devices', 'members']
      .map((table) => env.DB.prepare(`DELETE FROM ${table} WHERE household_id = ?`).bind(hh))
      .concat(env.DB.prepare('DELETE FROM households WHERE id = ?').bind(hh)),
  );
  return json({ ok: true });
}

async function sync(req: Request, env: Env, ctx: ExecutionContext): Promise<Response> {
  const device = await authenticate(req, env);
  const body = await readJson(req);
  const since = typeof body.since === 'number' && Number.isInteger(body.since) && body.since >= 0 ? body.since : 0;
  const changes = Array.isArray(body.changes) ? (body.changes as Change[]) : [];
  if (changes.length > MAX_CHANGES) throw new HttpError(413, `Trop de modifications (max ${MAX_CHANGES})`);
  const hh = device.household_id;

  // --- Push : écritures du lot ---
  const syncCtx: SyncCtx = { householdId: hh, memberId: device.member_id, role: device.role, now: new Date().toISOString() };
  const keys = changes.map((c) => rowKey(c));
  const fetched = new Map<string, DbRow>();
  const lookups = changes.flatMap((c, i) => (keys[i] ? [env.DB.prepare(`SELECT * FROM ${c.table as Table} WHERE id = ?`).bind(keys[i])] : []));
  const hasNewCategory = changes.some((c) => c?.table === 'orbit_event_categories');
  const results0 = lookups.length > 0 ? await env.DB.batch<DbRow>(lookups) : [];
  for (const r of results0) {
    const row = r.results[0];
    if (row) fetched.set(row.id, row);
  }
  // Noms de catégories déjà pris (une catégorie par nom et par espace, même
  // si deux téléphones la créent hors ligne).
  const categoryNames = new Map<string, string>();
  if (hasNewCategory) {
    const live = await env.DB.prepare('SELECT id, name FROM orbit_event_categories WHERE household_id = ? AND deleted_at IS NULL')
      .bind(hh)
      .all<{ id: string; name: string }>();
    for (const c of live.results) categoryNames.set(c.name.toLowerCase(), c.id);
  }

  const results: ChangeResult[] = [];
  const reasons: (string | null)[] = [];
  const conflicts: { table: Table; id: string }[] = [];
  // Version courante de chaque ligne au fil du lot : deux écritures de la
  // même ligne (hors ligne) se cumulent au lieu de s'écraser.
  const planned = new Map<string, DbRow>();
  const plannedTable = new Map<string, Table>();
  changes.forEach((change, i) => {
    const key = keys[i];
    const existing = key ? (planned.get(key) ?? fetched.get(key) ?? null) : null;
    let plan: Plan = planChange(change, existing, syncCtx);
    if (plan.result === 'ok' && plan.table === 'orbit_event_categories' && !plan.row.deleted_at) {
      const owner = categoryNames.get(String(plan.row.name).toLowerCase());
      if (owner && owner !== plan.row.id) plan = { result: 'rejected', table: plan.table, id: plan.row.id, reason: 'catégorie déjà existante' };
      else categoryNames.set(String(plan.row.name).toLowerCase(), plan.row.id);
    }
    results.push(plan.result);
    reasons.push(plan.result === 'ok' ? null : plan.reason);
    if (plan.result !== 'ok') {
      if (plan.table && plan.id) conflicts.push({ table: plan.table, id: plan.id });
      console.warn('Sync : écriture refusée', { table: plan.table, result: plan.result });
      return;
    }
    planned.set(plan.row.id, plan.row);
    plannedTable.set(plan.row.id, plan.table);
  });
  const writes = [...planned.values()].map((row) => {
    const table = plannedTable.get(row.id) as Table;
    return env.DB.prepare(upsertSql(table)).bind(...upsertValues(table, row));
  });
  if (writes.length > 0) {
    await env.DB.batch([env.DB.prepare('UPDATE sync_state SET rev = rev + 1 WHERE id = 1'), ...writes]);
  }

  // --- Pull : tout ce qui a changé depuis `since` (curseur lu en premier :
  // une ligne écrite pendant la lecture repartira au prochain pull) ---
  const onlyLive = since === 0 ? ' AND deleted_at IS NULL' : '';
  const pulled = await env.DB.batch<Record<string, unknown>>([
    env.DB.prepare('SELECT rev FROM sync_state WHERE id = 1'),
    ...TABLES.map((t) => env.DB.prepare(`SELECT * FROM ${t} WHERE household_id = ? AND rev > ?${onlyLive}`).bind(hh, since)),
  ]);
  const cursor = Number(pulled[0].results[0]?.rev ?? since);
  const rows = Object.fromEntries(TABLES.map((t, i) => [t, pulled[i + 1].results.map(toApiRow)])) as Record<
    Table,
    Record<string, unknown>[]
  >;

  // Écritures refusées : version serveur actuelle, pour que l'appareil
  // abandonne sa version locale même si son curseur a déjà passé cette ligne.
  const conflictRows = Object.fromEntries(TABLES.map((t) => [t, [] as Record<string, unknown>[]])) as Record<
    Table,
    Record<string, unknown>[]
  >;
  for (const { table, id } of conflicts) {
    const existing = planned.get(id) ?? fetched.get(id);
    if (existing && existing.household_id === hh) conflictRows[table].push(toApiRow(existing));
  }

  if (writes.length > 0) ctx.waitUntil(notifyHousehold(env, device).catch(logPushError));

  return json({ results, reasons, rows, conflicts: conflictRows, cursor, space: await spaceInfo(env, device) });
}

function logPushError(err: unknown) {
  console.error('Push échoué', err instanceof Error ? err.name : 'inconnu');
}

// Push data {type:"sync"} aux autres appareils Orbit de l'espace.
async function notifyHousehold(env: Env, sender: Device) {
  const sa = parseServiceAccount(env.FCM_SERVICE_ACCOUNT);
  if (!sa) return;
  const targets = await env.DB.prepare('SELECT id, fcm_token FROM devices WHERE household_id = ? AND id != ? AND fcm_token IS NOT NULL')
    .bind(sender.household_id, sender.id)
    .all<{ id: string; fcm_token: string }>();
  const stale: string[] = [];
  for (const target of targets.results) {
    const result = await sendFcmData(sa, target.fcm_token, { type: 'sync' }, 'orbit-sync');
    if (result.ok) continue;
    console.error('Envoi FCM échoué', { status: result.status, errorCode: result.errorCode });
    if (isStaleToken(result)) stale.push(target.id);
  }
  if (stale.length > 0) {
    await env.DB.batch(stale.map((id) => env.DB.prepare('UPDATE devices SET fcm_token = NULL WHERE id = ?').bind(id)));
  }
}

export default {
  async fetch(req: Request, env: Env, ctx: ExecutionContext): Promise<Response> {
    const cors = corsHeaders(req);
    if (req.method === 'OPTIONS') {
      return new Response(null, { status: cors['Access-Control-Allow-Origin'] ? 204 : 403, headers: cors });
    }
    const res = await handle(req, env, ctx);
    for (const [key, value] of Object.entries(cors)) res.headers.set(key, value);
    return res;
  },
} satisfies ExportedHandler<Env>;

async function handle(req: Request, env: Env, ctx: ExecutionContext): Promise<Response> {
  const { pathname } = new URL(req.url);
  const route = `${req.method} ${pathname}`;
  try {
    switch (route) {
      case 'POST /pair/create':
        return await pairCreate(req, env);
      case 'POST /pair/code':
        return await pairCode(req, env);
      case 'POST /pair/join':
        return await pairJoin(req, env);
      case 'GET /me':
        return await getMe(req, env);
      case 'PUT /couple':
        return await putCouple(req, env, ctx);
      case 'POST /sync':
        return await sync(req, env, ctx);
      case 'PUT /device/fcm':
        return await putFcm(req, env);
      case 'DELETE /device':
        return await deleteDevice(req, env);
      case 'POST /leave':
        return await leave(req, env, ctx);
      case 'GET /':
        return json({ ok: true, service: 'orbit-api' });
      default:
        return json({ error: 'Route inconnue' }, 404);
    }
  } catch (err) {
    if (err instanceof HttpError) return json({ error: err.message }, err.status);
    console.error('Erreur interne', { route, error: err instanceof Error ? err.name : 'inconnu' });
    return json({ error: 'Erreur interne' }, 500);
  }
}
