import { addDays, differenceInCalendarDays, format, parseISO } from "date-fns";
import type { CyclePhase, CycleStatus } from "../types";

/**
 * Résumé du cycle renvoyé par l'API de Wenn (GET /orbit/summary), seule
 * source du cycle pour Orbit (lecture seule, jeton `orb_…`). Les dates
 * valent null sans données. Logique pure ici (testée par le smoke-test) :
 * phase et jour du cycle recalculés depuis les dates quand le résumé n'est
 * plus du jour (hors ligne, lendemain), règles en pastilles pour le
 * calendrier et le widget.
 */
export interface WennSummary {
  today: string;
  phase: "menstruation" | "folliculaire" | "ovulation" | "luteale" | "retard" | null;
  cycle_day: number | null;
  next_period_start: string | null;
  days_until_next_period: number | null;
  last_period_start: string | null;
  average_cycle_length: number;
  average_period_length: number;
  ovulation_date: string | null;
  fertile_window_start: string | null;
  fertile_window_end: string | null;
  updated_at: string | null;
}

const UNAVAILABLE: CycleStatus = {
  available: false,
  phase: "inconnu",
  daysUntilNextPeriod: null,
  nextPeriodStart: null,
  currentCycleDay: null,
};

function within(date: string, start: string | null, end: string | null): boolean {
  return !!start && !!end && date >= start && date <= end;
}

/**
 * État affiché par le widget cycle de l'accueil, à la date `today`. Le jour
 * même du résumé, la phase du serveur fait foi (elle sait si un vrai flux a
 * été saisi aujourd'hui) ; sinon elle est recalculée avec les mêmes règles
 * que Wenn : règles si le jour du cycle est dans la durée moyenne des
 * règles, retard si la date prévue est passée, ovulation/fertile d'après la
 * fenêtre. La période fertile (absente des phases de l'API) se lit toujours
 * dans la fenêtre.
 */
export function statusFromSummary(summary: WennSummary | null, today: Date): CycleStatus {
  if (!summary || !summary.last_period_start || !summary.next_period_start) return UNAVAILABLE;
  const todayStr = format(today, "yyyy-MM-dd");
  const cycleDay = differenceInCalendarDays(today, parseISO(summary.last_period_start)) + 1;
  const daysUntil = differenceInCalendarDays(parseISO(summary.next_period_start), today);
  const fertile = within(todayStr, summary.fertile_window_start, summary.fertile_window_end);

  let phase: CyclePhase;
  if (summary.today === todayStr && summary.phase) {
    phase =
      summary.phase === "menstruation"
        ? "regles"
        : summary.phase === "retard"
          ? "retard"
          : summary.phase === "ovulation"
            ? "ovulation"
            : fertile
              ? "fertile"
              : "normal";
  } else if (cycleDay >= 1 && cycleDay <= summary.average_period_length) phase = "regles";
  else if (daysUntil < 0) phase = "retard";
  else if (summary.ovulation_date === todayStr) phase = "ovulation";
  else if (fertile) phase = "fertile";
  else phase = "normal";

  return {
    available: true,
    phase,
    daysUntilNextPeriod: daysUntil,
    nextPeriodStart: summary.next_period_start,
    currentCycleDay: cycleDay,
  };
}

export interface PeriodDays {
  /** Dernières règles (début enregistré dans Wenn + durée moyenne), jamais au-delà d'aujourd'hui. */
  recorded: Set<string>;
  /** Règles prévues (projection du cycle moyen depuis la prochaine date), hors jours déjà marqués. */
  predicted: Set<string>;
}

export const NO_PERIOD_DAYS: PeriodDays = { recorded: new Set(), predicted: new Set() };

/**
 * Jours de règles sur [start, end] (dates aaaa-mm-jj) : l'API ne donne pas
 * le détail jour par jour, seulement le début des dernières règles et les
 * moyennes — point plein pour les dernières règles, contour pour les
 * prochaines (projetées sur plusieurs cycles, comme avant).
 */
export function periodDaysFromSummary(summary: WennSummary | null, start: string, end: string, today: Date): PeriodDays {
  if (!summary || !summary.next_period_start) return NO_PERIOD_DAYS;
  const todayStr = format(today, "yyyy-MM-dd");
  const recorded = new Set<string>();
  if (summary.last_period_start) {
    const first = parseISO(summary.last_period_start);
    for (let i = 0; i < summary.average_period_length; i++) {
      const date = format(addDays(first, i), "yyyy-MM-dd");
      if (date > todayStr) break;
      if (date >= start && date <= end) recorded.add(date);
    }
  }
  const predicted = new Set<string>();
  const projection = predictedPeriodDatesUntil(
    summary.next_period_start,
    summary.average_cycle_length,
    summary.average_period_length,
    parseISO(end)
  );
  for (const date of projection) {
    if (date >= start && date <= end && !recorded.has(date)) predicted.add(date);
  }
  return { recorded, predicted };
}

/**
 * Jours de règles prédits, en projetant plusieurs cycles à partir de
 * `nextPeriodStart` jusqu'à couvrir la date `until` — pour que le calendrier
 * affiche la prédiction sur les mois suivants, pas seulement le tout
 * prochain cycle (même logique que Wenn).
 */
export function predictedPeriodDatesUntil(
  nextPeriodStart: string | null,
  averageCycleLength: number,
  averagePeriodLength: number,
  until: Date
): Set<string> {
  const result = new Set<string>();
  if (!nextPeriodStart) return result;

  let cursor = parseISO(nextPeriodStart);
  const untilTime = until.getTime();
  // Garde-fou : au plus 24 cycles projetés (~2 ans), largement suffisant.
  for (let cycle = 0; cycle < 24 && cursor.getTime() <= untilTime; cycle++) {
    for (let i = 0; i < averagePeriodLength; i++) {
      result.add(format(addDays(cursor, i), "yyyy-MM-dd"));
    }
    cursor = addDays(cursor, averageCycleLength);
  }
  return result;
}
