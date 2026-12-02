-- Migration Supabase -> D1 (orbit-db), relançable.
--
-- 1. Exécuter cette requête (lecture seule : un simple SELECT) sur le projet
--    Supabase partagé (SQL editor, ou connecteur Supabase).
-- 2. Exécuter le texte obtenu (colonne "sql") sur orbit-db :
--    connecteur Cloudflare (d1_database_query) ou
--    npx wrangler d1 execute orbit-db --remote --file=<fichier>.
--
-- Mêmes ids qu'avant (espace = couples.id, membre = id de compte) ; une ligne
-- déjà présente n'est remplacée que si la version Supabase est plus récente
-- (updated_at), et reçoit alors une nouvelle révision (rev) pour repartir vers
-- les téléphones. Seules les tables d'Orbit sont lues : jamais cycle_days ni
-- partner_notes (Wenn), et de couples seulement id, name, together_since,
-- owner_id, partner_id, created_at.

with
iso as (
  select 'YYYY-MM-DD"T"HH24:MI:SS.MS"Z"'::text as fmt
),
c as (
  select id, name, together_since, owner_id, partner_id,
    to_char(created_at at time zone 'UTC', (select fmt from iso)) as created_at
  from public.couples
  where id in (
    select couple_id from public.orbit_events union select couple_id from public.orbit_tasks
    union select couple_id from public.orbit_journal_entries union select couple_id from public.orbit_expenses
    union select couple_id from public.orbit_event_categories
  )
),
stmts as (
  select 0 as ord, 'UPDATE sync_state SET rev = rev + 1 WHERE id = 1;' as s
  union all
  select 1, 'INSERT INTO households (id, name, together_since, created_at, updated_at) VALUES '
    || string_agg(format('(%L, %L, %s, %L, %L)', id, name, quote_nullable(together_since::text), created_at, created_at), ', ')
    || ' ON CONFLICT(id) DO NOTHING;'
  from c
  union all
  select 2, 'INSERT INTO members (id, household_id, role, created_at) VALUES '
    || string_agg(format('(%L, %L, %L, %L)', m.member_id, m.household_id, m.role, m.created_at), ', ')
    || ' ON CONFLICT(id) DO NOTHING;'
  from (
    select owner_id as member_id, id as household_id, 'owner' as role, created_at from c where owner_id is not null
    union all
    select partner_id, id, 'partner', created_at from c where partner_id is not null
  ) m
  union all
  select 3, 'INSERT INTO orbit_events (id, household_id, title, description, location, category, color, starts_at, ends_at, all_day, reminder_minutes_before, assigned_to, recurrence, created_by, created_at, updated_at, deleted_at, rev) VALUES '
    || string_agg(format('(%L, %L, %L, %s, %s, %L, %s, %L, %s, %s, %L, %s, %L, %s, %L, %L, NULL, (SELECT rev FROM sync_state WHERE id = 1))',
      e.id, e.couple_id, e.title, quote_nullable(e.description), quote_nullable(e.location), coalesce(e.category, 'Autre'), quote_nullable(e.color),
      to_char(e.starts_at at time zone 'UTC', (select fmt from iso)),
      quote_nullable(to_char(e.ends_at at time zone 'UTC', (select fmt from iso))),
      case when e.all_day then 1 else 0 end,
      coalesce(array_to_json(e.reminder_minutes_before)::text, '[]'),
      quote_nullable(e.assigned_to::text), coalesce(e.recurrence, 'none'), quote_nullable(e.created_by::text),
      to_char(e.created_at at time zone 'UTC', (select fmt from iso)),
      to_char(coalesce(e.updated_at, e.created_at) at time zone 'UTC', (select fmt from iso))), ', ')
    || ' ON CONFLICT(id) DO UPDATE SET title = excluded.title, description = excluded.description, location = excluded.location, '
    || 'category = excluded.category, color = excluded.color, starts_at = excluded.starts_at, ends_at = excluded.ends_at, all_day = excluded.all_day, '
    || 'reminder_minutes_before = excluded.reminder_minutes_before, assigned_to = excluded.assigned_to, recurrence = excluded.recurrence, '
    || 'updated_at = excluded.updated_at, rev = excluded.rev WHERE excluded.updated_at > orbit_events.updated_at;'
  from public.orbit_events e where e.couple_id in (select id from c)
  union all
  select 4, 'INSERT INTO orbit_tasks (id, household_id, title, notes, assigned_to, due_date, recurrence, recurrence_interval, recurrence_day, done, done_at, created_by, created_at, updated_at, deleted_at, rev) VALUES '
    || string_agg(format('(%L, %L, %L, %s, %s, %s, %L, %s, %s, %s, %s, %s, %L, %L, NULL, (SELECT rev FROM sync_state WHERE id = 1))',
      k.id, k.couple_id, k.title, quote_nullable(k.notes), quote_nullable(k.assigned_to::text), quote_nullable(k.due_date::text),
      coalesce(k.recurrence, 'none'), coalesce(k.recurrence_interval, 1), coalesce(k.recurrence_day::text, 'NULL'),
      case when k.done then 1 else 0 end,
      quote_nullable(to_char(k.done_at at time zone 'UTC', (select fmt from iso))),
      quote_nullable(k.created_by::text),
      to_char(k.created_at at time zone 'UTC', (select fmt from iso)),
      to_char(coalesce(k.updated_at, k.created_at) at time zone 'UTC', (select fmt from iso))), ', ')
    || ' ON CONFLICT(id) DO UPDATE SET title = excluded.title, notes = excluded.notes, assigned_to = excluded.assigned_to, due_date = excluded.due_date, '
    || 'recurrence = excluded.recurrence, recurrence_interval = excluded.recurrence_interval, recurrence_day = excluded.recurrence_day, '
    || 'done = excluded.done, done_at = excluded.done_at, updated_at = excluded.updated_at, rev = excluded.rev '
    || 'WHERE excluded.updated_at > orbit_tasks.updated_at;'
  from public.orbit_tasks k where k.couple_id in (select id from c)
  union all
  select 5, 'INSERT INTO orbit_journal_entries (id, household_id, author_id, content, created_at, updated_at, deleted_at, rev) VALUES '
    || string_agg(format('(%L, %L, %s, %L, %L, %L, NULL, (SELECT rev FROM sync_state WHERE id = 1))',
      j.id, j.couple_id, quote_nullable(j.author_id::text), j.content,
      to_char(j.created_at at time zone 'UTC', (select fmt from iso)),
      to_char(coalesce(j.updated_at, j.created_at) at time zone 'UTC', (select fmt from iso))), ', ')
    || ' ON CONFLICT(id) DO UPDATE SET content = excluded.content, updated_at = excluded.updated_at, rev = excluded.rev '
    || 'WHERE excluded.updated_at > orbit_journal_entries.updated_at;'
  from public.orbit_journal_entries j where j.couple_id in (select id from c)
  union all
  -- Dépenses et catégories : pas d'updated_at côté Supabase (updated_at = created_at).
  select 6, 'INSERT INTO orbit_expenses (id, household_id, description, amount, category, paid_by, spent_at, created_by, created_at, updated_at, deleted_at, rev) VALUES '
    || string_agg(format('(%L, %L, %L, %s, %L, %L, %L, %s, %L, %L, NULL, (SELECT rev FROM sync_state WHERE id = 1))',
      x.id, x.couple_id, x.description, x.amount::text, coalesce(x.category, 'autre'), x.paid_by, x.spent_at::text, quote_nullable(x.created_by::text),
      to_char(x.created_at at time zone 'UTC', (select fmt from iso)),
      to_char(x.created_at at time zone 'UTC', (select fmt from iso))), ', ')
    || ' ON CONFLICT(id) DO NOTHING;'
  from public.orbit_expenses x where x.couple_id in (select id from c)
  union all
  select 7, 'INSERT INTO orbit_event_categories (id, household_id, name, color, created_at, updated_at, deleted_at, rev) VALUES '
    || string_agg(format('(%L, %L, %L, %L, %L, %L, NULL, (SELECT rev FROM sync_state WHERE id = 1))',
      g.id, g.couple_id, g.name, g.color,
      to_char(g.created_at at time zone 'UTC', (select fmt from iso)),
      to_char(g.created_at at time zone 'UTC', (select fmt from iso))), ', ')
    || ' ON CONFLICT(id) DO NOTHING;'
  from public.orbit_event_categories g where g.couple_id in (select id from c)
)
-- Une table vide donne NULL (ignoré par string_agg).
select string_agg(s, E'\n' order by ord) as sql from stmts;
