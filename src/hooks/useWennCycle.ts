import { useSyncExternalStore } from "react";
import { getWennState, subscribeWenn, type WennLinkState } from "../lib/wennCycle";

/** État du lien avec Wenn (résumé du cycle en cache, tenu à jour par lib/wennCycle.ts). */
export function useWennCycle(): WennLinkState {
  return useSyncExternalStore(subscribeWenn, getWennState);
}
