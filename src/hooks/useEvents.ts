import { useAuth } from "../context/AuthContext";
import { useCouple } from "../context/CoupleContext";
import { enqueueChange } from "../lib/syncEngine";
import { useRealtimeCollection } from "./useRealtimeCollection";
import { requestNotificationPermission } from "../lib/notifications";
import type { OrbitEvent } from "../types";

export type NewEvent = Pick<
  OrbitEvent,
  | "title"
  | "description"
  | "location"
  | "category"
  | "color"
  | "starts_at"
  | "ends_at"
  | "all_day"
  | "reminder_minutes_before"
  | "assigned_to"
  | "recurrence"
>;

function sortEvents(a: OrbitEvent, b: OrbitEvent): number {
  return a.starts_at.localeCompare(b.starts_at);
}

export function useEvents() {
  const { user } = useAuth();
  const { couple } = useCouple();
  const { rows, loading } = useRealtimeCollection<OrbitEvent>("orbit_events", couple?.id ?? null, sortEvents);

  // Écritures mises en file (lib/syncEngine.ts) : affichées tout de suite,
  // envoyées dès que possible, même hors ligne.
  //
  // Les rappels ne se programment pas ici, au coup par coup : WidgetSync.tsx
  // resynchronise tous ceux de ce téléphone à chaque changement de `events`,
  // même venu de l'autre (voir resyncEventReminders). Seule la permission se
  // demande encore ici, au moment où un rappel est choisi.
  async function addEvent(fields: NewEvent) {
    if (!couple || !user) return { error: "Aucun couple lié" };
    const now = new Date().toISOString();
    enqueueChange("orbit_events", {
      ...fields,
      id: crypto.randomUUID(),
      couple_id: couple.id,
      created_by: user.id,
      created_at: now,
    });
    if (fields.reminder_minutes_before.length > 0) await requestNotificationPermission();
    return { error: null };
  }

  async function updateEvent(id: string, fields: Partial<NewEvent>) {
    enqueueChange("orbit_events", { ...fields, id });
    if ((fields.reminder_minutes_before?.length ?? 0) > 0) await requestNotificationPermission();
    return { error: null };
  }

  async function deleteEvent(event: OrbitEvent) {
    enqueueChange("orbit_events", { id: event.id, deleted_at: new Date().toISOString() });
    return { error: null };
  }

  return { events: rows, loading, addEvent, updateEvent, deleteEvent };
}
