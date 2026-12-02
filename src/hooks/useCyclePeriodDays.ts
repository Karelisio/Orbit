import { useMemo } from "react";
import { format, parseISO } from "date-fns";
import { NO_PERIOD_DAYS, periodDaysFromSummary, type PeriodDays } from "../lib/cycleSummary";
import { useWennCycle } from "./useWennCycle";

export type { PeriodDays };

/**
 * Jours de règles sur une plage de dates (affichage discret dans le
 * calendrier et sur le widget calendrier, chacun son interrupteur dans
 * Réglages), d'après le résumé de l'API de Wenn : point plein pour les
 * dernières règles, contour pour les prochaines (projetées sur plusieurs
 * cycles). Calculé depuis les dates de la plage (chaînes), pas les objets
 * Date, que certains appelants recréent à chaque rendu.
 */
export function useCyclePeriodDays(rangeStart: Date, rangeEnd: Date, enabled: boolean): PeriodDays {
  const { summary } = useWennCycle();
  const startStr = format(rangeStart, "yyyy-MM-dd");
  const endStr = format(rangeEnd, "yyyy-MM-dd");
  const todayKey = format(new Date(), "yyyy-MM-dd");
  return useMemo(
    () => (enabled ? periodDaysFromSummary(summary, startStr, endStr, parseISO(todayKey)) : NO_PERIOD_DAYS),
    [enabled, summary, startStr, endStr, todayKey]
  );
}
