import { App } from "@capacitor/app";
import { Capacitor } from "@capacitor/core";
import { parseDateParam } from "./localDate";

/**
 * Traite un lien "io.karelisio.orbit://..." : tap sur une case du widget
 * calendrier (voir OrbitCalendarWidgetProvider.java + AndroidManifest.xml).
 * Plus de lien magique de connexion : l'appareil s'appaire par code.
 */
function handleUrl(url: string): void {
  try {
    const parsed = new URL(url);

    // Ouvre l'app directement sur ce jour, plutôt que sur l'accueil.
    if (parsed.host === "calendar") {
      // Date validée ici (et à nouveau par Calendar.tsx) : une date
      // invalide ouvrait l'écran d'erreur au lieu du calendrier.
      const date = parseDateParam(parsed.searchParams.get("date"));
      if (date) {
        window.location.hash = `#/calendar?date=${date}`;
        // HashRouter (react-router-dom) ne se resynchronise que sur
        // l'événement "popstate", jamais sur "hashchange" — que déclenche
        // seule une affectation directe de location.hash. Sans ce
        // popstate manuel, le routeur ignore complètement le changement
        // quand l'app tournait déjà (l'URL change, mais Calendar.tsx ne
        // voit jamais le nouveau "date", et reste affiché sur aujourd'hui).
        window.dispatchEvent(new PopStateEvent("popstate"));
      }
    }
  } catch {
    // URL malformée : on ignore
  }
}

export function initDeepLinks(): void {
  if (!Capacitor.isNativePlatform()) return;

  // Deux chemins, et il faut les deux : le plugin App de Capacitor n'émet
  // "appUrlOpen" que depuis onNewIntent, c'est-à-dire uniquement quand
  // l'app tournait DÉJÀ. Sur un démarrage à froid (app fermée, le cas le
  // plus courant depuis l'écran d'accueil), l'intent de lancement n'est
  // lisible que via getLaunchUrl() — sans ça le lien était simplement
  // perdu, et taper un jour du widget ouvrait l'app sur l'accueil.
  App.addListener("appUrlOpen", ({ url }) => handleUrl(url));

  void App.getLaunchUrl()
    .then((result) => {
      if (result?.url) handleUrl(result.url);
    })
    .catch(() => {
      // pas d'URL de lancement : démarrage normal
    });
}
