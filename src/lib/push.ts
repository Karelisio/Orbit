import { Capacitor } from "@capacitor/core";
import { PushNotifications } from "@capacitor/push-notifications";

/**
 * FCM (Android seulement), messages data-only :
 * - {type:"sync"} envoyé par le Worker Orbit quand l'autre téléphone a
 *   modifié quelque chose ;
 * - {type:"cycle"} envoyé par le Worker de Wenn (même projet Firebase
 *   wenn-a4925) quand le cycle a changé.
 * Activé uniquement si le build embarque google-services.json
 * (VITE_FCM_ENABLED=1, posé par la CI) : sans Firebase initialisé,
 * l'enregistrement planterait côté natif.
 */
export const PUSH_AVAILABLE = Capacitor.getPlatform() === "android" && import.meta.env.VITE_FCM_ENABLED === "1";

const TOKEN_KEY = "orbit-fcm-token";

/** Dernier jeton FCM connu de ce téléphone (pour lier Wenn après coup). */
export function lastPushToken(): string | null {
  try {
    return localStorage.getItem(TOKEN_KEY);
  } catch {
    return null;
  }
}

/**
 * Enregistre l'appareil auprès de FCM ; `onToken` reçoit chaque jeton (nouveau
 * ou renouvelé), `onMessage` le type de chaque message reçu app ouverte.
 * Renvoie de quoi se désabonner.
 */
export function startPush(onToken: (token: string) => void, onMessage: (type: string) => void): () => void {
  if (!PUSH_AVAILABLE) return () => {};
  const handles = [
    PushNotifications.addListener("registration", ({ value }) => {
      try {
        localStorage.setItem(TOKEN_KEY, value);
      } catch {
        // stockage indisponible : le jeton sera redemandé au prochain lancement
      }
      onToken(value);
    }),
    PushNotifications.addListener("pushNotificationReceived", (notification) => {
      const type = (notification.data as { type?: string } | undefined)?.type;
      if (type) onMessage(type);
    }),
    PushNotifications.addListener("registrationError", () => {
      // pas de push : la synchro se fera au retour au premier plan
    }),
  ];
  // Messages data-only : aucune notification affichée, donc pas besoin de la
  // permission POST_NOTIFICATIONS pour obtenir un jeton.
  PushNotifications.register().catch(() => {});
  return () => {
    handles.forEach((h) => void h.then((handle) => handle.remove()));
  };
}
