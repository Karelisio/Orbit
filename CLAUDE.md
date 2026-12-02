# CLAUDE.md — Orbit (appli Android native + Worker Cloudflare)

Calendrier de couple (Duo uniquement) pour un couple réel : la **titulaire** (`owner`, la copine, cycle suivi dans Wenn) et le **partenaire** (`partner`, l'utilisateur). Utilisateur non technique, relaie des retours/captures. **Toujours répondre en français, court et direct.** `app/` : Kotlin + Compose (module `:app`, Gradle à la racine). `worker/` : Worker `orbit-api` + D1 `orbit-db` + push FCM (projet Firebase de Wenn `wenn-a4925`). Pas de sur-ingénierie : solution la plus directe.

## Standards
- Kotlin, Compose, Material 3 Expressive (compileSdk 37.2 exigé par material3 1.5 ; targetSdk 36 ; minSdk 26). Libs dans `gradle/libs.versions.toml`.
- DI manuelle : `data/AppContainer.kt` (`by lazy`), accès `(context.applicationContext as OrbitApp).container`. Aucune lib DI.
- Logique pure hors Android (`logic/`, SyncEngine, SyncQueue, Rules, WidgetModel, PushPolicy, UpdatePolicy, ReminderDiff…) + tests JVM dans `app/src/test` (fakes : `data/Fakes.kt`). Pas de test instrumenté.
- Lint sans baseline. Room : schémas exportés dans `app/schemas/` (version 1 ; tout changement = migration Room).
- Tout chemin exécuté en arrière-plan (FCM, widgets, WorkManager, alarmes, récepteurs) est enveloppé dans `try/catch` (rethrow `CancellationException`) : une exception fermerait l'appli.

## Commandes
- `export ANDROID_HOME=$HOME/android-sdk` puis `./gradlew --init-script <scratchpad>/mirror.init.gradle.kts assembleDebug assembleRelease lint testDebugUnitTest` (le miroir contourne les 429 de Maven Central ; plateforme `platforms;android-37.2` via `sdkmanager`).
- Tests en Europe/Paris par défaut, puis `./gradlew testDebugUnitTest -PtestTz=America/Montreal --rerun-tasks`.
- Worker : `cd worker && npm ci && npx tsc --noEmit && npx vitest run`.

## Architecture (`app/src/main/java/io/karelisio/orbit/`)
- `data/` : `model` (entités Room = colonnes du Worker, `SyncTable`), `db` (Room, DAO, `RoomSyncStore`), `api` (OkHttp, Bearer), `sync` (`SyncQueue`, `SyncEngine`, `SyncManager`, `SyncTriggers`, `SyncScheduler`/`SyncWorker`), `repo` (`OrbitRepository` : écriture = Room + file dans une transaction ; `Rules.kt`), `prefs` (session, espace, réglages de l'appareil, image de thème, jeton Wenn), `legacy` (reprise 1.1.x).
- `logic/` (occurrences, budget en centimes, récurrence, cycle, libellés), `push/`, `reminders/`, `wenn/`, `widget/` (Glance), `update/` (MAJ in-app), `deeplink/`, `crash/`, `system/`, `ui/` (écrans + `theme/`, `navigation/`, `components/`).

## Contrat de sync (le Worker l'impose, `worker/src/sync.ts`)
- `POST /sync {since, changes}` par lots de 200 (`SyncEngine.MAX_BATCH`), boucle tant qu'il en reste ; réponse `results`/`reasons`, `conflicts`, `rows`, `cursor`, `space`. LWW sur `updated_at` côté Worker ; suppression douce (`deleted_at`).
- File ordonnée : nouvelle version d'une ligne en file = remplacée sur place (même `seq`) ; `removeIfUnchanged` ne retire que la version envoyée. Toute entrée envoyée quitte la file, même refusée (journal d'erreurs) ; ligne refusée hors `conflicts` → copie locale supprimée. Une ligne serveur n'écrase jamais une ligne encore en file.
- 401 → `SessionStore.wipeLocal()` (base, espace, alarmes, WorkManager, widgets, jeton FCM) → appairage. Réponse arrivée après changement de session ignorée.
- Déclencheurs : lancement/premier plan/appairage puis toutes les 60 s appli visible, retour réseau, push FCM `{type:"sync"}` ; WorkManager appli fermée. Push `{type:"cycle"}` (Wenn) → relecture du résumé.

## Pièges à NE PAS régresser
- **Noms des 4 récepteurs de widgets inchangés** (`io.karelisio.orbit.Orbit{Calendar,Tasks,Combined,Journal}WidgetProvider`, `OrbitWidgetReceivers.kt`) : le lanceur lie chaque widget posé à ce nom ; renommé = widgets supprimés.
- Un rendu de widget qui plante ne doit jamais fermer l'appli (récepteurs et Glance dans le processus de l'appli : `catch (Throwable)`).
- Une date `aaaa-mm-jj` est une `LocalDate` (jamais un instant UTC : la veille à l'ouest de Greenwich). Une date reçue de l'extérieur (lien) est validée avant usage.
- Worker déployé **avant** l'APK qui s'en sert. Nouvelle colonne = migration D1 `worker/migrations/000N_*.sql` + `SPECS` de `sync.ts` + entité Room + migration Room.
- Lien profond `io.karelisio.orbit://calendar?date=…` : à traiter au démarrage à froid (`onCreate`) ET à chaud (`onNewIntent`, `singleTask`).
- Qualificatifs : `values-v31` ne vaut qu'en clair ; le dynamique Android 12+ en sombre exige `values-night-v31`.
- Alarmes exactes : la permission du manifeste ne suffit pas, l'utilisatrice doit accorder le réglage système « Alarmes et rappels » (sinon Doze reporte les rappels). Icône de notif = silhouette blanche plate.
- Cycle de la copine **uniquement via l'API de Wenn** (jeton `orb_…`, `/orbit/summary`, `/orbit/register`) ; jamais `cycle_days`/`partner_notes`.
- **Supabase figé** : ne jamais y écrire ni le supprimer (historique dans `supabase/`).
- Honor/MagicOS : batterie sans restriction + gestionnaire de démarrage, sinon sync, widgets et rappels retardés.
- Validation réelle = CI verte + test sur le téléphone : annonce ce qui reste à confirmer sur appareil.

## Workflow Git/CI
- Branche de travail indiquée par la session, jamais de commit direct sur `main`. Commits sans mention de modèle Claude (attribution en lignes `Co-Authored-By`/`Claude-Session` en fin de message).
- Changement visible → puce orientée utilisatrice sous `## Non publié` de `CHANGELOG.md`. Release = push sur `main` dont le tag `v<VERSION>` n'existe pas : **monter `VERSION`** pour publier ; `versionCode` = majeur × 1 000 000 + mineur × 1 000 + patch. La CI archive ensuite `## Non publié` en `## vX.Y.Z — date` sur `main` (`scripts/archive-changelog.cjs`).
- Avant `main` : `build-android.yml` vert sur la branche (`gh api -X POST repos/karelisio/orbit/actions/workflows/build-android.yml/dispatches -f ref=<branche>`).
- `git fetch origin main` ; si la CI a archivé le changelog : `git merge origin/main --no-edit`, garder les puces locales de `## Non publié` suivies du `## vX.Y.Z` entrant, revérifier, puis `git push origin <branche>` et `git push origin <branche>:main`.
- `worker-deploy.yml` : tests, puis sur `main` migrations D1 + déploiement + secret `FCM_SERVICE_ACCOUNT`.
