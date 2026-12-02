# Orbit

Calendrier de couple pour Android : événements partagés, tâches, budget,
journal, et un résumé du cycle lu dans l'appli **Wenn** (lecture seule). Deux
téléphones appairés par code à 6 chiffres, synchronisés hors ligne via un
Worker Cloudflare. Depuis la 2.0, appli native Kotlin (l'ancienne version
React + Capacitor a été retirée du dépôt).

## Stack

- **Appli** (`app/`, Gradle à la racine) : Kotlin, Jetpack Compose,
  Material 3 Expressive (couleurs dynamiques Material You), Room (copie locale
  + file hors ligne), WorkManager (sync en arrière-plan), Glance (4 widgets),
  FCM (push « sync » du Worker et « cycle » de Wenn), AlarmManager (rappels
  exacts). compileSdk 37.2, targetSdk 36, minSdk 26.
- **Serveur** (`worker/`) : Worker Cloudflare `orbit-api` + D1 `orbit-db`,
  push FCM via le projet Firebase de Wenn.
- **Cycle** : API de Wenn (`GET /orbit/summary`, jeton `orb_…` collé dans
  Réglages). Jamais lu dans une base.
- `supabase/` : ancien schéma, historique seulement (projet figé).

## Paquets (`app/src/main/java/io/karelisio/orbit/`)

```
MainActivity, OrbitApp        activité unique (liens profonds), Application
OrbitWidgetReceivers.kt       récepteurs des 4 widgets (noms figés, voir CLAUDE.md)
crash/                        capture des fermetures brutales (affichées dans Réglages)
data/AppContainer.kt          DI manuelle
data/api/                     client OkHttp du Worker (Bearer) + modèles
data/db/                      Room : entités, DAO, RoomSyncStore
data/model/                   entités = colonnes du Worker, SyncTable, JSON
data/sync/                    SyncQueue, SyncEngine, SyncManager, déclencheurs, WorkManager
data/repo/                    OrbitRepository (écriture = Room + file) et Rules (pur)
data/prefs/                   session, espace, réglages de l'appareil, image de thème, jeton Wenn
data/legacy/                  reprise de l'appli 1.1.x (CapacitorStorage)
logic/                        logique pure : occurrences, budget, récurrence, cycle, libellés…
deeplink/                     io.karelisio.orbit://calendar?date=aaaa-mm-jj
push/                         service FCM, jeton, PushPolicy
reminders/                    rappels d'événements (AlarmManager, redémarrage)
wenn/                         client et cache du résumé Wenn
widget/                       widgets Glance : données, modèle pur, mise à jour
update/                       mise à jour in-app (GitHub Releases, PackageInstaller)
system/                       réglages système (batterie, sources inconnues, Honor)
ui/                           écrans (home, calendar, tasks, budget, journal, settings,
                              pairing, onboarding, update) + theme, navigation, components
```

## Build local

```sh
export ANDROID_HOME=$HOME/android-sdk   # avec platforms;android-37.2
./gradlew assembleDebug assembleRelease lint testDebugUnitTest
./gradlew testDebugUnitTest -PtestTz=America/Montreal --rerun-tasks
```

Les tests JVM tournent en `Europe/Paris` par défaut (`-PtestTz=` pour un autre
fuseau). Si Maven Central répond 429, ajouter un `--init-script` qui redirige
`repo.maven.apache.org` vers un miroir (ex.
`maven-central.storage-download.googleapis.com/maven2`).

Worker : `cd worker && npm ci && npx tsc --noEmit && npx vitest run`.

## CI et releases

- `build-android.yml` (chaque push) : `assembleRelease lint testDebugUnitTest`,
  tests rejoués en America/Montreal, APK en artefact.
- Sur `main`, si le tag `v<VERSION>` n'existe pas encore : Release GitHub
  « latest » avec l'APK signé, notes = `## Non publié` de `CHANGELOG.md`,
  puis cette section est archivée sous `## vX.Y.Z — date` par la CI. **Pour
  publier : monter `VERSION` et ajouter des puces sous `## Non publié`.**
- `versionName` = `VERSION` ; `versionCode` = majeur × 1 000 000 + mineur ×
  1 000 + patch (2.0.0 → 2000000), toujours au-dessus des codes de la 1.x.
- `worker-deploy.yml` (changements dans `worker/`) : typecheck + tests, puis
  sur `main` migrations D1, déploiement et secret FCM.

Secrets GitHub : `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`,
`ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD` (signature, obligatoire pour une
release), `GOOGLE_SERVICES_JSON` (push ; sans lui, build sans FCM),
`CLOUDFLARE_API_TOKEN`, `CLOUDFLARE_ACCOUNT_ID` (facultatif),
`FCM_SERVICE_ACCOUNT` (Worker).

## Reprise depuis la 1.1.x

Même `applicationId` (`io.karelisio.orbit`) : la 2.0 s'installe par-dessus.
La 1.1.1 recopie l'appairage et le jeton Wenn dans les Preferences
`CapacitorStorage` (clés `orbit-device` et `orbit-wenn-token`) ;
`CapacitorMigration` les lit une fois au démarrage, puis les supprime. Les
données ne sont pas reprises : la première sync refait un pull complet. Les
widgets déjà posés survivent (mêmes noms de récepteurs) et sont redessinés
dès le premier lancement. Un téléphone repris ne voit pas l'onboarding
(autorisations dans Réglages → Autorisations).

## Choix simples

- Seuls l'appairage et le jeton Wenn sont repris de la 1.1.x : le thème,
  l'image de thème et les préférences d'affichage repartent des valeurs par
  défaut.
- La file hors ligne de la 1.1.x n'est pas reprise (la 1.1.1 se synchronise
  à l'ouverture, avant la mise à jour).
- Les fiches événement et tâche restent des feuilles du bas (pas de
  transition d'élément partagé vers elles ; le Journal en a une).
- Police des widgets : facteurs 0,75 / 1 / 1,25 (Petite / Normale /
  Grande), multipliés par l'échelle automatique selon la hauteur de la tuile.
- « Plus tard » sur une mise à jour ignore cette version (plus proposée
  d'office ; une version plus récente l'est).
- Le tap sur le widget Tâches ouvre l'appli (pas de coche depuis le widget).
- Android seulement : plus de build iOS ni web.
- Ajouts mineurs par rapport à la 1.x : notes sur les tâches, modification
  d'une dépense ou d'une note du journal, « Jour N du cycle », carte
  « Relier à Wenn » sur l'accueil (pas encore lié ou jeton refusé).
