import { useAuth } from "../context/AuthContext";
import { useCouple } from "../context/CoupleContext";
import { enqueueChange } from "../lib/syncEngine";
import { useRealtimeCollection } from "./useRealtimeCollection";
import { monthlyAnchorDay, nextDueDate } from "../lib/taskRecurrence";
import type { OrbitTask, TaskRecurrence } from "../types";

export type NewTask = {
  title: string;
  assignedTo: string | null;
  dueDate: string | null;
  recurrence: TaskRecurrence;
  recurrenceInterval: number;
};

function sortTasks(a: OrbitTask, b: OrbitTask): number {
  if (a.done !== b.done) return a.done ? 1 : -1;
  if (a.due_date && b.due_date && a.due_date !== b.due_date) return a.due_date.localeCompare(b.due_date);
  if (a.due_date && !b.due_date) return -1;
  if (!a.due_date && b.due_date) return 1;
  return b.created_at.localeCompare(a.created_at);
}

export function useTasks() {
  const { user } = useAuth();
  const { couple } = useCouple();
  const { rows, loading } = useRealtimeCollection<OrbitTask>("orbit_tasks", couple?.id ?? null, sortTasks);

  async function addTask(fields: NewTask) {
    if (!couple || !user) return { error: "Aucun couple lié" };
    enqueueChange("orbit_tasks", {
      id: crypto.randomUUID(),
      couple_id: couple.id,
      title: fields.title,
      notes: null,
      assigned_to: fields.assignedTo,
      due_date: fields.dueDate,
      recurrence: fields.recurrence,
      recurrence_interval: fields.recurrenceInterval,
      recurrence_day: null,
      done: false,
      done_at: null,
      created_by: user.id,
      created_at: new Date().toISOString(),
    });
    return { error: null };
  }

  async function updateTask(id: string, fields: Partial<NewTask>) {
    const current = rows.find((t) => t.id === id);
    // Nouvelle échéance ou nouvelle récurrence : l'ancien jour d'ancrage ne
    // vaut plus, le prochain coche le reprendra de la nouvelle échéance.
    const resetAnchor =
      (fields.dueDate !== undefined && fields.dueDate !== current?.due_date) ||
      (fields.recurrence !== undefined && fields.recurrence !== current?.recurrence);
    enqueueChange("orbit_tasks", {
      id,
      ...(fields.title !== undefined && { title: fields.title }),
      ...(fields.assignedTo !== undefined && { assigned_to: fields.assignedTo }),
      ...(fields.dueDate !== undefined && { due_date: fields.dueDate }),
      ...(fields.recurrence !== undefined && { recurrence: fields.recurrence }),
      ...(fields.recurrenceInterval !== undefined && { recurrence_interval: fields.recurrenceInterval }),
      ...(resetAnchor && { recurrence_day: null }),
    });
    return { error: null };
  }

  // Une tâche récurrente ne se "termine" jamais : cocher fait juste avancer
  // son échéance à la prochaine occurrence, sans jamais passer par done=true.
  async function toggleTask(task: OrbitTask) {
    if (task.recurrence !== "none") {
      const anchorDay =
        task.recurrence === "monthly" && task.due_date ? monthlyAnchorDay(task.due_date, task.recurrence_day) : undefined;
      const due = nextDueDate(task.due_date, task.recurrence, task.recurrence_interval, new Date(), anchorDay);
      // Jour d'ancrage gardé : sans lui, une échéance ramenée au 28 février
      // repartait du 28 au coche suivant.
      enqueueChange("orbit_tasks", { id: task.id, due_date: due, ...(anchorDay !== undefined && { recurrence_day: anchorDay }) });
      return { error: null };
    }
    const done = !task.done;
    enqueueChange("orbit_tasks", { id: task.id, done, done_at: done ? new Date().toISOString() : null });
    return { error: null };
  }

  async function deleteTask(id: string) {
    enqueueChange("orbit_tasks", { id, deleted_at: new Date().toISOString() });
    return { error: null };
  }

  return { tasks: rows, loading, addTask, updateTask, toggleTask, deleteTask };
}
