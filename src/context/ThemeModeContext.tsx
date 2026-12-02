import { createContext, useContext, useEffect, useState, type ReactNode } from "react";
import { Capacitor } from "@capacitor/core";
import { usePreferences } from "./PreferencesContext";
import { applyDynamicPalette, applyThemeFromImageUrl, applyThemeFromSeedColor, DEFAULT_SEED_COLOR, watchSystemThemeChanges } from "../lib/materialYou";
import { getWallpaperSeedColor } from "../lib/wallpaperColor";
import { getSystemDynamicColors } from "../lib/dynamicColor";

type ThemeMode = "system" | "light" | "dark";

interface ThemeModeContextValue {
  mode: ThemeMode;
  setMode: (mode: ThemeMode) => void;
  /** Image de thème choisie sur cet appareil (data URL), null sans image. */
  themeImageUrl: string | null;
  setThemeImageUrl: (url: string | null) => Promise<void>;
  /**
   * Incrémenté une fois qu'un changement de thème (manuel ou bascule système)
   * a fini d'être appliqué aux variables CSS. WidgetSync.tsx s'en sert pour
   * savoir quand relire et repousser les couleurs aux widgets — sans lui,
   * rien ne le lui indique (voir CHANGELOG : widget illisible en sombre).
   */
  themeVersion: number;
  /**
   * Couleur source effectivement retenue (image de thème, fond d'écran, ou
   * repli). WidgetSync.tsx en dérive les palettes claire ET sombre à pousser
   * aux widgets, ce que les variables CSS ne permettent pas : elles ne
   * contiennent que le mode actuellement affiché.
   */
  seedColor: string;
  /**
   * Vrai sauf quand une image de thème est choisie dans l'app. Les widgets
   * s'en servent pour savoir s'ils doivent laisser leur défaut XML (couleurs
   * système dynamiques, voir CLAUDE.md) tel quel, ou appliquer la palette
   * poussée ci-dessous par-dessus.
   */
  seedFollowsWallpaper: boolean;
}

const ThemeModeContext = createContext<ThemeModeContextValue | undefined>(undefined);

function resolveDark(mode: ThemeMode): boolean | undefined {
  if (mode === "system") return undefined;
  return mode === "dark";
}

const THEME_IMAGE_KEY = "orbit-theme-image";
const THEME_SEED_KEY = "orbit-theme-seed";

function readLocal(key: string): string | null {
  try {
    return localStorage.getItem(key);
  } catch {
    return null;
  }
}

function writeLocal(key: string, value: string | null): void {
  try {
    if (value === null) localStorage.removeItem(key);
    else localStorage.setItem(key, value);
  } catch {
    // stockage plein ou indisponible : l'image ne sera pas gardée
  }
}

/**
 * Image de thème : propre à cet appareil (localStorage), plus partagée via
 * Supabase (profiles.theme_* reste en place côté Wenn, jamais effacé ni lu).
 */
export function ThemeModeProvider({ children }: { children: ReactNode }) {
  const { preferThemeImage } = usePreferences();
  const [themeImageUrl, setThemeImageState] = useState<string | null>(() => readLocal(THEME_IMAGE_KEY));
  const [themeSeedColor, setThemeSeedColor] = useState<string | null>(() => readLocal(THEME_SEED_KEY));
  const [mode, setModeState] = useState<ThemeMode>(() => (localStorage.getItem("orbit-theme-mode") as ThemeMode) || "system");
  const [themeVersion, setThemeVersion] = useState(0);
  const [seedColor, setSeedColor] = useState(DEFAULT_SEED_COLOR);
  const [seedFollowsWallpaper, setSeedFollowsWallpaper] = useState(false);

  function setMode(next: ThemeMode) {
    setModeState(next);
    localStorage.setItem("orbit-theme-mode", next);
  }

  async function applyTheme() {
    const dark = resolveDark(mode);
    // Sur Android, une image choisie ne passe pas d'office devant le fond d'écran : Réglages > Couleurs de l'app
    // (préférence propre au téléphone) permet de revenir aux couleurs du
    // fond d'écran, pour l'app comme pour les widgets.
    const followImage = Capacitor.getPlatform() !== "android" || preferThemeImage;
    try {
      if (themeImageUrl && followImage) {
        try {
          setSeedColor(await applyThemeFromImageUrl(themeImageUrl, dark));
          setSeedFollowsWallpaper(false);
          return;
        } catch {
          // image invalide/inaccessible : on retombe sur la couleur de secours ci-dessous
        }
      }
      if (Capacitor.getPlatform() === "android") {
        // Couleurs système dynamiques (Android 12+) en priorité : les mêmes
        // valeurs que celles que les widgets lisent en XML, donc jamais de
        // divergence possible, et un changement de fond d'écran s'applique
        // sans le moindre calcul JS (voir dynamicColor.ts).
        const dynamicColors = await getSystemDynamicColors();
        if (dynamicColors) {
          const isDark = dark ?? window.matchMedia("(prefers-color-scheme: dark)").matches;
          applyDynamicPalette(isDark ? dynamicColors.dark : dynamicColors.light, isDark);
          setSeedColor(DEFAULT_SEED_COLOR);
          setSeedFollowsWallpaper(true);
          return;
        }
        // En dessous d'Android 12, la couleur dynamique n'existe pas : repli
        // sur le calcul JS depuis la couleur dominante du fond d'écran.
        const wallpaperColor = await getWallpaperSeedColor();
        if (wallpaperColor) {
          applyThemeFromSeedColor(wallpaperColor, dark);
          setSeedColor(wallpaperColor);
          setSeedFollowsWallpaper(true);
          return;
        }
      }
      const fallbackSeed = themeSeedColor ?? DEFAULT_SEED_COLOR;
      applyThemeFromSeedColor(fallbackSeed, dark);
      setSeedColor(fallbackSeed);
      setSeedFollowsWallpaper(false);
    } finally {
      // Les variables CSS ne sont posées qu'ici (fin réelle de l'application,
      // pas au déclenchement) : c'est le seul moment sûr pour dire à
      // WidgetSync.tsx de les relire.
      setThemeVersion((v) => v + 1);
    }
  }

  useEffect(() => {
    applyTheme();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [mode, themeImageUrl, themeSeedColor, preferThemeImage]);

  // Mêmes dépendances que ci-dessus : sinon la bascule clair/sombre du
  // système réappliquait le thème avec une préférence ou une image périmées.
  useEffect(
    () => watchSystemThemeChanges(() => mode === "system" && applyTheme()),
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [mode, themeImageUrl, themeSeedColor, preferThemeImage]
  );

  async function setThemeImageUrl(url: string | null) {
    let seed: string | null = null;
    if (url) {
      try {
        seed = await applyThemeFromImageUrl(url, resolveDark(mode));
      } catch {
        // ignore, on enregistre quand même l'image
      }
    }
    writeLocal(THEME_IMAGE_KEY, url);
    writeLocal(THEME_SEED_KEY, seed);
    setThemeImageState(url);
    setThemeSeedColor(seed);
  }

  return (
    <ThemeModeContext.Provider value={{ mode, setMode, themeImageUrl, setThemeImageUrl, themeVersion, seedColor, seedFollowsWallpaper }}>
      {children}
    </ThemeModeContext.Provider>
  );
}

export function useThemeMode() {
  const ctx = useContext(ThemeModeContext);
  if (!ctx) throw new Error("useThemeMode doit être utilisé dans ThemeModeProvider");
  return ctx;
}
