import { useAuth } from "../context/AuthContext";
import { useCouple } from "../context/CoupleContext";
import { enqueueChange } from "../lib/syncEngine";
import { useRealtimeCollection } from "./useRealtimeCollection";
import type { OrbitExpense } from "../types";

export type NewExpense = Pick<OrbitExpense, "description" | "amount" | "category" | "paid_by" | "spent_at">;

function sortExpenses(a: OrbitExpense, b: OrbitExpense): number {
  return b.spent_at.localeCompare(a.spent_at) || b.created_at.localeCompare(a.created_at);
}

export function useExpenses() {
  const { user } = useAuth();
  const { couple } = useCouple();
  const { rows, loading } = useRealtimeCollection<OrbitExpense>("orbit_expenses", couple?.id ?? null, sortExpenses);

  async function addExpense(fields: NewExpense) {
    if (!couple || !user) return { error: "Aucun couple lié" };
    enqueueChange("orbit_expenses", {
      ...fields,
      id: crypto.randomUUID(),
      couple_id: couple.id,
      created_by: user.id,
      created_at: new Date().toISOString(),
    });
    return { error: null };
  }

  async function deleteExpense(id: string) {
    enqueueChange("orbit_expenses", { id, deleted_at: new Date().toISOString() });
    return { error: null };
  }

  return { expenses: rows, loading, addExpense, deleteExpense };
}
