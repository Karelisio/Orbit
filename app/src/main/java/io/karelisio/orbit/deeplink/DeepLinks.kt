package io.karelisio.orbit.deeplink

import io.karelisio.orbit.logic.parseDateParam
import java.net.URI
import java.net.URISyntaxException
import java.net.URLDecoder
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// Lien profond io.karelisio.orbit://calendar?date=aaaa-mm-jj (tap sur un jour
// du widget Calendrier, tap sur un rappel) : portage de src/lib/deepLink.ts.

const val DEEP_LINK_SCHEME = "io.karelisio.orbit"
private const val CALENDAR_HOST = "calendar"

/** Lien qui ouvre le calendrier sur [date]. */
fun calendarLink(date: LocalDate): String = "$DEEP_LINK_SCHEME://$CALENDAR_HOST?date=$date"

/**
 * Jour demandé par un lien `io.karelisio.orbit://calendar?date=…` ; null pour
 * tout autre lien, une URL malformée ou une date invalide (validée par
 * [parseDateParam], comme sur le web).
 */
fun calendarDateFromLink(url: String?): LocalDate? {
    if (url.isNullOrBlank()) return null
    val uri = try {
        URI(url.trim())
    } catch (_: URISyntaxException) {
        return null
    }
    if (!DEEP_LINK_SCHEME.equals(uri.scheme, ignoreCase = true) || uri.host != CALENDAR_HOST) return null
    val raw = uri.rawQuery?.split('&')
        ?.map { it.split('=', limit = 2) }
        ?.firstOrNull { it.size == 2 && it[0] == "date" }
        ?.get(1)
        ?: return null
    val decoded = runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrNull()
    return parseDateParam(decoded)?.let(LocalDate::parse)
}

/** Demande d'ouverture du calendrier sur [date] ([id] croissant : deux taps sur le même jour restent distincts). */
data class CalendarOpenRequest(val id: Long, val date: LocalDate)

/**
 * Dernière demande d'ouverture du calendrier reçue par lien profond, gardée
 * pour le processus : l'activité peut la recevoir avant que la navigation
 * soit composée (démarrage à froid). Deux consommateurs indépendants, chacun
 * une seule fois par demande : la navigation (onglet Calendrier) et le
 * calendrier (jour sélectionné, relu même s'il est déjà affiché). Une
 * recréation de l'activité (rotation) ne rejoue donc rien.
 */
class CalendarOpenRequests {
    private val sequence = AtomicLong(0)
    private val navigated = AtomicLong(0)
    private val selected = AtomicLong(0)
    private val _latest = MutableStateFlow<CalendarOpenRequest?>(null)
    val latest: StateFlow<CalendarOpenRequest?> = _latest.asStateFlow()

    fun request(date: LocalDate) {
        _latest.value = CalendarOpenRequest(sequence.incrementAndGet(), date)
    }

    /** Vrai la première fois seulement : la navigation doit ouvrir le calendrier. */
    fun claimNavigation(request: CalendarOpenRequest): Boolean = claim(navigated, request.id)

    /** Vrai la première fois seulement : le calendrier doit sélectionner ce jour. */
    fun claimSelection(request: CalendarOpenRequest): Boolean = claim(selected, request.id)

    /** Espace quitté : demande en attente oubliée. */
    fun clear() {
        _latest.value = null
    }

    private fun claim(handled: AtomicLong, id: Long): Boolean {
        while (true) {
            val current = handled.get()
            if (id <= current) return false
            if (handled.compareAndSet(current, id)) return true
        }
    }
}
