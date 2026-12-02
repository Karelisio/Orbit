# Orbit

Calendrier de couple : événements partagés, tâches, budget, journal et un
mini-widget de cycle (lecture seule, via l'API de l'app **Wenn**). Deux
téléphones appairés par code, synchronisation via un Cloudflare Worker + D1
(push FCM), empaqueté en app Android avec Capacitor.

## Stack

- React + TypeScript + Vite, `HashRouter` (nécessaire pour Capacitor : pas de
  serveur pour gérer les routes côté fichier `file://`).
- Capacitor 7 (Android + iOS). Android est la plateforme visée en priorité.
- Backend : Cloudflare Worker `orbit-api` + D1 `orbit-db` (`worker/`), même
  modèle que Wenn et Mago ; push FCM (projet Firebase de Wenn). Plus de
  Supabase depuis la v1.1.0 (le projet et ses tables restent, figés).
- `@capacitor/local-notifications` pour les rappels d'événements, fiables même
  app fermée (AlarmManager natif, pas un timer JS).
- Material Design 3 / Material You (thème dynamique à partir du fond d'écran
  Android, ou d'une image choisie sur iOS/web).
- CI/CD : GitHub Actions build + signe l'APK à chaque push sur `main`, puis
  publie une Release GitHub taguée (voir plus bas).

## Repo map

```
src/
  context/     AuthContext (appareil appairé : jeton Bearer local),
               CoupleContext (espace, sync, push FCM), ThemeModeContext, PreferencesContext (préférences
               par appareil : sections d'accueil, onglets, règles dans le
               calendrier et le widget, texte des widgets, couleurs)
  hooks/       useRealtimeCollection (lignes d'une table depuis le moteur
               de sync), useEvents, useTasks, useJournal, useExpenses,
               useEventCategories, useWennCycle / useCycleStatus /
               useCyclePeriodDays (résumé du cycle lu dans Wenn)
  pages/       Home (dashboard), Calendar, Tasks, Budget, Journal, Settings,
               Login (créer l'espace ou saisir un code à 6 chiffres)
  components/  BottomNav, TogetherCounter, CycleWidget, EventSheet,
               TaskSheet, ExpenseSheet, Toast, WidgetSync (pousse les
               données vers les widgets Android)
  lib/         api (client du Worker), syncEngine + syncState (copie
               serveur, file hors ligne, LWW), push (FCM), wennCycle +
               cycleSummary (lien Wenn, phase recalculée hors ligne),
               materialYou, dynamicColor, wallpaperColor, notifications,
               balances (budget partagé, en centimes), taskRecurrence,
               togetherSince, widgetSync + widgetLabels, localData,
               localDate, toast, appUpdate (mise à jour in-app), crashLog,
               deepLink

android/app/src/main/java/io/karelisio/orbit/
  MainActivity.java              enregistre les plugins Capacitor custom
  DynamicColorPlugin.java        couleurs système dynamiques (Android 12+)
  WallpaperColorPlugin.java      couleur dominante du fond d'écran (avant Android 12)
  ApkInstallerPlugin.java        lance l'installeur système pour l'APK téléchargé
  CrashLogPlugin.java            garde la dernière fermeture brutale (Réglages)
  WidgetDataPlugin.java          pont JS -> widgets (SharedPreferences + refresh)
  OrbitWidgetPrefs.java          clés SharedPreferences partagées
  OrbitWidgetTheme.java          couleurs et taille du texte des widgets
  OrbitWidgetLabels.java         libellés relatifs recalculés à chaque rendu
  OrbitCalendarWidgetProvider.java  widget mini calendrier du mois
  OrbitTasksWidgetProvider.java     widget "tâches en attente"
  OrbitCombinedWidgetProvider.java  widget "Fusion" : événement + tâches + journal
  OrbitJournalWidgetProvider.java   widget dernière note du journal

worker/               Worker orbit-api : src/index.ts (routes), sync.ts (règles
                      par table), fcm.ts, migrations/ (D1), test/ (vitest),
                      scripts/migrate-from-supabase.sql (migration unique)
supabase/schema.sql   ancien schéma (historique, plus utilisé)
```

## Widgets Android (quatre, au choix dans le sélecteur de widgets)

Calendrier, Tâches, Fusion (événement + tâches + journal) et Journal lisent
les mêmes `SharedPreferences` (`OrbitWidgetPrefs`), écrites par
`WidgetDataPlugin.update()` côté natif, appelé depuis `WidgetSync.tsx`
(monté dans `AppShell`) à chaque changement de données. Le widget
"Calendrier" construit une vraie mini-grille du mois en vues natives (une
case par jour : jour du jour surligné, pastilles d'événements, points de
tâches et de règles — plein si enregistrées, contour si prévues). Les
libellés relatifs (« Demain à 10:00 », « Hier ») sont recalculés à chaque
rendu à partir de dates absolues (`OrbitWidgetLabels`). Toute nouvelle
donnée à exposer à un widget suit le même chemin que sur Wenn : calculer
dans `WidgetSync.tsx` → ajouter un champ à `WidgetDataPlugin.update()`
(JS + Java) → lire depuis `SharedPreferences` dans le(s)
`AppWidgetProvider`.

## Mise à jour in-app

`Réglages → Mises à jour` vérifie la dernière Release GitHub du dépôt Orbit
et propose de l'installer directement (même mécanisme CORS/`CapacitorHttp`
que sur Wenn, voir `src/lib/appUpdate.ts`).

## Backend : Worker `orbit-api` + D1 `orbit-db`

- **Appairage** : la titulaire crée l'espace (`POST /pair/create`), puis
  génère un code à 6 chiffres (10 min, usage unique) que l'autre saisit
  (`/pair/join`). Réglages permet aussi de relier un autre de ses téléphones.
  Chaque appareil reçoit un jeton Bearer aléatoire ; le Worker n'en garde que
  le SHA-256. Anti-force-brute par IP.
- **Sync** (`POST /sync`) : file d'écritures locale (hors ligne), dernière
  écriture gagnante sur `updated_at` (borné à l'heure du serveur),
  suppressions douces (`deleted_at`), curseur global `rev` pour le pull. Push
  FCM data `{type:"sync"}` aux autres appareils de l'espace.
- **Données personnelles** : chaque requête est vérifiée par jeton, les logs
  du Worker ne contiennent que route, statut et table, CORS limité aux
  origines de l'app.
- « Supprimer l'espace » (titulaire) efface uniquement les données Orbit de D1.
- Migrations : `worker/migrations/*.sql`, appliquées par
  `.github/workflows/worker-deploy.yml` (`wrangler d1 migrations apply`, puis
  déploiement, seulement sur `main`). Secrets : `CLOUDFLARE_API_TOKEN`,
  `FCM_SERVICE_ACCOUNT` (même compte de service que Wenn).

```bash
cd worker && npm install
npx tsc --noEmit && npx vitest run
npx wrangler dev        # Worker local (D1 locale)
```

## Cycle : API de Wenn (lecture seule)

La titulaire génère dans Wenn → Réglages → « Lier à Orbit » un jeton `orb_…`,
collé dans Orbit → Réglages → Wenn (gardé sur ce téléphone). Orbit lit
`GET /orbit/summary` à l'ouverture, au retour au premier plan et sur push
`{type:"cycle"}` (jeton FCM enregistré par `POST /orbit/register`) ; le
résumé est mis en cache et la phase recalculée hors ligne. 401 → cache vidé,
« Relier à Wenn » ; 403 → jeton utilisé sur une mauvaise route.

## Développement

```bash
npm install
npm run dev            # VITE_API_URL facultatif (.env.example)
```

```bash
npm run build       # build web (tsc + vite)
npm run cap:sync    # copie le build dans android/ et synchronise les plugins
npm run check       # types + tests de la logique pure (soldes, prédiction et phase
                    # du cycle, sync hors ligne, occurrences d'événements, récurrence des tâches,
                    # libellés des widgets...) — nécessite Node 22+ ; à lancer
                    # aussi avec TZ=Europe/Paris et TZ=America/Montreal
```

`scripts/smoke-test.ts` fige notamment le **sens du solde du budget** (qui doit
combien à qui) : une inversion de signe y est passée inaperçue une fois, le test
sert de garde-fou.

## CI/CD & signature Android

Le workflow `.github/workflows/build-android.yml`, à chaque push sur `main`
(une exécution à la fois) :
1. calcule la prochaine version (dernier tag `vX.Y.Z` + 1 patch, ou
   `VERSION` s'il est plus haut — saut de mineur —, sans rien pousser) ; `versionCode` = X × 1 000 000 + Y × 1 000 + Z,
2. extrait les notes de la section `## Non publié` de `CHANGELOG.md`
   (`scripts/archive-changelog.cjs notes`, « Corrections et améliorations
   internes. » si elle est vide),
3. `npm run check` (types + tests, Node 22), `google-services.json` décodé
   depuis `GOOGLE_SERVICES_JSON` (sinon pas de push), build du frontend
   React, `npx cap sync android`,
4. s'arrête avec un message clair si un secret de signature manque (sinon
   Gradle produirait un APK non signé), décode `ANDROID_KEYSTORE_BASE64` et
   build l'APK release signé (`ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`,
   `ANDROID_KEY_PASSWORD`), publié aussi en artifact GitHub Actions,
5. seulement alors, crée la Release GitHub et son tag sur le commit construit,
   avec ces notes (affichées dans Réglages > Mises à jour côté app),
6. archive `## Non publié` sous `## vX.Y.Z — DATE` et repousse ce commit
   « Changelog : vX.Y.Z » sur `main` (refait sur la pointe de `main` si elle a
   bougé entre-temps).

Un build raté ne laisse ni tag ni notes archivées. Lancé sur une autre
branche (workflow_dispatch), il ne fait que construire l'APK (versionName
`X.Y.Z-dev.<sha>`), sans tag, release ni push. Un tag `v*` poussé à la main
publie la Release de ce tag, sans archivage.

**Avant de commiter un changement visible par l'utilisatrice**, ajouter une
puce sous `## Non publié` dans `CHANGELOG.md`. Comme la CI repousse un commit
sur `main` après chaque release, penser à `git fetch origin main` avant tout
nouveau push sur `main` dans la même session pour éviter un conflit sur ce
fichier (même piège que sur Wenn).

### Générer le keystore de signature (une fois)

```bash
keytool -genkeypair -v -keystore orbit-release.keystore \
  -alias orbit -keyalg RSA -keysize 2048 -validity 10000
base64 -w0 orbit-release.keystore > orbit-release.keystore.base64
```

### Secrets GitHub à configurer (Settings → Secrets and variables → Actions)

| Secret | Description |
| --- | --- |
| `GOOGLE_SERVICES_JSON` | `google-services.json` (app `io.karelisio.orbit` du projet Firebase de Wenn), en base64 |
| `FCM_SERVICE_ACCOUNT` | Compte de service Firebase (JSON), poussé en secret du Worker |
| `CLOUDFLARE_API_TOKEN` | Déploiement du Worker et migrations D1 |
| `ANDROID_KEYSTORE_BASE64` | Contenu de `orbit-release.keystore.base64` |
| `ANDROID_KEYSTORE_PASSWORD` | Mot de passe du keystore |
| `ANDROID_KEY_ALIAS` | Alias de la clé (`orbit` dans l'exemple ci-dessus) |
| `ANDROID_KEY_PASSWORD` | Mot de passe de la clé |

Garder le même keystore entre les versions est indispensable pour que les
mises à jour s'installent sans désinstallation préalable.

## Modèle de données / comptes

- Deux membres par espace : la titulaire (`owner`) et le/la partenaire
  (`partner`), plusieurs appareils possibles par membre.
- Partage **total et symétrique** : les deux membres créent, modifient ou
  suppriment n'importe quel événement/tâche/dépense ; une note du journal ne
  se modifie que par son autrice ou auteur.
- Conflits : dernière écriture gagnante (`updated_at`), suffisant à deux.
- Rappels d'événements : jusqu'à plusieurs rappels par événement (15 min / 1 h
  / 1 jour avant, ou personnalisés), notifications locales natives que
  chaque téléphone resynchronise sur la liste partagée à chaque changement
  (y compris ceux faits par l'autre), anniversaires compris.
