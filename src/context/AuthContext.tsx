import { createContext, useCallback, useContext, useState, type ReactNode } from "react";
import { api } from "../lib/api";
import { purgeLocalSpaceData } from "../lib/localData";
import { mirrorToNative } from "../lib/nativeHandoff";

/**
 * Appareil appairé au Worker Orbit (plus de compte ni de lien magique) : un
 * jeton Bearer aléatoire, obtenu en créant l'espace ou en saisissant un code
 * à 6 chiffres, gardé sur ce téléphone (le Worker n'en stocke que le
 * SHA-256). member_id = id du membre (ancien id de compte Supabase pour les
 * membres migrés).
 */
export interface PairedDevice {
  token: string;
  member_id: string;
  household_id: string;
  role: "owner" | "partner";
}

interface AuthContextValue {
  device: PairedDevice | null;
  /** Compatibilité : `user.id` = id du membre (assignations, auteur...). */
  user: { id: string } | null;
  createSpace: (name: string) => Promise<{ error: string | null }>;
  joinWithCode: (code: string) => Promise<{ error: string | null }>;
  /** Délie ce téléphone (le serveur oublie son jeton) et efface tout ce qu'il gardait de l'espace. */
  signOut: () => Promise<void>;
  /** Jeton refusé (appareil délié, espace supprimé) : oubli local, sans appel serveur. */
  forgetDevice: () => void;
}

const DEVICE_KEY = "orbit-device";

function readDevice(): PairedDevice | null {
  try {
    const raw = localStorage.getItem(DEVICE_KEY);
    const parsed = raw ? (JSON.parse(raw) as PairedDevice) : null;
    return parsed?.token && parsed.member_id && parsed.household_id ? parsed : null;
  } catch {
    return null;
  }
}

function writeDevice(device: PairedDevice | null): void {
  try {
    if (device) localStorage.setItem(DEVICE_KEY, JSON.stringify(device));
    else localStorage.removeItem(DEVICE_KEY);
    mirrorToNative(DEVICE_KEY, device ? JSON.stringify(device) : null);
  } catch {
    // stockage indisponible : l'appairage ne survivra pas au redémarrage
  }
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [device, setDevice] = useState<PairedDevice | null>(readDevice);

  const adopt = useCallback((next: PairedDevice | null) => {
    writeDevice(next);
    setDevice(next);
  }, []);

  async function pair(path: "/pair/create" | "/pair/join", body: Record<string, string>) {
    const res = await api<PairedDevice>("POST", path, { body });
    if (!res.data) return { error: res.error ?? "Erreur inconnue" };
    // Un autre espace a pu être gardé avant (réinstallation, test) : on part propre.
    purgeLocalSpaceData();
    adopt(res.data);
    return { error: null };
  }

  const forgetDevice = useCallback(() => {
    adopt(null);
    purgeLocalSpaceData();
  }, [adopt]);

  async function signOut() {
    if (device) await api("DELETE", "/device", { token: device.token });
    forgetDevice();
  }

  return (
    <AuthContext.Provider
      value={{
        device,
        user: device ? { id: device.member_id } : null,
        createSpace: (name) => pair("/pair/create", { name: name.trim() }),
        joinWithCode: (code) => pair("/pair/join", { code: code.replace(/\s/g, "") }),
        signOut,
        forgetDevice,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error("useAuth doit être utilisé dans AuthProvider");
  return ctx;
}
