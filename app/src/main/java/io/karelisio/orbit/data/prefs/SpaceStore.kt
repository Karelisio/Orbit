package io.karelisio.orbit.data.prefs

import android.content.SharedPreferences
import androidx.core.content.edit
import io.karelisio.orbit.data.api.SpaceInfo
import io.karelisio.orbit.data.model.OrbitJson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Espace courant (nom, « ensemble depuis », titulaire, partenaire, rôle),
 * tel que le Worker le renvoie (`GET /me`, `PUT /couple`, chaque `POST /sync`).
 * Gardé dans les SharedPreferences "orbit_space" pour un lancement hors ligne
 * (équivalent du cache `orbit-couple-cache-*` de l'appli web).
 */
class SpaceStore(private val prefs: SharedPreferences) {
    private val _space = MutableStateFlow(read())
    val space: StateFlow<SpaceInfo?> = _space.asStateFlow()

    fun save(space: SpaceInfo) {
        if (_space.value == space) return
        prefs.edit { putString(KEY_SPACE, OrbitJson.encodeToString(SpaceInfo.serializer(), space)) }
        _space.value = space
    }

    fun clear() {
        prefs.edit { remove(KEY_SPACE) }
        _space.value = null
    }

    private fun read(): SpaceInfo? =
        prefs.getString(KEY_SPACE, null)?.let {
            runCatching { OrbitJson.decodeFromString(SpaceInfo.serializer(), it) }.getOrNull()
        }

    companion object {
        const val PREFS_NAME = "orbit_space"
        private const val KEY_SPACE = "space"

        /** Id de l'autre membre de l'espace vu par [memberId] (null tant qu'il n'y a pas de partenaire). */
        fun partnerOf(space: SpaceInfo?, memberId: String?): String? {
            if (space == null || memberId == null) return null
            return if (space.couple.ownerId == memberId) space.couple.partnerId else space.couple.ownerId
        }
    }
}
