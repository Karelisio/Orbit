import { useMemo } from "react";
import { format, parseISO } from "date-fns";
import { statusFromSummary } from "../lib/cycleSummary";
import { useWennCycle } from "./useWennCycle";
import type { CycleStatus } from "../types";

/**
 * Widget discret de l'accueil : phase du cycle et compte à rebours, d'après
 * le résumé de l'API de Wenn (lecture seule, voir lib/wennCycle.ts). Sans
 * lien avec Wenn ou sans données, le widget reste masqué (available: false).
 */
export function useCycleStatus(): CycleStatus {
  const { summary } = useWennCycle();
  // Date locale du jour dans les dépendances : la phase se recalcule au
  // premier rendu qui suit minuit, pas seulement quand le résumé change.
  const todayKey = format(new Date(), "yyyy-MM-dd");
  return useMemo(() => statusFromSummary(summary, parseISO(todayKey)), [summary, todayKey]);
}
