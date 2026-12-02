package io.karelisio.orbit.ui

import io.karelisio.orbit.data.api.ApiException
import io.karelisio.orbit.data.model.RefusedException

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
