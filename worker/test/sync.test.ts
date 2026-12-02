import { describe, expect, it } from 'vitest';
import { planChange, rowKey, toApiRow, upsertSql, type DbRow, type SyncCtx } from '../src/sync';

const NOW = '2026-12-01T12:00:00.000Z';

function ctx(role: 'owner' | 'partner' = 'owner', memberId = 'me'): SyncCtx {
  return { householdId: 'h1', memberId, role, now: NOW };
}

function dbEvent(extra: Partial<DbRow> = {}): DbRow {
  return {
    id: 'e1',
    household_id: 'h1',
    title: 'Resto',
    description: null,
    location: null,
    category: 'Sortie',
    color: null,
    starts_at: '2026-12-05T19:00:00.000Z',
    ends_at: null,
    all_day: 0,
    reminder_minutes_before: '[60]',
    assigned_to: null,
    recurrence: 'none',
    created_by: 'me',
    created_at: '2026-11-30T10:00:00.000Z',
    updated_at: '2026-11-30T10:00:00.000Z',
    deleted_at: null,
    rev: 2,
    ...extra,
  };
}

describe('planChange — événements', () => {
  const row = { id: 'e2', title: 'Ciné', starts_at: '2026-12-06T20:00:00Z', all_day: false, reminder_minutes_before: [30], updated_at: NOW };

  it('crée un événement, auteur forcé, booléens et tableaux normalisés', () => {
    const plan = planChange({ table: 'orbit_events', row: { ...row, created_by: 'pirate' } }, null, ctx('partner', 'p1'));
    expect(plan.result).toBe('ok');
    if (plan.result !== 'ok') return;
    expect(plan.row.created_by).toBe('p1');
    expect(plan.row.all_day).toBe(0);
    expect(plan.row.reminder_minutes_before).toBe('[30]');
    expect(plan.row.created_at).toBe(NOW);
    expect(plan.row.category).toBe('Autre');
  });

  it('fusionne une écriture partielle, champs figés gardés', () => {
    const plan = planChange(
      { table: 'orbit_events', row: { id: 'e1', title: 'Resto italien', created_by: 'pirate', updated_at: NOW } },
      dbEvent(),
      ctx('partner', 'p1'),
    );
    expect(plan.result).toBe('ok');
    if (plan.result !== 'ok') return;
    expect(plan.row.title).toBe('Resto italien');
    expect(plan.row.category).toBe('Sortie');
    expect(plan.row.created_by).toBe('me');
  });

  it('last-write-wins : une écriture plus ancienne est refusée', () => {
    const plan = planChange({ table: 'orbit_events', row: { id: 'e1', title: 'x', updated_at: '2026-11-30T09:00:00.000Z' } }, dbEvent(), ctx());
    expect(plan.result).toBe('stale');
  });

  it('ramène un updated_at futur à l’heure serveur', () => {
    const plan = planChange({ table: 'orbit_events', row: { ...row, updated_at: '2030-01-01T00:00:00.000Z' } }, null, ctx());
    expect(plan.result === 'ok' && plan.row.updated_at).toBe(NOW);
  });

  it('valide les colonnes', () => {
    const bad = [
      { ...row, title: '  ' },
      { ...row, starts_at: 'demain' },
      { ...row, recurrence: 'monthly' },
      { ...row, reminder_minutes_before: ['30'] },
      { ...row, all_day: 'oui' },
      { ...row, color: 'rouge' },
      { id: 'e3', title: 'Sans date', updated_at: NOW },
      { ...row, updated_at: undefined },
    ];
    for (const r of bad) expect(planChange({ table: 'orbit_events', row: r }, null, ctx()).result).toBe('rejected');
  });

  it('refuse une ligne d’un autre espace', () => {
    expect(planChange({ table: 'orbit_events', row: { id: 'e1', title: 'x', updated_at: NOW } }, dbEvent({ household_id: 'h2' }), ctx()).result).toBe(
      'rejected',
    );
  });
});

describe('planChange — journal, dépenses, tâches', () => {
  it('seul·e l’auteur·ice modifie sa note', () => {
    const existing: DbRow = {
      id: 'j1',
      household_id: 'h1',
      author_id: 'p1',
      content: 'Coucou',
      created_at: NOW,
      updated_at: '2026-12-01T10:00:00.000Z',
      deleted_at: null,
    };
    const change = { table: 'orbit_journal_entries', row: { id: 'j1', deleted_at: NOW, updated_at: NOW } };
    expect(planChange(change, existing, ctx('owner')).result).toBe('rejected');
    expect(planChange(change, existing, ctx('partner', 'p1')).result).toBe('ok');
  });

  it('dépense : montant positif arrondi au centime', () => {
    const base = { id: 'x1', description: 'Courses', paid_by: 'me', spent_at: '2026-12-01', updated_at: NOW };
    const ok = planChange({ table: 'orbit_expenses', row: { ...base, amount: 12.345 } }, null, ctx());
    expect(ok.result === 'ok' && ok.row.amount).toBe(12.35);
    expect(planChange({ table: 'orbit_expenses', row: { ...base, amount: -3 } }, null, ctx()).result).toBe('rejected');
  });

  it('tâche : récurrence et jour d’ancrage', () => {
    const base = { id: 't1', title: 'Loyer', recurrence: 'monthly', recurrence_interval: 1, recurrence_day: 31, done: false, updated_at: NOW };
    expect(planChange({ table: 'orbit_tasks', row: base }, null, ctx()).result).toBe('ok');
    expect(planChange({ table: 'orbit_tasks', row: { ...base, recurrence_day: 32 } }, null, ctx()).result).toBe('rejected');
  });
});

describe('utilitaires', () => {
  it('rowKey', () => {
    expect(rowKey({ table: 'orbit_tasks', row: { id: 'abc-1' } })).toBe('abc-1');
    expect(rowKey({ table: 'cycle_days', row: { id: 'x' } })).toBeNull();
    expect(rowKey({ table: 'orbit_tasks', row: { id: 'a b' } })).toBeNull();
  });

  it('toApiRow renvoie couple_id, booléens et tableaux', () => {
    const api = toApiRow(dbEvent({ all_day: 1 }));
    expect(api.couple_id).toBe('h1');
    expect(api.all_day).toBe(true);
    expect(api.reminder_minutes_before).toEqual([60]);
    expect('rev' in api || 'household_id' in api).toBe(false);
  });

  it('upsert conditionnel sur updated_at et l’espace', () => {
    expect(upsertSql('orbit_events')).toContain(
      'WHERE orbit_events.updated_at <= excluded.updated_at AND orbit_events.household_id = excluded.household_id',
    );
  });
});
