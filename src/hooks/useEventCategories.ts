import { useCouple } from "../context/CoupleContext";
import { enqueueChange } from "../lib/syncEngine";
import { useRealtimeCollection } from "./useRealtimeCollection";
import type { OrbitEventCategory } from "../types";

/**
 * Catégories d'événements du couple, créées librement. Les catégories par
 * défaut sont semées par le Worker à la création de l'espace ; un nom déjà
 * pris (même créé hors ligne sur l'autre téléphone) est refusé par le Worker.
 */
export function useEventCategories() {
  const { couple } = useCouple();
  const { rows, loading } = useRealtimeCollection<OrbitEventCategory>(
    "orbit_event_categories",
    couple?.id ?? null,
    (a, b) => a.created_at.localeCompare(b.created_at)
  );

  async function addCategory(name: string, color: string) {
    if (!couple) return { error: "Aucun couple lié" };
    const trimmed = name.trim();
    if (rows.some((c) => c.name.toLowerCase() === trimmed.toLowerCase())) return { error: "Cette catégorie existe déjà" };
    enqueueChange("orbit_event_categories", {
      id: crypto.randomUUID(),
      couple_id: couple.id,
      name: trimmed,
      color,
      created_at: new Date().toISOString(),
    });
    return { error: null };
  }

  return { categories: rows, loading, addCategory };
}
