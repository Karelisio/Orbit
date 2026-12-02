import { useEffect, useRef, useState } from "react";
import { Capacitor } from "@capacitor/core";
import { useAuth } from "../context/AuthContext";
import { useCouple } from "../context/CoupleContext";
import { useThemeMode } from "../context/ThemeModeContext";
import {
  usePreferences,
  type HomeSectionsVisibility,
  type NavTab,
  type WidgetFontScale,
  NAV_TAB_LABELS,
} from "../context/PreferencesContext";
import DateField from "../components/DateField";
import { pendingChangesCount } from "../lib/syncEngine";
import { linkWenn, unlinkWenn } from "../lib/wennCycle";
import { useWennCycle } from "../hooks/useWennCycle";
import { isExactAlarmGranted, openExactAlarmSettings, requestNotificationPermission } from "../lib/notifications";
import { checkForUpdate, downloadAndInstallUpdate, openUpdateDownload, type UpdateCheckResult } from "../lib/appUpdate";
import { clearLastCrash, getLastCrash, type CrashReport } from "../lib/crashLog";
import { showToast } from "../lib/toast";

const HOME_SECTION_LABELS: Record<keyof HomeSectionsVisibility, string> = {
  together: "Compteur jours ensemble",
  cycle: "Widget cycle",
  events: "Prochains événements",
  tasks: "Tâches en cours",
};

const WIDGET_FONT_SCALE_OPTIONS: { value: WidgetFontScale; label: string }[] = [
  { value: "petite", label: "Petite" },
  { value: "normale", label: "Normale" },
  { value: "grande", label: "Grande" },
];

function UpdateCard() {
  const [checking, setChecking] = useState(false);
  const [result, setResult] = useState<UpdateCheckResult | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [downloading, setDownloading] = useState(false);

  if (!Capacitor.isNativePlatform()) return null;

  async function handleCheck() {
    setChecking(true);
    setError(null);
    try {
      setResult(await checkForUpdate());
    } catch {
      setError("Impossible de vérifier les mises à jour pour le moment.");
    } finally {
      setChecking(false);
    }
  }

  async function handleInstall() {
    if (!result?.downloadUrl) return;
    setError(null);

    if (Capacitor.getPlatform() !== "android") {
      await openUpdateDownload(result.downloadUrl);
      return;
    }

    setDownloading(true);
    try {
      await downloadAndInstallUpdate(result.downloadUrl);
    } catch {
      setError("Le téléchargement de la mise à jour a échoué.");
    } finally {
      setDownloading(false);
    }
  }

  return (
    <div className="card" style={{ marginBottom: 16 }}>
      <h3 className="section-title">Mises à jour</h3>
      {result?.currentVersion && (
        <p style={{ marginTop: 0, fontSize: 13, color: "var(--md-sys-color-on-surface-variant)" }}>
          Version installée : {result.currentVersion}
        </p>
      )}
      {!result?.updateAvailable ? (
        <button className="btn btn-secondary" onClick={handleCheck} disabled={checking}>
          {checking ? "Vérification..." : "Vérifier les mises à jour"}
        </button>
      ) : (
        <>
          {result.releaseNotes && (
            <div
              style={{
                background: "var(--md-sys-color-surface-variant)",
                color: "var(--md-sys-color-on-surface-variant)",
                borderRadius: "var(--radius-m)",
                padding: 12,
                marginBottom: 12,
                fontSize: 13,
                whiteSpace: "pre-wrap",
              }}
            >
              <strong style={{ display: "block", marginBottom: 4, color: "var(--md-sys-color-on-surface)" }}>
                Nouveautés de la version {result.latestVersion}
              </strong>
              {result.releaseNotes}
            </div>
          )}
          <button className="btn btn-primary" onClick={handleInstall} disabled={downloading}>
            {downloading ? "Téléchargement en cours..." : `Installer la version ${result.latestVersion}`}
          </button>
        </>
      )}
      {result && !result.updateAvailable && result.currentVersion && (
        <p style={{ fontSize: 13, marginTop: 10 }}>Tu as déjà la dernière version ✅</p>
      )}
      {error && <p style={{ fontSize: 13, marginTop: 10, color: "var(--md-sys-color-error)" }}>{error}</p>}
    </div>
  );
}

/**
 * Sans ce réglage système accordé, les rappels d'événements sont programmés
 * en alarme inexacte et peuvent ne sonner que quand l'app est rouverte (voir
 * isExactAlarmGranted dans lib/notifications.ts). N'apparaît que si le
 * réglage manque, et disparaît une fois accordé.
 */
function ExactAlarmCard() {
  const [granted, setGranted] = useState(true);

  useEffect(() => {
    isExactAlarmGranted().then(setGranted);
  }, []);

  if (granted) return null;

  return (
    <div className="card" style={{ marginBottom: 16 }}>
      <h3 className="section-title">Rappels d'événements</h3>
      <p style={{ marginTop: 0, fontSize: 13 }}>
        Pour que les rappels sonnent même si Orbit n'est pas ouverte, autorise "Alarmes et rappels" dans les réglages
        système.
      </p>
      <button
        className="btn btn-primary"
        onClick={async () => {
          if (await openExactAlarmSettings()) setGranted(true);
        }}
      >
        Autoriser
      </button>
    </div>
  );
}

/**
 * Affiche la dernière fermeture brutale enregistrée côté natif. Sans accès au
 * logcat de l'appareil, c'est le seul moyen de diagnostiquer une app qui « se
 * ferme toute seule » : la carte n'apparaît que s'il y a quelque chose à
 * signaler.
 */
function CrashCard() {
  const [crash, setCrash] = useState<CrashReport | null>(null);
  const [copied, setCopied] = useState(false);

  useEffect(() => {
    getLastCrash().then(setCrash);
  }, []);

  if (!crash) return null;

  return (
    <div className="card" style={{ marginBottom: 16 }}>
      <h3 className="section-title">Dernière fermeture inattendue</h3>
      <p style={{ marginTop: 0, fontSize: 13 }}>
        L'app s'est fermée seule{crash.when ? ` le ${crash.when}` : ""}. Copie ce
        rapport et envoie-le pour qu'on corrige le problème.
      </p>
      <pre
        style={{
          fontSize: 11,
          maxHeight: 160,
          overflow: "auto",
          whiteSpace: "pre-wrap",
          wordBreak: "break-word",
          background: "var(--md-sys-color-surface-variant)",
          color: "var(--md-sys-color-on-surface-variant)",
          padding: 8,
          borderRadius: 8,
        }}
      >
        {crash.trace}
      </pre>
      <div style={{ display: "flex", gap: 8 }}>
        <button
          className="btn btn-secondary"
          onClick={async () => {
            // Presse-papiers indisponible ou refusé par la WebView : dire
            // quoi faire plutôt qu'afficher « Copié » à tort.
            try {
              await navigator.clipboard.writeText(crash.trace);
              setCopied(true);
            } catch {
              showToast("Copie impossible : fais plutôt une capture d'écran du rapport.");
            }
          }}
        >
          {copied ? "Copié ✅" : "Copier"}
        </button>
        <button
          className="btn btn-secondary"
          onClick={() => {
            clearLastCrash();
            setCrash(null);
          }}
        >
          Effacer
        </button>
      </div>
    </div>
  );
}

/**
 * Lien avec Wenn (cycle, lecture seule) : jeton `orb_…` généré par la
 * titulaire dans Wenn → Réglages → « Lier à Orbit », collé ici et gardé sur
 * ce téléphone (voir lib/wennCycle.ts).
 */
function WennLinkCard() {
  const { linked, problem } = useWennCycle();
  const [input, setInput] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function handleLink() {
    setBusy(true);
    setError(null);
    const { error } = await linkWenn(input);
    setBusy(false);
    if (error) setError(error);
    else setInput("");
  }

  async function handleUnlink() {
    if (!window.confirm("Délier Wenn sur ce téléphone ? Le cycle ne s'affichera plus dans Orbit.")) return;
    setBusy(true);
    await unlinkWenn();
    setBusy(false);
  }

  return (
    <div className="card" style={{ marginBottom: 16 }}>
      <h3 className="section-title">Cycle (Wenn)</h3>
      {problem && <p style={{ marginTop: 0, fontSize: 13, color: "var(--md-sys-color-error)" }}>{problem}</p>}
      {linked ? (
        <>
          <p style={{ marginTop: 0, fontSize: 13, color: "var(--md-sys-color-on-surface-variant)" }}>
            🔗 Relié à Wenn : le résumé du cycle (lecture seule) s'affiche sur l'accueil, le calendrier et le widget.
          </p>
          <button className="btn btn-text" onClick={handleUnlink} disabled={busy}>
            Délier Wenn
          </button>
        </>
      ) : (
        <>
          <p style={{ marginTop: 0, fontSize: 13, color: "var(--md-sys-color-on-surface-variant)" }}>
            Relier à Wenn : dans Wenn (téléphone de la titulaire), Réglages → « Lier à Orbit », puis colle ici le jeton
            affiché (il commence par « orb_ »).
          </p>
          <div style={{ display: "flex", gap: 8 }}>
            <input
              className="input"
              value={input}
              onChange={(e) => setInput(e.target.value)}
              placeholder="orb_…"
              autoCapitalize="none"
              autoCorrect="off"
              spellCheck={false}
              style={{ flex: 1 }}
            />
            <button className="btn btn-secondary" onClick={handleLink} disabled={busy || !input.trim()}>
              {busy ? "..." : "Relier"}
            </button>
          </div>
          {error && <p style={{ fontSize: 13, margin: "10px 0 0", color: "var(--md-sys-color-error)" }}>{error}</p>}
        </>
      )}
    </div>
  );
}

/** Image réduite (côté le plus long : 800 px, JPEG) en data URL : gardée en localStorage, sans serveur. */
function imageToDataUrl(file: File): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onerror = () => reject(new Error("Lecture impossible"));
    reader.onload = () => {
      const img = new Image();
      img.onerror = () => reject(new Error("Image illisible"));
      img.onload = () => {
        const scale = Math.min(1, 800 / Math.max(img.width, img.height));
        const canvas = document.createElement("canvas");
        canvas.width = Math.round(img.width * scale);
        canvas.height = Math.round(img.height * scale);
        const ctx = canvas.getContext("2d");
        if (!ctx) return reject(new Error("Canvas indisponible"));
        ctx.drawImage(img, 0, 0, canvas.width, canvas.height);
        resolve(canvas.toDataURL("image/jpeg", 0.85));
      };
      img.src = reader.result as string;
    };
    reader.readAsDataURL(file);
  });
}

export default function Settings() {
  const { signOut } = useAuth();
  const { couple, role, leaveCouple, renameCouple, setTogetherSince, createPairingCode } = useCouple();
  const { mode, setMode, themeImageUrl, setThemeImageUrl } = useThemeMode();
  const {
    homeSections,
    setHomeSectionVisible,
    showPeriodInCalendar,
    setShowPeriodInCalendar,
    showPeriodInWidget,
    setShowPeriodInWidget,
    navTabs,
    setNavTabVisible,
    widgetFontScale,
    setWidgetFontScale,
    preferThemeImage,
    setPreferThemeImage,
  } = usePreferences();

  const [uploading, setUploading] = useState(false);
  const [pairing, setPairing] = useState<{ code: string; forMe: boolean } | null>(null);
  const [pairingError, setPairingError] = useState<string | null>(null);
  const [leaving, setLeaving] = useState(false);
  const [nameInput, setNameInput] = useState(couple?.name ?? "");
  const [renaming, setRenaming] = useState(false);
  const [renameStatus, setRenameStatus] = useState<string | null>(null);
  const [togetherSince, setTogetherSinceInput] = useState(couple?.together_since ?? "");
  const [togetherSinceError, setTogetherSinceError] = useState<string | null>(null);
  const [notifStatus, setNotifStatus] = useState<string | null>(null);
  const fileInputRef = useRef<HTMLInputElement>(null);

  useEffect(() => setNameInput(couple?.name ?? ""), [couple?.name]);
  useEffect(() => setTogetherSinceInput(couple?.together_since ?? ""), [couple?.together_since]);

  async function handleRename() {
    const trimmed = nameInput.trim();
    if (!trimmed || trimmed === couple?.name) return;
    setRenaming(true);
    setRenameStatus(null);
    const { error } = await renameCouple(trimmed);
    setRenaming(false);
    setRenameStatus(error ?? "Nom mis à jour ✅");
  }

  async function handleTogetherSinceSave() {
    setTogetherSinceError(null);
    const { error } = await setTogetherSince(togetherSince || null);
    if (error) setTogetherSinceError(`Date non enregistrée : ${error}`);
  }

  async function handleImagePick(file: File) {
    setUploading(true);
    try {
      await setThemeImageUrl(await imageToDataUrl(file));
    } catch {
      showToast("Image impossible à utiliser : essaie une autre image.");
    }
    setUploading(false);
  }

  async function handlePairingCode(forMe: boolean) {
    setPairingError(null);
    const { code, error } = await createPairingCode(forMe);
    if (code) setPairing({ code, forMe });
    else setPairingError(error);
  }

  async function handleSignOut() {
    const pending = pendingChangesCount();
    const warning =
      pending > 0
        ? `${pending} modification(s) n'ont pas encore été envoyées et seront perdues. Délier quand même ce téléphone ?`
        : "Délier ce téléphone de l'espace ? Tu pourras le relier avec un code généré sur l'autre téléphone.";
    if (!window.confirm(warning)) return;
    await signOut();
  }

  async function handleEnableNotifications() {
    if (!Capacitor.isNativePlatform()) {
      setNotifStatus("Les notifications natives ne sont actives que dans l'app installée (Android/iOS).");
      return;
    }
    const granted = await requestNotificationPermission();
    setNotifStatus(granted ? "Notifications activées ✅" : "Permission refusée.");
  }

  async function handleLeaveCouple() {
    if (role === "owner") {
      // Côté titulaire, POST /leave supprime tout l'espace Orbit (et
      // seulement lui : Wenn a son propre serveur, jamais touché). D'où
      // l'avertissement, puis une confirmation tapée à la main.
      const warning =
        "Quitter supprimera définitivement cet espace Orbit, et avec lui toutes ses données " +
        "(événements, tâches, budget, journal) sur les deux téléphones.\n\n" +
        "Wenn et son historique de cycle ne sont pas touchés.\n\n" +
        "Continuer ?";
      if (!window.confirm(warning)) return;
      const typed = window.prompt("Pour confirmer la suppression définitive, tape SUPPRIMER :");
      if (typed?.trim().toUpperCase() !== "SUPPRIMER") return;
    } else if (!window.confirm("Tu vas te délier de cet espace. Les données de la titulaire ne sont pas affectées. Continuer ?")) {
      return;
    }
    setLeaving(true);
    const { error } = await leaveCouple();
    setLeaving(false);
    if (error) window.alert(error);
  }

  return (
    <div className="screen">
      <header style={{ marginBottom: 16 }}>
        <h1 style={{ margin: "0 0 2px" }}>Réglages</h1>
        <p style={{ margin: 0, color: "var(--md-sys-color-on-surface-variant)" }}>
          {couple?.name} · {role === "owner" ? "titulaire" : "partenaire"}
        </p>
      </header>

      <div className="card" style={{ marginBottom: 16 }}>
        <h3 className="section-title">Apparence — Material You</h3>
        <p style={{ marginTop: 0, fontSize: 13, color: "var(--md-sys-color-on-surface-variant)" }}>
          Choisis une image : les couleurs de l'app s'adapteront automatiquement (sans image, sur Android, l'app suit
          le fond d'écran du téléphone). Propre à cet appareil.
        </p>
        {themeImageUrl && (
          <img
            src={themeImageUrl}
            alt="Fond choisi"
            style={{ width: "100%", height: 120, objectFit: "cover", borderRadius: "var(--radius-m)", marginBottom: 12 }}
          />
        )}
        <input
          ref={fileInputRef}
          type="file"
          accept="image/*"
          hidden
          onChange={(e) => {
            const file = e.target.files?.[0];
            if (file) handleImagePick(file);
          }}
        />
        <div style={{ display: "flex", gap: 8, flexWrap: "wrap" }}>
          <button className="btn btn-secondary" onClick={() => fileInputRef.current?.click()} disabled={uploading}>
            {uploading ? "Chargement..." : "Choisir une image"}
          </button>
          {themeImageUrl && (
            <button className="btn btn-text" onClick={() => void setThemeImageUrl(null)}>
              Retirer l'image
            </button>
          )}
        </div>
      </div>

      {Capacitor.getPlatform() === "android" && themeImageUrl && (
        <div className="card" style={{ marginBottom: 16 }}>
          <h3 className="section-title">Couleurs de l'app</h3>
          <p style={{ marginTop: 0, fontSize: 13, color: "var(--md-sys-color-on-surface-variant)" }}>
            Sur ce téléphone, les couleurs d'Orbit et de ses widgets suivent :
          </p>
          <div style={{ display: "flex", gap: 8, flexWrap: "wrap" }}>
            <button className={`chip${!preferThemeImage ? " selected" : ""}`} onClick={() => setPreferThemeImage(false)}>
              Le fond d'écran
            </button>
            <button className={`chip${preferThemeImage ? " selected" : ""}`} onClick={() => setPreferThemeImage(true)}>
              L'image choisie
            </button>
          </div>
          <p style={{ margin: "10px 0 0", fontSize: 12, color: "var(--md-sys-color-on-surface-variant)" }}>
            Propre à cet appareil.
          </p>
        </div>
      )}

      <div className="card" style={{ marginBottom: 16 }}>
        <h3 className="section-title">Thème</h3>
        <div style={{ display: "flex", gap: 8 }}>
          {(["system", "light", "dark"] as const).map((m) => (
            <button key={m} className={`chip${mode === m ? " selected" : ""}`} onClick={() => setMode(m)}>
              {m === "system" ? "Système" : m === "light" ? "Clair" : "Sombre"}
            </button>
          ))}
        </div>
      </div>

      <div className="card" style={{ marginBottom: 16 }}>
        <h3 className="section-title">Notifications</h3>
        <p style={{ marginTop: 0, fontSize: 13, color: "var(--md-sys-color-on-surface-variant)" }}>
          Autorise les notifications pour recevoir les rappels d'événements programmés.
        </p>
        <button className="btn btn-primary" onClick={handleEnableNotifications}>
          Activer les notifications
        </button>
        {notifStatus && <p style={{ fontSize: 13, marginTop: 10 }}>{notifStatus}</p>}
      </div>

      <WennLinkCard />
      <ExactAlarmCard />
      <CrashCard />
      <UpdateCard />

      <div className="card" style={{ marginBottom: 16 }}>
        <h3 className="section-title">Sections de l'accueil</h3>
        <p style={{ marginTop: 0, fontSize: 13, color: "var(--md-sys-color-on-surface-variant)" }}>
          Propre à cet appareil.
        </p>
        <div style={{ display: "flex", flexDirection: "column", gap: 10 }}>
          {(Object.keys(HOME_SECTION_LABELS) as (keyof HomeSectionsVisibility)[]).map((section) => (
            <label key={section} className="checkbox-row">
              <input
                type="checkbox"
                checked={homeSections[section]}
                onChange={(e) => setHomeSectionVisible(section, e.target.checked)}
              />
              <span>{HOME_SECTION_LABELS[section]}</span>
            </label>
          ))}
        </div>
      </div>

      <div className="card" style={{ marginBottom: 16 }}>
        <h3 className="section-title">Onglets affichés en bas</h3>
        <p style={{ marginTop: 0, fontSize: 13, color: "var(--md-sys-color-on-surface-variant)" }}>
          Propre à cet appareil. « Accueil » reste toujours affiché.
        </p>
        <div style={{ display: "flex", flexDirection: "column", gap: 10 }}>
          {(Object.keys(NAV_TAB_LABELS) as NavTab[]).map((tab) => (
            <label key={tab} className="checkbox-row">
              <input type="checkbox" checked={navTabs[tab]} onChange={(e) => setNavTabVisible(tab, e.target.checked)} />
              <span>{NAV_TAB_LABELS[tab]}</span>
            </label>
          ))}
        </div>
      </div>

      <div className="card" style={{ marginBottom: 16 }}>
        <h3 className="section-title">Calendrier</h3>
        <label className="checkbox-row">
          <input
            type="checkbox"
            checked={showPeriodInCalendar}
            onChange={(e) => setShowPeriodInCalendar(e.target.checked)}
          />
          <span>Afficher discrètement les règles (Wenn) dans le calendrier</span>
        </label>
      </div>

      <div className="card" style={{ marginBottom: 16 }}>
        <h3 className="section-title">Widget calendrier</h3>
        <label className="checkbox-row">
          <input
            type="checkbox"
            checked={showPeriodInWidget}
            onChange={(e) => setShowPeriodInWidget(e.target.checked)}
          />
          <span>Afficher discrètement les règles (Wenn) sur le widget</span>
        </label>
      </div>

      <div className="card" style={{ marginBottom: 16 }}>
        <h3 className="section-title">Widgets</h3>
        <p style={{ fontSize: 13, color: "var(--md-sys-color-on-surface-variant)", margin: "0 0 10px" }}>
          Taille du texte des widgets Tâches, Fusion et Journal, si elle ne convient pas sur ton téléphone
          (chaque lanceur d'écran d'accueil impose sa propre taille de tuile).
        </p>
        <div style={{ display: "flex", gap: 8, flexWrap: "wrap" }}>
          {WIDGET_FONT_SCALE_OPTIONS.map((option) => (
            <button
              key={option.value}
              type="button"
              className={`chip${widgetFontScale === option.value ? " selected" : ""}`}
              onClick={() => setWidgetFontScale(option.value)}
            >
              {option.label}
            </button>
          ))}
        </div>
      </div>

      <div className="card" style={{ marginBottom: 16 }}>
        <h3 className="section-title">Jours ensemble</h3>
        <div style={{ display: "flex", gap: 8 }}>
          <div style={{ flex: 1 }}>
            <DateField value={togetherSince} onChange={setTogetherSinceInput} placeholder="Date de mise en couple" clearLabel="Effacer" />
          </div>
          <button className="btn btn-secondary" onClick={handleTogetherSinceSave} disabled={togetherSince === (couple?.together_since ?? "")}>
            Enregistrer
          </button>
        </div>
        {togetherSinceError && (
          <p style={{ fontSize: 13, margin: "10px 0 0", color: "var(--md-sys-color-error)" }}>{togetherSinceError}</p>
        )}
      </div>

      <div className="card" style={{ marginBottom: 16 }}>
        <h3 className="section-title">Couple lié</h3>

        {role === "owner" ? (
          <div style={{ display: "flex", gap: 8, marginBottom: 4 }}>
            <input
              className="input"
              value={nameInput}
              onChange={(e) => setNameInput(e.target.value)}
              placeholder="Nom de l'espace"
              style={{ flex: 1 }}
            />
            <button
              className="btn btn-secondary"
              onClick={handleRename}
              disabled={renaming || !nameInput.trim() || nameInput.trim() === couple?.name}
            >
              {renaming ? "..." : "Renommer"}
            </button>
          </div>
        ) : (
          <p style={{ marginTop: 0 }}>{couple?.name}</p>
        )}
        <p style={{ marginTop: 0, fontSize: 13, color: "var(--md-sys-color-on-surface-variant)" }}>
          {renameStatus}
        </p>

        {couple?.partner_id && (
          <div
            style={{
              display: "flex",
              alignItems: "center",
              gap: 8,
              background: "var(--md-sys-color-secondary-container)",
              color: "var(--md-sys-color-on-secondary-container)",
              borderRadius: "var(--radius-m)",
              padding: "10px 14px",
              fontSize: 13,
              fontWeight: 600,
              marginBottom: 12,
            }}
          >
            🔗 Compte lié — synchronisation active
          </div>
        )}
        <div style={{ display: "flex", flexDirection: "column", gap: 4, alignItems: "flex-start" }}>
          {role === "owner" && !couple?.partner_id && (
            <button className="btn btn-secondary" onClick={() => handlePairingCode(false)}>
              Lier mon/ma partenaire
            </button>
          )}
          <button className="btn btn-text" onClick={() => handlePairingCode(true)}>
            Relier un autre de mes téléphones
          </button>
        </div>
        {pairing && (
          <div style={{ marginTop: 8 }}>
            <p style={{ fontSize: 13, color: "var(--md-sys-color-on-surface-variant)", margin: "0 0 6px" }}>
              {pairing.forMe
                ? "Sur ton autre téléphone, choisis « J'ai un code » et saisis :"
                : "Sur le téléphone de ton/ta partenaire, choisis « J'ai un code » et saisis :"}
            </p>
            <code className="chip" style={{ fontSize: 22, letterSpacing: 4 }}>
              {pairing.code}
            </code>
            <p style={{ fontSize: 12, color: "var(--md-sys-color-on-surface-variant)", margin: "6px 0 0" }}>
              Valable 10 minutes, une seule fois.
            </p>
          </div>
        )}
        {pairingError && <p style={{ fontSize: 13, margin: "8px 0 0", color: "var(--md-sys-color-error)" }}>{pairingError}</p>}
        <button className="btn btn-text" onClick={handleLeaveCouple} disabled={leaving} style={{ marginTop: 12, color: "var(--md-sys-color-error)" }}>
          {leaving ? "..." : "Quitter cet espace"}
        </button>
      </div>

      <button className="btn btn-text" onClick={handleSignOut}>
        Délier ce téléphone
      </button>
    </div>
  );
}
