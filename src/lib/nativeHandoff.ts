import { Capacitor } from "@capacitor/core";
import { Preferences } from "@capacitor/preferences";

// Passerelle vers Orbit 2.0 (appli native) : elle relit l'appairage et le
// jeton Wenn dans les Preferences Capacitor (SharedPreferences
// "CapacitorStorage"), que la WebView ne partage pas avec son localStorage.
const HANDOFF_KEYS = ["orbit-device", "orbit-wenn-token"] as const;
type HandoffKey = (typeof HANDOFF_KEYS)[number];

/** Recopie une valeur (ou son absence) vers les Preferences. Ne lève jamais. */
export function mirrorToNative(key: HandoffKey, value: string | null): void {
  if (!Capacitor.isNativePlatform()) return;
  const op = value === null ? Preferences.remove({ key }) : Preferences.set({ key, value });
  op.catch(() => {
    // Preferences indisponible : nouvel essai au prochain lancement
  });
}

/** Au lancement : recopie l'état courant des deux clés. */
export function mirrorAllToNative(): void {
  for (const key of HANDOFF_KEYS) {
    let value: string | null = null;
    try {
      value = localStorage.getItem(key);
    } catch {
      continue;
    }
    mirrorToNative(key, value);
  }
}
