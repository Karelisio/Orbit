import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from "react";
import { App } from "@capacitor/app";
import { api } from "../lib/api";
import { configureSync, requestSync, syncNow, type SpaceInfo } from "../lib/syncEngine";
import { startPush } from "../lib/push";
import { refreshCycle, registerCycleFcm } from "../lib/wennCycle";
import { showToast } from "../lib/toast";
import { useAuth } from "./AuthContext";
import type { Couple } from "../types";

interface CoupleContextValue {
  couple: Couple | null;
  role: "owner" | "partner" | null;
  partnerId: string | null;
  loading: boolean;
  /** Code à 6 chiffres (10 min, usage unique) : pour le/la partenaire (titulaire), ou pour un autre appareil à soi (forMe). */
  createPairingCode: (forMe: boolean) => Promise<{ code: string | null; error: string | null }>;
  leaveCouple: () => Promise<{ error: string | null }>;
  renameCouple: (name: string) => Promise<{ error: string | null }>;
  setTogetherSince: (date: string | null) => Promise<{ error: string | null }>;
  refresh: () => Promise<void>;
}

const CoupleContext = createContext<CoupleContextValue | undefined>(undefined);

function coupleCacheKey(memberId: string): string {
  return `orbit-couple-cache-${memberId}`;
}

function readCoupleCache(memberId: string): Couple | null {
  try {
    const raw = localStorage.getItem(coupleCacheKey(memberId));
    return raw ? (JSON.parse(raw) as Couple) : null;
  } catch {
    return null;
  }
}

function writeCoupleCache(memberId: string, couple: Couple): void {
  try {
    localStorage.setItem(coupleCacheKey(memberId), JSON.stringify(couple));
  } catch {
    // stockage indisponible : tant pis, pas de cache hors-ligne cette fois
  }
}

function toCouple(space: SpaceInfo): Couple {
  return {
    id: space.couple.id,
    name: space.couple.name,
    together_since: space.couple.together_since,
    created_at: space.couple.created_at,
    owner_id: space.couple.owner_id ?? "",
    partner_id: space.couple.partner_id,
  };
}

/**
 * Espace partagé (Worker Orbit) de l'appareil appairé : infos de l'espace
 * (GET /me, et à chaque sync), sync des données (syncEngine) et push FCM.
 * Déclencheurs de sync : montage, `online`, retour au premier plan, push
 * {type:"sync"}. Le cycle (Wenn) est relu aux mêmes moments et sur push
 * {type:"cycle"}. Un 401 = appareil délié ou espace supprimé → tout est
 * effacé du téléphone.
 */
export function CoupleProvider({ children }: { children: ReactNode }) {
  const { device, forgetDevice } = useAuth();
  const memberId = device?.member_id ?? null;
  const [couple, setCouple] = useState<Couple | null>(() => (memberId ? readCoupleCache(memberId) : null));
  const [loading, setLoading] = useState(() => !(memberId && readCoupleCache(memberId)));

  const onSpace = useCallback(
    (space: SpaceInfo) => {
      const next = toCouple(space);
      setCouple(next);
      setLoading(false);
      if (memberId) writeCoupleCache(memberId, next);
    },
    [memberId]
  );

  const onUnauthorized = useCallback(() => {
    showToast("Ce téléphone n'est plus relié à l'espace.");
    forgetDevice();
  }, [forgetDevice]);

  const loadSpace = useCallback(async () => {
    if (!device) return;
    const res = await api<SpaceInfo>("GET", "/me", { token: device.token });
    if (res.status === 401) onUnauthorized();
    else if (res.data) onSpace(res.data);
    // hors ligne : on garde le cache déjà affiché ; sans cache, on ne bloque pas l'écran
    else setLoading(false);
  }, [device, onSpace, onUnauthorized]);

  useEffect(() => {
    if (!device) return;
    configureSync({ householdId: device.household_id, token: device.token, onSpace, onUnauthorized });
    void loadSpace();
    void syncNow();
    void refreshCycle();
  }, [device, onSpace, onUnauthorized, loadSpace]);

  // Retour au premier plan et retour du réseau : rattrape ce que l'autre a
  // fait pendant ce temps (et envoie ce qui attendait hors ligne).
  useEffect(() => {
    if (!device) return;
    const resume = () => {
      requestSync(0);
      void refreshCycle();
    };
    const listener = App.addListener("appStateChange", ({ isActive }) => {
      if (isActive) resume();
    });
    window.addEventListener("online", resume);
    return () => {
      void listener.then((handle) => handle.remove());
      window.removeEventListener("online", resume);
    };
  }, [device]);

  // Push FCM : jeton envoyé au Worker Orbit (sync) et à Wenn (cycle).
  useEffect(() => {
    if (!device) return;
    return startPush(
      (fcmToken) => {
        void api("PUT", "/device/fcm", { token: device.token, body: { fcm_token: fcmToken } });
        void registerCycleFcm(fcmToken);
      },
      (type) => {
        if (type === "sync") requestSync(0);
        else if (type === "cycle") void refreshCycle();
      }
    );
  }, [device]);

  async function createPairingCode(forMe: boolean) {
    if (!device) return { code: null, error: "Appareil non relié" };
    const res = await api<{ code: string }>("POST", "/pair/code", { token: device.token, body: { for_me: forMe } });
    return { code: res.data?.code ?? null, error: res.data ? null : (res.error ?? "Erreur inconnue") };
  }

  async function leaveCouple() {
    if (!device) return { error: "Appareil non relié" };
    const res = await api("POST", "/leave", { token: device.token });
    if (res.error && res.status !== 401) return { error: res.error };
    setCouple(null);
    forgetDevice();
    return { error: null };
  }

  async function updateCouple(body: Record<string, string | null>) {
    if (!device) return { error: "Appareil non relié" };
    const res = await api<SpaceInfo>("PUT", "/couple", { token: device.token, body });
    if (!res.data) return { error: res.error ?? "Erreur inconnue" };
    onSpace(res.data);
    return { error: null };
  }

  async function renameCouple(name: string) {
    const trimmed = name.trim();
    if (!trimmed) return { error: "Le nom ne peut pas être vide" };
    return updateCouple({ name: trimmed });
  }

  const role = device?.role ?? null;
  const partnerId = !couple || !memberId ? null : couple.owner_id === memberId ? couple.partner_id : couple.owner_id;

  return (
    <CoupleContext.Provider
      value={{
        couple,
        role,
        partnerId,
        loading,
        createPairingCode,
        leaveCouple,
        renameCouple,
        setTogetherSince: (date) => updateCouple({ together_since: date }),
        refresh: loadSpace,
      }}
    >
      {children}
    </CoupleContext.Provider>
  );
}

export function useCouple() {
  const ctx = useContext(CoupleContext);
  if (!ctx) throw new Error("useCouple doit être utilisé dans CoupleProvider");
  return ctx;
}
