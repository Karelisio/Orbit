import type { WennSummary } from "./cycleSummary";
import { lastPushToken } from "./push";
import { mirrorToNative } from "./nativeHandoff";

/**
 * Lien avec Wenn (lecture seule du cycle) : la titulaire génère dans Wenn →
 * Réglages → « Lier à Orbit » un jeton `orb_…`, collé ici et gardé sur ce
 * téléphone. Orbit ne lit plus jamais le cycle ailleurs (les tables Supabase
 * sont figées depuis la migration de Wenn).
 * - GET /orbit/summary : résumé (gardé en cache pour le hors ligne) ;
 * - POST/DELETE /orbit/register : jeton FCM de ce téléphone, pour recevoir
 *   les push {type:"cycle"} du Worker de Wenn ;
 * - 401 : jeton révoqué → cache vidé, « Relier à Wenn » ; 403 : jeton utilisé
 *   sur une mauvaise route.
 */

export const WENN_API_URL = "https://wenn-api.karelisio.workers.dev";
const TOKEN_KEY = "orbit-wenn-token";
const CACHE_KEY = "orbit-wenn-summary";
const TOKEN_PREFIX = "orb_";
const TIMEOUT_MS = 20_000;

export interface WennLinkState {
  linked: boolean;
  summary: WennSummary | null;
  /** Message à afficher (lien révoqué, jeton refusé...). */
  problem: string | null;
}

function readStored(key: string): string | null {
  try {
    return localStorage.getItem(key);
  } catch {
    return null;
  }
}

function store(key: string, value: string | null): void {
  try {
    if (value === null) localStorage.removeItem(key);
    else localStorage.setItem(key, value);
    if (key === TOKEN_KEY) mirrorToNative(TOKEN_KEY, value);
  } catch {
    // stockage indisponible
  }
}

function readCache(): WennSummary | null {
  try {
    const raw = readStored(CACHE_KEY);
    return raw ? (JSON.parse(raw) as WennSummary) : null;
  } catch {
    return null;
  }
}

let token = readStored(TOKEN_KEY);
let state: WennLinkState = { linked: !!token, summary: token ? readCache() : null, problem: null };
const listeners = new Set<() => void>();

function setState(next: Partial<WennLinkState>): void {
  state = { ...state, ...next };
  for (const listener of listeners) listener();
}

export function subscribeWenn(listener: () => void): () => void {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

export function getWennState(): WennLinkState {
  return state;
}

async function call(method: "GET" | "POST" | "DELETE", path: string, auth: string, body?: unknown): Promise<{ status: number; data: unknown }> {
  if (typeof navigator !== "undefined" && !navigator.onLine) return { status: 0, data: null };
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), TIMEOUT_MS);
  try {
    const res = await fetch(`${WENN_API_URL}${path}`, {
      method,
      headers: { Authorization: `Bearer ${auth}`, ...(body !== undefined ? { "Content-Type": "application/json" } : {}) },
      body: body !== undefined ? JSON.stringify(body) : undefined,
      signal: controller.signal,
    });
    return { status: res.status, data: await res.json().catch(() => null) };
  } catch {
    return { status: 0, data: null };
  } finally {
    clearTimeout(timer);
  }
}

function revoked(message: string): void {
  token = null;
  store(TOKEN_KEY, null);
  store(CACHE_KEY, null);
  setState({ linked: false, summary: null, problem: message });
}

/** Relit le résumé (ouverture, premier plan, push {type:"cycle"}). Sans réseau : le cache reste. */
export async function refreshCycle(): Promise<void> {
  const current = token;
  if (!current) return;
  const res = await call("GET", "/orbit/summary", current);
  if (token !== current) return;
  if (res.status === 200 && res.data && typeof res.data === "object") {
    store(CACHE_KEY, JSON.stringify(res.data));
    setState({ summary: res.data as WennSummary, problem: null });
  } else if (res.status === 401) {
    revoked("Le lien avec Wenn a été révoqué. Génère un nouveau jeton dans Wenn pour relier.");
  } else if (res.status === 403) {
    setState({ problem: "Jeton refusé pour cette demande : vérifie que c'est bien un jeton « Lier à Orbit »." });
  }
}

/** Enregistre le jeton FCM de ce téléphone auprès de Wenn (à chaque nouveau jeton). */
export async function registerCycleFcm(fcmToken: string): Promise<void> {
  if (token) await call("POST", "/orbit/register", token, { fcm_token: fcmToken });
}

/** Colle un jeton `orb_…` : vérifié par une première lecture du résumé. */
export async function linkWenn(input: string): Promise<{ error: string | null }> {
  const candidate = input.trim();
  if (!candidate.startsWith(TOKEN_PREFIX)) return { error: "Le jeton doit commencer par « orb_ »." };
  const res = await call("GET", "/orbit/summary", candidate);
  if (res.status === 0) return { error: "Pas de connexion internet. Vérifie le réseau puis réessaie." };
  if (res.status === 401) return { error: "Jeton inconnu ou révoqué : génère-en un nouveau dans Wenn." };
  if (res.status !== 200 || !res.data) return { error: `Wenn ne répond pas correctement (HTTP ${res.status}).` };
  token = candidate;
  store(TOKEN_KEY, candidate);
  store(CACHE_KEY, JSON.stringify(res.data));
  setState({ linked: true, summary: res.data as WennSummary, problem: null });
  const fcm = lastPushToken();
  if (fcm) void registerCycleFcm(fcm);
  return { error: null };
}

/** Délie : retire le jeton FCM côté Wenn (au mieux) et oublie le jeton et le cache. */
export async function unlinkWenn(): Promise<void> {
  const current = token;
  const fcm = lastPushToken();
  if (current && fcm) await call("DELETE", "/orbit/register", current, { fcm_token: fcm });
  token = null;
  store(TOKEN_KEY, null);
  store(CACHE_KEY, null);
  setState({ linked: false, summary: null, problem: null });
}
