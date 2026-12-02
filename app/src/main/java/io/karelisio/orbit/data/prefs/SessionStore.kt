package io.karelisio.orbit.data.prefs

import android.content.SharedPreferences
import androidx.core.content.edit
import io.karelisio.orbit.data.api.ApiClient
import io.karelisio.orbit.data.api.PairResponse
import io.karelisio.orbit.data.model.RefusedException
import io.karelisio.orbit.data.model.Role
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Téléphone appairé à un espace : jeton Bearer (le Worker n'en garde que le
 * SHA-256), id du membre (la personne), de l'espace et rôle (titulaire ou
 * partenaire).
 */
data class Session(
    val token: String,
    val memberId: String,
    val householdId: String,
    val role: Role
)

/**
 * Session du téléphone (plus de compte), gardée dans les SharedPreferences
 * privées "orbit_session". Remplace `AuthContext` de l'appli web.
 *
 * @param wipeData efface toutes les données locales de l'espace (Room :
 *   tables, file, curseur, journal d'erreurs).
 */
class SessionStore(
    private val prefs: SharedPreferences,
    private val api: () -> ApiClient,
    private val wipeData: suspend () -> Unit
) {
    private val _session = MutableStateFlow(readSession())
    val session: StateFlow<Session?> = _session.asStateFlow()

    private val wipeListeners = CopyOnWriteArrayList<suspend () -> Unit>()

    /** Installation reprise de l'appli Capacitor (session récupérée). */
    val migratedFromCapacitor: Boolean
        get() = prefs.getBoolean(KEY_MIGRATED, false)

    /** « Nettoyeur » appelé après chaque [wipeLocal] (espace, WorkManager, widgets, rappels…). */
    fun addWipeListener(listener: suspend () -> Unit) {
        wipeListeners += listener
    }

    /** Nouvel espace : ce téléphone en devient la titulaire. */
    suspend fun pairCreate(name: String): Session = adopt(api().pairCreate(name.trim().ifEmpty { null }))

    /** Rejoint un espace avec le code à 6 chiffres affiché par un autre téléphone. */
    suspend fun pairJoin(code: String): Session {
        val normalized = normalizePairCode(code) ?: throw RefusedException(INVALID_CODE)
        return adopt(api().pairJoin(normalized))
    }

    /** Rôle renvoyé par le Worker (`space.role`) : suit un éventuel changement côté serveur. */
    fun updateRole(role: Role) {
        val current = _session.value ?: return
        if (current.role == role) return
        write(current.copy(role = role))
    }

    /**
     * Efface session, données locales, curseur et journal, puis appelle les
     * nettoyeurs ([addWipeListener]). Un nettoyeur en échec n'empêche pas les
     * suivants.
     */
    suspend fun wipeLocal() {
        prefs.edit {
            remove(KEY_TOKEN)
            remove(KEY_MEMBER)
            remove(KEY_HOUSEHOLD)
            remove(KEY_ROLE)
        }
        _session.value = null
        wipeData()
        for (listener in wipeListeners) {
            try {
                listener()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Un nettoyeur en échec n'empêche pas les suivants.
            }
        }
    }

    /**
     * Reprise de la session de l'appli Capacitor : seulement s'il n'y a pas
     * déjà une session native. Renvoie true si elle a été reprise.
     */
    fun restoreFromCapacitor(session: Session): Boolean {
        if (_session.value != null) return false
        write(session)
        prefs.edit { putBoolean(KEY_MIGRATED, true) }
        return true
    }

    /** Un autre espace a pu être gardé avant (réinstallation, test) : on part propre. */
    private suspend fun adopt(response: PairResponse): Session {
        val session = Session(
            token = response.token,
            memberId = response.memberId,
            householdId = response.householdId,
            role = Role.fromWire(response.role) ?: Role.PARTNER
        )
        wipeLocal()
        write(session)
        return session
    }

    private fun write(session: Session) {
        prefs.edit {
            putString(KEY_TOKEN, session.token)
            putString(KEY_MEMBER, session.memberId)
            putString(KEY_HOUSEHOLD, session.householdId)
            putString(KEY_ROLE, session.role.wire)
        }
        _session.value = session
    }

    private fun readSession(): Session? {
        val token = prefs.getString(KEY_TOKEN, null)
        val member = prefs.getString(KEY_MEMBER, null)
        val household = prefs.getString(KEY_HOUSEHOLD, null)
        if (token.isNullOrEmpty() || member.isNullOrEmpty() || household.isNullOrEmpty()) return null
        val role = Role.fromWire(prefs.getString(KEY_ROLE, null)) ?: Role.PARTNER
        return Session(token, member, household, role)
    }

    companion object {
        const val PREFS_NAME = "orbit_session"
        private const val KEY_TOKEN = "token"
        private const val KEY_MEMBER = "member_id"
        private const val KEY_HOUSEHOLD = "household_id"
        private const val KEY_ROLE = "role"
        private const val KEY_MIGRATED = "migrated_from_capacitor"
        const val INVALID_CODE = "Le code doit contenir 6 chiffres."

        private val CODE_REGEX = Regex("^\\d{6}$")

        /** Code saisi → code envoyé (espaces retirés), null s'il n'a pas exactement 6 chiffres. */
        fun normalizePairCode(code: String): String? =
            code.filterNot { it.isWhitespace() }.takeIf { CODE_REGEX.matches(it) }
    }
}
