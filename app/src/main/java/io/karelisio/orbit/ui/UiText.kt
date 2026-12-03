package io.karelisio.orbit.ui

import io.karelisio.orbit.data.api.ApiException
import io.karelisio.orbit.data.api.SpaceInfo
import io.karelisio.orbit.data.model.RefusedException
import java.util.Locale

// Textes calculés de l'interface (purs, testés).

const val OFFLINE_MESSAGE = "Pas de connexion internet. Vérifie le réseau puis réessaie."

/** Message affichable pour une erreur d'action. */
fun userMessage(error: Throwable): String = when (error) {
    is RefusedException -> error.message ?: "Action refusée."
    is ApiException -> when {
        error.isNetwork -> OFFLINE_MESSAGE
        !error.message.isNullOrBlank() -> error.message!!
        else -> "Erreur du serveur (${error.status})."
    }
    else -> error.message?.takeIf { it.isNotBlank() } ?: "Erreur inattendue."
}

/** Erreurs de l'appairage : code refusé (404), trop d'essais (429), hors ligne. */
fun pairingErrorMessage(error: Throwable): String = when {
    error is ApiException && error.status == 404 -> "Code invalide ou expiré. Demande un nouveau code."
    error is ApiException && error.status == 429 -> "Trop d’essais. Réessaie dans 10 minutes."
    else -> userMessage(error)
}

/** Saisie du code d'appairage : chiffres seulement, 6 au plus. */
fun sanitizePairCode(input: String): String = input.filter { it in '0'..'9' }.take(PAIR_CODE_LENGTH)

const val PAIR_CODE_LENGTH = 6

/** « 1 note », « 3 notes » (singulier pour 0 et 1, comme en français). */
fun plural(count: Int, singular: String, plural: String = singular + "s"): String =
    "$count ${if (count > 1) plural else singular}"

/** Temps restant d'un code d'appairage : « 9:59 » (seconde entamée comptée, jamais négatif). */
fun formatCountdown(remainingMs: Long): String {
    val totalSeconds = (remainingMs.coerceAtLeast(0) + 999) / 1000
    return "%d:%02d".format(Locale.ROOT, totalSeconds / 60, totalSeconds % 60)
}

/** « 123 456 » : code groupé par 3 pour la lecture. */
fun groupCode(code: String): String = if (code.length == PAIR_CODE_LENGTH) code.take(3) + " " + code.drop(3) else code

/** Confirmation de « Délier ce téléphone » : prévient des modifications pas encore envoyées. */
fun unlinkMessage(pending: Int): String =
    if (pending > 0) {
        "${plural(pending, "modification")} pas encore envoyée${if (pending > 1) "s" else ""} " +
            "${if (pending > 1) "seront perdues" else "sera perdue"} si l’envoi échoue. Délier quand même ce téléphone ?"
    } else {
        "Délier ce téléphone de l’espace ? Tu pourras le relier avec un code affiché sur l’autre téléphone."
    }

/** Confirmation de départ : la titulaire supprime l'espace, le partenaire s'en délie ; Wenn jamais touché. */
fun leaveMessage(owner: Boolean): String =
    if (owner) {
        "Supprimer définitivement cet espace Orbit et toutes ses données (événements, tâches, budget, journal), " +
            "sur les deux téléphones.\n\nCela ne concerne que les données Orbit : Wenn et l’historique du cycle " +
            "ne sont jamais touchés."
    } else {
        "Tu vas te délier de cet espace. Les données de la titulaire ne sont pas affectées. " +
            "Seul Orbit est concerné : Wenn n’est jamais touché."
    }

/** Mot à taper pour confirmer la suppression de l'espace (casse et espaces ignorés). */
const val DELETE_CONFIRMATION = "SUPPRIMER"

fun isDeleteConfirmation(input: String): Boolean = input.trim().uppercase(Locale.ROOT) == DELETE_CONFIRMATION

/** Nom de l'autre membre dans les choix (le Worker ne connaît pas encore de prénom). */
const val PARTNER_LABEL = "Partenaire"

/**
 * Options de « Pour qui » : Ensemble (null), Moi, puis l'autre membre dès que
 * l'espace en a un ([partnerId] = `SpaceStore.partnerOf`).
 */
fun assigneeOptions(memberId: String?, partnerId: String?): List<Pair<String, String?>> = buildList {
    add("Ensemble" to null)
    if (memberId != null) add("Moi" to memberId)
    if (partnerId != null && partnerId != memberId) add(PARTNER_LABEL to partnerId)
}

/**
 * Pourquoi l'option « Partenaire » manque : l'espace (déjà lu) n'a qu'un
 * membre. Null s'il en a deux, ou tant qu'il n'est pas encore lu.
 */
fun missingPartnerHint(space: SpaceInfo?): String? =
    if (space != null && (space.couple.ownerId == null || space.couple.partnerId == null)) {
        "Ton/ta partenaire n’a pas encore rejoint cet espace : Réglages → « Lier mon/ma partenaire »."
    } else {
        null
    }
