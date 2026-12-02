-- Schéma Orbit sur D1 (remplace les tables orbit_* du projet Supabase partagé
-- avec Wenn, qui reste en place sans être modifié).
--
-- Un espace (household = ancien « couple ») a une titulaire (owner) et au plus
-- un·e partenaire (partner) ; les deux lisent et écrivent tout. Chaque appareil
-- appairé appartient à un membre et s'authentifie avec un jeton aléatoire
-- (seul son SHA-256 est stocké). Ids repris de Supabase (espace = couples.id,
-- membre = id de compte) : copie locale et file d'attente restent valables.
--
-- Sync last-write-wins : updated_at (ISO 8601 UTC, posé par l'appareil qui
-- modifie, borné à l'heure serveur) arbitre les conflits ; deleted_at =
-- suppression douce ; rev = révision serveur (compteur global sync_state.rev)
-- servant de curseur au pull.

CREATE TABLE households (
  id TEXT PRIMARY KEY,
  name TEXT NOT NULL,
  together_since TEXT,
  created_at TEXT NOT NULL,
  updated_at TEXT NOT NULL
);

CREATE TABLE members (
  id TEXT PRIMARY KEY,
  household_id TEXT NOT NULL,
  role TEXT NOT NULL CHECK (role IN ('owner', 'partner')),
  created_at TEXT NOT NULL
);
CREATE INDEX idx_members_household ON members(household_id);
CREATE UNIQUE INDEX idx_members_one_owner ON members(household_id) WHERE role = 'owner';
CREATE UNIQUE INDEX idx_members_one_partner ON members(household_id) WHERE role = 'partner';

CREATE TABLE devices (
  id TEXT PRIMARY KEY,
  member_id TEXT NOT NULL,
  household_id TEXT NOT NULL,
  token_hash TEXT NOT NULL UNIQUE,
  fcm_token TEXT,
  created_at TEXT NOT NULL,
  last_seen_at TEXT
);
CREATE INDEX idx_devices_household ON devices(household_id);
CREATE INDEX idx_devices_member ON devices(member_id);

-- Code à 6 chiffres à usage unique. member_id NULL : rattache au/à la
-- partenaire de l'espace (créé·e si absent·e) ; renseigné : rattache
-- l'appareil à ce membre (autre appareil de la même personne, ou code de
-- récupération de la migration Supabase).
CREATE TABLE pairing_codes (
  code TEXT PRIMARY KEY,
  household_id TEXT NOT NULL,
  member_id TEXT,
  expires_at INTEGER NOT NULL
);
CREATE INDEX idx_pairing_codes_household ON pairing_codes(household_id);

-- Essais de code ratés, par IP (anti force brute).
CREATE TABLE pair_attempts (
  ip TEXT NOT NULL,
  at INTEGER NOT NULL
);
CREATE INDEX idx_pair_attempts_ip ON pair_attempts(ip, at);

CREATE TABLE sync_state (
  id INTEGER PRIMARY KEY CHECK (id = 1),
  rev INTEGER NOT NULL
);
INSERT INTO sync_state (id, rev) VALUES (1, 0);

CREATE TABLE orbit_events (
  id TEXT PRIMARY KEY,
  household_id TEXT NOT NULL,
  title TEXT NOT NULL,
  description TEXT,
  location TEXT,
  category TEXT NOT NULL DEFAULT 'Autre',
  color TEXT,
  starts_at TEXT NOT NULL,
  ends_at TEXT,
  all_day INTEGER NOT NULL DEFAULT 0,
  reminder_minutes_before TEXT NOT NULL DEFAULT '[]',
  assigned_to TEXT,
  recurrence TEXT NOT NULL DEFAULT 'none',
  created_by TEXT,
  created_at TEXT NOT NULL,
  updated_at TEXT NOT NULL,
  deleted_at TEXT,
  rev INTEGER NOT NULL
);
CREATE INDEX idx_orbit_events_household_rev ON orbit_events(household_id, rev);

CREATE TABLE orbit_tasks (
  id TEXT PRIMARY KEY,
  household_id TEXT NOT NULL,
  title TEXT NOT NULL,
  notes TEXT,
  assigned_to TEXT,
  due_date TEXT,
  recurrence TEXT NOT NULL DEFAULT 'none',
  recurrence_interval INTEGER NOT NULL DEFAULT 1,
  recurrence_day INTEGER,
  done INTEGER NOT NULL DEFAULT 0,
  done_at TEXT,
  created_by TEXT,
  created_at TEXT NOT NULL,
  updated_at TEXT NOT NULL,
  deleted_at TEXT,
  rev INTEGER NOT NULL
);
CREATE INDEX idx_orbit_tasks_household_rev ON orbit_tasks(household_id, rev);

CREATE TABLE orbit_journal_entries (
  id TEXT PRIMARY KEY,
  household_id TEXT NOT NULL,
  author_id TEXT,
  content TEXT NOT NULL,
  created_at TEXT NOT NULL,
  updated_at TEXT NOT NULL,
  deleted_at TEXT,
  rev INTEGER NOT NULL
);
CREATE INDEX idx_orbit_journal_household_rev ON orbit_journal_entries(household_id, rev);

CREATE TABLE orbit_expenses (
  id TEXT PRIMARY KEY,
  household_id TEXT NOT NULL,
  description TEXT NOT NULL,
  amount REAL NOT NULL,
  category TEXT NOT NULL DEFAULT 'autre',
  paid_by TEXT NOT NULL,
  spent_at TEXT NOT NULL,
  created_by TEXT,
  created_at TEXT NOT NULL,
  updated_at TEXT NOT NULL,
  deleted_at TEXT,
  rev INTEGER NOT NULL
);
CREATE INDEX idx_orbit_expenses_household_rev ON orbit_expenses(household_id, rev);

CREATE TABLE orbit_event_categories (
  id TEXT PRIMARY KEY,
  household_id TEXT NOT NULL,
  name TEXT NOT NULL,
  color TEXT NOT NULL,
  created_at TEXT NOT NULL,
  updated_at TEXT NOT NULL,
  deleted_at TEXT,
  rev INTEGER NOT NULL
);
CREATE INDEX idx_orbit_categories_household_rev ON orbit_event_categories(household_id, rev);
