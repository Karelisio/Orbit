import { useAuth } from "../context/AuthContext";
import { useCouple } from "../context/CoupleContext";
import { enqueueChange } from "../lib/syncEngine";
import { useRealtimeCollection } from "./useRealtimeCollection";
import type { OrbitJournalEntry } from "../types";

function sortEntries(a: OrbitJournalEntry, b: OrbitJournalEntry): number {
  return b.created_at.localeCompare(a.created_at);
}

export function useJournal() {
  const { user } = useAuth();
  const { couple } = useCouple();
  const { rows, loading } = useRealtimeCollection<OrbitJournalEntry>("orbit_journal_entries", couple?.id ?? null, sortEntries);

  async function addEntry(content: string) {
    if (!couple || !user) return { error: "Aucun couple lié" };
    const trimmed = content.trim();
    if (!trimmed) return { error: "La note est vide" };
    enqueueChange("orbit_journal_entries", {
      id: crypto.randomUUID(),
      couple_id: couple.id,
      author_id: user.id,
      content: trimmed,
      created_at: new Date().toISOString(),
    });
    return { error: null };
  }

  // Seul·e l'auteur·ice supprime sa note (vérifié aussi par le Worker).
  async function deleteEntry(id: string) {
    enqueueChange("orbit_journal_entries", { id, deleted_at: new Date().toISOString() });
    return { error: null };
  }

  return { entries: rows, loading, addEntry, deleteEntry };
}
