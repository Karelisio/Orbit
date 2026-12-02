package io.karelisio.orbit.data.legacy

import android.content.Context
import androidx.core.content.edit
import io.karelisio.orbit.data.prefs.SessionStore
import io.karelisio.orbit.data.prefs.WennTokenStore

/**
 * Reprise d'une installation de l'appli Capacitor (même applicationId : ses
 * Preferences "CapacitorStorage" sont toujours là) : appairage du téléphone et
 * jeton Wenn, recopiés par la passerelle 2.0 (src/lib/nativeHandoff.ts). Les
 * copies hors ligne ne sont pas reprises : le curseur part de 0, la première
 * sync refait un pull complet. Les deux clés sont supprimées ensuite.
 */
class CapacitorMigration(
    context: Context,
    private val sessionStore: SessionStore,
    private val wennTokens: WennTokenStore,
    private val onSessionRestored: () -> Unit = {}
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Vrai s'il reste quelque chose à reprendre ou à nettoyer. */
    fun hasLegacyData(): Boolean = ALL_KEYS.any(prefs::contains)

    fun run() {
        if (!hasLegacyData()) return
        val restored = parseLegacyDevice(prefs.getString(KEY_DEVICE, null))
            ?.let(sessionStore::restoreFromCapacitor) == true
        if (restored) onSessionRestored()
        parseLegacyWennToken(prefs.getString(KEY_WENN_TOKEN, null))?.let(wennTokens::restoreFromCapacitor)
        prefs.edit { ALL_KEYS.forEach(::remove) }
    }

    companion object {
        const val PREFS_NAME = "CapacitorStorage"
        const val KEY_DEVICE = "orbit-device"
        const val KEY_WENN_TOKEN = "orbit-wenn-token"
        private val ALL_KEYS = listOf(KEY_DEVICE, KEY_WENN_TOKEN)
    }
}
