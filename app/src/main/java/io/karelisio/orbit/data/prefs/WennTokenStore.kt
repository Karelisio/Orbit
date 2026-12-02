package io.karelisio.orbit.data.prefs

import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Jeton `orb_…` de liaison avec Wenn (Wenn → Réglages → « Lier à Orbit »),
 * gardé sur ce téléphone (SharedPreferences "orbit_wenn"). Réglage de
 * l'appareil : il survit à l'espace quitté, comme dans l'appli web. Lecture
 * du cycle : [io.karelisio.orbit.wenn.WennRepository].
 */
class WennTokenStore(private val prefs: SharedPreferences) {
    private val _token = MutableStateFlow(prefs.getString(KEY_TOKEN, null)?.takeIf(::isWennToken))
    val token: StateFlow<String?> = _token.asStateFlow()

    /** Enregistre un jeton collé (espaces retirés) ; false s'il ne ressemble pas à un jeton Wenn. */
    fun set(raw: String): Boolean {
        val token = raw.trim()
        if (!isWennToken(token)) return false
        prefs.edit { putString(KEY_TOKEN, token) }
        _token.value = token
        return true
    }

    fun clear() {
        prefs.edit { remove(KEY_TOKEN) }
        _token.value = null
    }

    /** Reprise de l'appli Capacitor : seulement si aucun jeton natif n'existe déjà. */
    fun restoreFromCapacitor(token: String): Boolean {
        if (_token.value != null) return false
        return set(token)
    }

    companion object {
        const val PREFS_NAME = "orbit_wenn"
        private const val KEY_TOKEN = "token"
        const val TOKEN_PREFIX = "orb_"

        fun isWennToken(value: String): Boolean =
            value.startsWith(TOKEN_PREFIX) && value.length > TOKEN_PREFIX.length && value.none { it.isWhitespace() }
    }
}
