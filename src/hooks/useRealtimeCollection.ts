import { useCallback, useMemo, useSyncExternalStore } from "react";
import { getRows, isSyncReady, subscribeSync } from "../lib/syncEngine";
import type { SyncTable } from "../lib/syncState";

interface WithId {
  id: string;
}

/**
 * Lignes d'une table de l'espace, telles qu'affichées : copie serveur gardée
 * par lib/syncEngine.ts + écritures encore en file par-dessus (une saisie,
 * même hors ligne, s'affiche donc tout de suite, page et widget compris).
 * Le nom est resté celui de l'époque Supabase Realtime ; la fraîcheur vient
 * maintenant des déclencheurs de sync (push FCM, premier plan, réseau).
 * `loading` : vrai tant qu'aucune copie n'existe encore (première sync).
 */
export function useRealtimeCollection<T extends WithId>(table: SyncTable, coupleId: string | null, sortBy: (a: T, b: T) => number) {
  const getSnapshot = useCallback(() => getRows(table), [table]);
  const raw = useSyncExternalStore(subscribeSync, getSnapshot);
  const ready = useSyncExternalStore(subscribeSync, isSyncReady);
  // sortBy hors dépendances : recréé à chaque rendu par certains appelants,
  // il reste le même pour une table donnée.
  // eslint-disable-next-line react-hooks/exhaustive-deps
  const rows = useMemo(() => (coupleId ? (raw as unknown as T[]).slice().sort(sortBy) : []), [raw, coupleId]);
  return { rows, loading: !!coupleId && !ready };
}
