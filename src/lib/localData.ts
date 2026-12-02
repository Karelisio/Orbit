import { resyncEventReminders } from "./notifications";
import { clearWidgets } from "./widgetSync";
import { QUEUE_PREFIX, SYNC_PREFIX, stopSync } from "./syncEngine";

/**
 * Copies hors ligne de l'espace : couple (CoupleContext), copie serveur et
 * file d'écritures (syncEngine), et anciennes copies de l'époque Supabase
 * (orbit-cache-*), effacées au passage.
 */
const SPACE_CACHE_PREFIXES = ["orbit-couple-cache-", "orbit-cache-", SYNC_PREFIX, QUEUE_PREFIX];

/**
 * Efface ce qu'Orbit garde de l'espace partagé sur CE téléphone : copies
 * hors ligne (couple, événements, tâches, dépenses, notes), écritures en
 * attente, contenu des widgets et rappels programmés. Appelé en quittant
 * l'espace, en déliant le téléphone, et quand le serveur répond que cet
 * appareil n'est plus reconnu (délié ou espace supprimé depuis l'autre
 * téléphone). Sans ça, un lancement hors ligne réaffichait l'ancien espace,
 * les widgets gardaient leur contenu et les rappels continuaient de sonner.
 * Les réglages de l'appareil (thème, sections, onglets, lien Wenn...) restent.
 */
export function purgeLocalSpaceData(): void {
  stopSync();
  try {
    const keys: string[] = [];
    for (let i = 0; i < localStorage.length; i++) {
      const key = localStorage.key(i);
      if (key && SPACE_CACHE_PREFIXES.some((prefix) => key.startsWith(prefix))) keys.push(key);
    }
    for (const key of keys) localStorage.removeItem(key);
  } catch {
    // stockage indisponible : rien à effacer
  }
  void clearWidgets();
  void resyncEventReminders([]);
}
