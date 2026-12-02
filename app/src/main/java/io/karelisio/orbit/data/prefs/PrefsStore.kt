package io.karelisio.orbit.data.prefs

import android.content.SharedPreferences
import androidx.core.content.edit
import io.karelisio.orbit.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Sections de l'accueil, masquables dans Réglages (src/context/PreferencesContext.tsx). */
enum class HomeSection(val key: String, val label: String) {
    TOGETHER("together", "Compteur « Ensemble depuis »"),
    CYCLE("cycle", "Widget cycle"),
    EVENTS("events", "Prochains événements"),
    TASKS("tasks", "Tâches en cours"),
    JOURNAL("journal", "Dernière note du journal"),
}

/** Onglets masquables de la barre de navigation (l'Accueil est toujours là). */
enum class NavTab(val key: String, val label: String) {
    CALENDAR("calendar", "Calendrier"),
    TASKS("tasks", "Tâches"),
    BUDGET("budget", "Budget"),
    JOURNAL("journal", "Journal"),
}

/** Facteur manuel de la police des widgets (compose avec l'échelle automatique). */
enum class WidgetFontScale(val key: String, val label: String, val factor: Float) {
    PETITE("petite", "Petite", 0.75f),
    NORMALE("normale", "Normale", 1f),
    GRANDE("grande", "Grande", 1.25f);

    companion object {
        fun fromKey(key: String?): WidgetFontScale = entries.firstOrNull { it.key == key } ?: NORMALE
    }
}

/**
 * Réglages de CET appareil (SharedPreferences privées "orbit_prefs"), jamais
 * synchronisés entre les deux téléphones, et gardés quand l'espace est
 * quitté (comme le localStorage de l'appli web), tout comme l'onboarding et
 * l'état des mises à jour. Lus de façon synchrone à la création : le thème
 * est connu dès la première image (pas de flash).
 */
class PrefsStore(private val prefs: SharedPreferences) {

    private val _themeMode = MutableStateFlow(
        ThemeMode.entries.firstOrNull { it.name == prefs.getString(KEY_THEME_MODE, null) } ?: ThemeMode.SYSTEM
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _preferThemeImage = MutableStateFlow(prefs.getBoolean(KEY_PREFER_IMAGE, true))
    /** Avec une image de thème choisie : l'app la suit (vrai) ou suit le fond d'écran (faux). */
    val preferThemeImage: StateFlow<Boolean> = _preferThemeImage.asStateFlow()

    private val _themeSeed = MutableStateFlow(if (prefs.contains(KEY_THEME_SEED)) prefs.getInt(KEY_THEME_SEED, 0) else null)
    /** Couleur (ARGB) tirée de l'image de thème ; null sans image. */
    val themeSeed: StateFlow<Int?> = _themeSeed.asStateFlow()

    private val _homeSections = MutableStateFlow(
        HomeSection.entries.filter { prefs.getBoolean(homeKey(it), true) }.toSet()
    )
    /** Sections visibles de l'accueil (toutes par défaut). */
    val homeSections: StateFlow<Set<HomeSection>> = _homeSections.asStateFlow()

    private val _navTabs = MutableStateFlow(NavTab.entries.filter { prefs.getBoolean(navKey(it), true) }.toSet())
    /** Onglets visibles (tous par défaut). */
    val navTabs: StateFlow<Set<NavTab>> = _navTabs.asStateFlow()

    private val _showPeriodInCalendar = MutableStateFlow(prefs.getBoolean(KEY_PERIOD_CALENDAR, true))
    val showPeriodInCalendar: StateFlow<Boolean> = _showPeriodInCalendar.asStateFlow()

    private val _showPeriodInWidget = MutableStateFlow(prefs.getBoolean(KEY_PERIOD_WIDGET, true))
    val showPeriodInWidget: StateFlow<Boolean> = _showPeriodInWidget.asStateFlow()

    private val _widgetFontScale = MutableStateFlow(WidgetFontScale.fromKey(prefs.getString(KEY_WIDGET_FONT, null)))
    val widgetFontScale: StateFlow<WidgetFontScale> = _widgetFontScale.asStateFlow()

    private val _onboardingDone = MutableStateFlow(prefs.getBoolean(KEY_ONBOARDING_DONE, false))
    /** Onboarding (installation neuve) terminé, ou sauté (session déjà là, reprise Capacitor). */
    val onboardingDone: StateFlow<Boolean> = _onboardingDone.asStateFlow()

    fun setOnboardingDone() = putBoolean(KEY_ONBOARDING_DONE, true, _onboardingDone)

    // --- Mises à jour in-app ------------------------------------------------

    /** Dernière vérification automatique (ms epoch, 0 = jamais). */
    var lastUpdateCheckAt: Long
        get() = prefs.getLong(KEY_UPDATE_CHECK_AT, 0L)
        set(value) = prefs.edit { putLong(KEY_UPDATE_CHECK_AT, value) }

    /** Version remise à plus tard (« Plus tard ») : plus proposée d'office. */
    var ignoredUpdateTag: String?
        get() = prefs.getString(KEY_UPDATE_IGNORED_TAG, null)
        set(value) = prefs.edit { if (value == null) remove(KEY_UPDATE_IGNORED_TAG) else putString(KEY_UPDATE_IGNORED_TAG, value) }

    /** Dernière mise à jour trouvée (JSON de `UpdateInfo`), gardée entre deux lancements. */
    var availableUpdateJson: String?
        get() = prefs.getString(KEY_UPDATE_AVAILABLE, null)
        set(value) = prefs.edit { if (value == null) remove(KEY_UPDATE_AVAILABLE) else putString(KEY_UPDATE_AVAILABLE, value) }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit { putString(KEY_THEME_MODE, mode.name) }
        _themeMode.value = mode
    }

    fun setPreferThemeImage(value: Boolean) = putBoolean(KEY_PREFER_IMAGE, value, _preferThemeImage)

    fun setThemeSeed(argb: Int?) {
        prefs.edit { if (argb == null) remove(KEY_THEME_SEED) else putInt(KEY_THEME_SEED, argb) }
        _themeSeed.value = argb
    }

    fun setHomeSectionVisible(section: HomeSection, visible: Boolean) {
        prefs.edit { putBoolean(homeKey(section), visible) }
        _homeSections.value = if (visible) _homeSections.value + section else _homeSections.value - section
    }

    fun setNavTabVisible(tab: NavTab, visible: Boolean) {
        prefs.edit { putBoolean(navKey(tab), visible) }
        _navTabs.value = if (visible) _navTabs.value + tab else _navTabs.value - tab
    }

    fun setShowPeriodInCalendar(value: Boolean) = putBoolean(KEY_PERIOD_CALENDAR, value, _showPeriodInCalendar)

    fun setShowPeriodInWidget(value: Boolean) = putBoolean(KEY_PERIOD_WIDGET, value, _showPeriodInWidget)

    fun setWidgetFontScale(scale: WidgetFontScale) {
        prefs.edit { putString(KEY_WIDGET_FONT, scale.key) }
        _widgetFontScale.value = scale
    }

    private fun putBoolean(key: String, value: Boolean, flow: MutableStateFlow<Boolean>) {
        prefs.edit { putBoolean(key, value) }
        flow.value = value
    }

    companion object {
        const val PREFS_NAME = "orbit_prefs"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_PREFER_IMAGE = "prefer_theme_image"
        private const val KEY_THEME_SEED = "theme_seed"
        private const val KEY_PERIOD_CALENDAR = "show_period_in_calendar"
        private const val KEY_PERIOD_WIDGET = "show_period_in_widget"
        private const val KEY_WIDGET_FONT = "widget_font_scale"
        private const val KEY_ONBOARDING_DONE = "onboarding_done"
        private const val KEY_UPDATE_CHECK_AT = "update_last_check_at"
        private const val KEY_UPDATE_IGNORED_TAG = "update_ignored_tag"
        private const val KEY_UPDATE_AVAILABLE = "update_available"

        private fun homeKey(section: HomeSection) = "home_section_${section.key}"
        private fun navKey(tab: NavTab) = "nav_tab_${tab.key}"
    }
}
