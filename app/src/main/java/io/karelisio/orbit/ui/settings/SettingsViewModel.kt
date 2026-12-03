package io.karelisio.orbit.ui.settings

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.viewModelScope
import io.karelisio.orbit.crash.CrashReport
import io.karelisio.orbit.crash.CrashReportFormat
import io.karelisio.orbit.data.AppContainer
import io.karelisio.orbit.data.api.SpaceInfo
import io.karelisio.orbit.data.model.Role
import io.karelisio.orbit.data.prefs.HomeSection
import io.karelisio.orbit.data.prefs.NavTab
import io.karelisio.orbit.data.prefs.WidgetFontScale
import io.karelisio.orbit.ui.OrbitScreenViewModel
import io.karelisio.orbit.ui.theme.ThemeMode
import io.karelisio.orbit.ui.userMessage
import io.karelisio.orbit.update.UpdateCheckState
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Code d'appairage affiché en grand ([forMe] = pour un autre de mes téléphones). */
data class PairingCodeUi(val code: String, val expiresAt: Long, val forMe: Boolean)

/** Fermeture brutale affichée dans Réglages ([unseen] : mise en avant en haut). */
data class CrashUi(
    val date: String,
    val version: String,
    val thread: String,
    val trace: String,
    val shareText: String,
    val unseen: Boolean,
)

fun crashUi(report: CrashReport, unseen: Boolean): CrashUi = CrashUi(
    date = CrashReportFormat.dateLabel(report.timeMillis),
    version = report.version,
    thread = report.thread,
    trace = report.trace,
    shareText = CrashReportFormat.shareText(report),
    unseen = unseen
)

/** Réglages : espace, Wenn, apparence, calendrier et widgets (préférences de CET appareil), mises à jour, fermeture brutale. */
class SettingsViewModel(private val container: AppContainer) : OrbitScreenViewModel() {
    private val repository = container.repository
    private val prefs = container.prefsStore
    private val themeImages = container.themeImageStore

    // --- Espace -----------------------------------------------------------

    val space: StateFlow<SpaceInfo?> = container.spaceStore.space

    val isOwner: StateFlow<Boolean> = container.sessionStore.session
        .map { it?.role == Role.OWNER }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), container.sessionStore.session.value?.role == Role.OWNER)

    /** Modifications pas encore envoyées (avertissement de « Délier ce téléphone »). */
    val pending: StateFlow<Int> = container.syncManager.pendingCount

    private val _spaceBusy = MutableStateFlow(false)
    val spaceBusy: StateFlow<Boolean> = _spaceBusy.asStateFlow()

    private val _code = MutableStateFlow<PairingCodeUi?>(null)
    val code: StateFlow<PairingCodeUi?> = _code.asStateFlow()

    private val _codeBusy = MutableStateFlow(false)
    val codeBusy: StateFlow<Boolean> = _codeBusy.asStateFlow()

    private val _leaving = MutableStateFlow(false)
    val leaving: StateFlow<Boolean> = _leaving.asStateFlow()

    fun rename(name: String) {
        if (_spaceBusy.value) return
        _spaceBusy.value = true
        launchAction {
            try {
                repository.renameSpace(name)
                showMessage("Nom mis à jour")
            } finally {
                _spaceBusy.value = false
            }
        }
    }

    /** « Ensemble depuis » ; null efface la date. */
    fun setTogetherSince(date: LocalDate?) {
        if (_spaceBusy.value) return
        _spaceBusy.value = true
        launchAction(onError = { showMessage("Date non enregistrée : ${userMessage(it)}") }) {
            try {
                repository.setTogetherSince(date?.toString())
            } finally {
                _spaceBusy.value = false
            }
        }
    }

    fun requestCode(forMe: Boolean) {
        if (_codeBusy.value) return
        _codeBusy.value = true
        launchAction(onError = { showMessage("Impossible d’afficher un code : ${userMessage(it)}") }) {
            try {
                val code = repository.pairingCode(forMe)
                _code.value = PairingCodeUi(code.code, code.expiresAt, forMe)
            } finally {
                _codeBusy.value = false
            }
        }
    }

    /** Fermeture du dialogue : le partenaire a pu rejoindre entre-temps. */
    fun dismissCode() {
        _code.value = null
        viewModelScope.launch {
            try {
                repository.refreshSpace()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Hors ligne : rien à rafraîchir.
            }
        }
    }

    /**
     * Délie ce téléphone. Sur le scope applicatif : l'écran disparaît dès que
     * la session est effacée, le nettoyage local doit aller au bout.
     */
    fun unlinkThisPhone() {
        _leaving.value = true
        container.appScope.launch { repository.unlinkThisPhone() }
    }

    /** Quitte (partenaire) ou supprime (titulaire) l'espace Orbit ; refus ou hors ligne : rien n'est effacé. */
    fun leaveSpace() {
        if (_leaving.value) return
        _leaving.value = true
        container.appScope.launch {
            try {
                repository.leave()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _leaving.value = false
                showMessage(userMessage(e))
            }
        }
    }

    // --- Wenn -------------------------------------------------------------

    private val wenn = container.wennRepository

    /** Wenn relié sur ce téléphone (jeton `orb_…` gardé). */
    val wennLinked: StateFlow<Boolean> = wenn.linked

    /** Problème du lien (révoqué, mauvais jeton), aussi affiché sur l'Accueil. */
    val wennProblem: StateFlow<String?> = wenn.problem

    private val _wennError = MutableStateFlow<String?>(null)
    /** Erreur de la dernière tentative de liaison (sous le champ du jeton). */
    val wennError: StateFlow<String?> = _wennError.asStateFlow()

    private val _wennBusy = MutableStateFlow(false)
    val wennBusy: StateFlow<Boolean> = _wennBusy.asStateFlow()

    /**
     * Relie Wenn : le jeton n'est gardé qu'une fois vérifié auprès de Wenn
     * (`GET /orbit/summary`), puis le jeton FCM y est enregistré.
     */
    fun linkWenn(raw: String, onLinked: () -> Unit) {
        if (_wennBusy.value) return
        _wennBusy.value = true
        _wennError.value = null
        launchAction(onError = { _wennError.value = userMessage(it) }) {
            try {
                val error = wenn.link(raw)
                if (error == null) {
                    onLinked()
                    showMessage("Wenn relié")
                } else {
                    _wennError.value = error
                }
            } finally {
                _wennBusy.value = false
            }
        }
    }

    fun clearWennError() {
        _wennError.value = null
    }

    /** Délie Wenn sur ce téléphone (jeton FCM retiré côté Wenn au mieux), sur le scope applicatif. */
    fun unlinkWenn() {
        if (_wennBusy.value) return
        _wennBusy.value = true
        container.appScope.launch {
            try {
                wenn.unlink()
            } finally {
                _wennBusy.value = false
            }
        }
    }

    // --- Dernière fermeture brutale ------------------------------------------

    private val crashLog = container.crashLog
    private var crashReport: CrashReport? = null

    private val _crash = MutableStateFlow<CrashUi?>(null)
    /** Dernière fermeture brutale enregistrée (null : aucune). */
    val crash: StateFlow<CrashUi?> = _crash.asStateFlow()

    /** Fermeture mise en avant : plus affichée en haut des Réglages. */
    fun markCrashSeen() {
        val report = crashReport ?: return
        crashLog.markSeen(report)
        _crash.update { it?.copy(unseen = false) }
    }

    fun clearCrash() {
        crashReport = null
        _crash.value = null
        viewModelScope.launch(Dispatchers.IO) { crashLog.clear() }
    }

    private fun loadCrash() {
        viewModelScope.launch {
            val report = withContext(Dispatchers.IO) { crashLog.read() }
            crashReport = report
            _crash.value = report?.let { crashUi(it, unseen = crashLog.isUnseen(it)) }
        }
    }

    // --- Apparence --------------------------------------------------------

    val themeMode: StateFlow<ThemeMode> = prefs.themeMode
    val preferThemeImage: StateFlow<Boolean> = prefs.preferThemeImage
    val homeSections: StateFlow<Set<HomeSection>> = prefs.homeSections
    val navTabs: StateFlow<Set<NavTab>> = prefs.navTabs

    private val _themeImage = MutableStateFlow<ImageBitmap?>(null)
    /** Aperçu de l'image de thème de ce téléphone (null : aucune). */
    val themeImage: StateFlow<ImageBitmap?> = _themeImage.asStateFlow()

    private val _imageBusy = MutableStateFlow(false)
    val imageBusy: StateFlow<Boolean> = _imageBusy.asStateFlow()

    fun setThemeMode(mode: ThemeMode) = prefs.setThemeMode(mode)
    fun setPreferThemeImage(value: Boolean) = prefs.setPreferThemeImage(value)
    fun setHomeSectionVisible(section: HomeSection, visible: Boolean) = prefs.setHomeSectionVisible(section, visible)
    fun setNavTabVisible(tab: NavTab, visible: Boolean) = prefs.setNavTabVisible(tab, visible)

    fun saveThemeImage(uri: Uri) {
        if (_imageBusy.value) return
        _imageBusy.value = true
        launchAction {
            try {
                if (!themeImages.save(uri)) showMessage("Image impossible à utiliser : essaie une autre image.")
                loadThemeImage()
            } finally {
                _imageBusy.value = false
            }
        }
    }

    fun clearThemeImage() = launchAction {
        themeImages.clear()
        _themeImage.value = null
    }

    private fun loadThemeImage() {
        viewModelScope.launch {
            _themeImage.value = withContext(Dispatchers.IO) {
                val file = themeImages.file
                if (file.exists()) runCatching { BitmapFactory.decodeFile(file.path)?.asImageBitmap() }.getOrNull() else null
            }
        }
    }

    // --- Calendrier et widgets -------------------------------------------

    val showPeriodInCalendar: StateFlow<Boolean> = prefs.showPeriodInCalendar
    val showPeriodInWidget: StateFlow<Boolean> = prefs.showPeriodInWidget
    val widgetFontScale: StateFlow<WidgetFontScale> = prefs.widgetFontScale

    fun setShowPeriodInCalendar(value: Boolean) = prefs.setShowPeriodInCalendar(value)
    fun setShowPeriodInWidget(value: Boolean) = prefs.setShowPeriodInWidget(value)
    fun setWidgetFontScale(scale: WidgetFontScale) = prefs.setWidgetFontScale(scale)

    // --- Mises à jour -------------------------------------------------------

    private val updates = container.updateManager

    val updateCheck: StateFlow<UpdateCheckState> = updates.checkState
    val currentVersion: String = updates.currentVersion
    val autoUpdateCheck: Boolean = updates.autoCheckEnabled

    fun checkForUpdate() = updates.checkNow()

    /** Rouvre la feuille de la mise à jour connue (même remise à plus tard). */
    fun showUpdate() = updates.showPrompt()

    // En DERNIER : les propriétés sont initialisées dans l'ordre du fichier.
    // Placé plus haut, ce bloc lançait loadThemeImage()/loadCrash() avant que
    // `_themeImage`, `_crash` et `crashLog` existent (null) : NullPointerException
    // à l'ouverture des Réglages, appli fermée.
    init {
        // Nom, « ensemble depuis » et partenaire à jour (silencieux hors ligne : l'espace gardé suffit).
        viewModelScope.launch {
            try {
                repository.refreshSpace()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Hors ligne : on garde l'espace en cache.
            }
        }
        loadThemeImage()
        loadCrash()
    }
}
