package io.karelisio.orbit.ui.settings

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.viewModelScope
import io.karelisio.orbit.data.AppContainer
import io.karelisio.orbit.data.api.SpaceInfo
import io.karelisio.orbit.data.model.Role
import io.karelisio.orbit.data.prefs.HomeSection
import io.karelisio.orbit.data.prefs.NavTab
import io.karelisio.orbit.data.prefs.WidgetFontScale
import io.karelisio.orbit.ui.OrbitScreenViewModel
import io.karelisio.orbit.ui.theme.ThemeMode
import io.karelisio.orbit.ui.userMessage
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Code d'appairage affiché en grand ([forMe] = pour un autre de mes téléphones). */
data class PairingCodeUi(val code: String, val expiresAt: Long, val forMe: Boolean)

/** Réglages : espace, Wenn, apparence, calendrier et widgets (préférences de CET appareil). */
class SettingsViewModel(private val container: AppContainer) : OrbitScreenViewModel() {
    private val repository = container.repository
    private val prefs = container.prefsStore
    private val themeImages = container.themeImageStore
    private val wennTokens = container.wennTokenStore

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
    }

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

    /** Wenn relié sur ce téléphone (jeton `orb_…` gardé). */
    val wennLinked: StateFlow<Boolean> = container.wennRepository.linked

    private val _wennError = MutableStateFlow<String?>(null)
    val wennError: StateFlow<String?> = _wennError.asStateFlow()

    /**
     * Garde le jeton collé. Point d'extension du jalon 5 : vérifier le jeton
     * auprès de Wenn (`GET /orbit/summary` : 401 = jeton refusé, 403 = mauvaise
     * route) et y enregistrer le jeton FCM (`POST /orbit/register`) AVANT de le
     * garder ; pour l'instant, seule la forme du jeton est vérifiée.
     */
    fun linkWenn(raw: String, onLinked: () -> Unit) {
        if (!wennTokens.set(raw)) {
            _wennError.value = "Ce n’est pas un jeton Wenn : il commence par « orb_ » (Wenn → Réglages → « Lier à Orbit »)."
            return
        }
        _wennError.value = null
        onLinked()
    }

    fun clearWennError() {
        _wennError.value = null
    }

    /** Délie Wenn sur ce téléphone (jalon 5 : `DELETE /orbit/register` d'abord). */
    fun unlinkWenn() {
        wennTokens.clear()
        container.wennRepository.clearCache()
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
}
