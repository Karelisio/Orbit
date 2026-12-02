package io.karelisio.orbit.logic

import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime

// Dates reçues de l'extérieur (portage de src/lib/localDate.ts).

private val DATE_PARAM = Regex("""^\d{4}-\d{2}-\d{2}$""")

/**
 * Date « aaaa-mm-jj » reçue d'un lien (io.karelisio.orbit://calendar?date=...)
 * ou d'un paramètre : renvoyée telle quelle si le jour existe, sinon null.
 */
fun parseDateParam(value: String?): String? {
    if (value == null || !DATE_PARAM.matches(value)) return null
    return if (runCatching { LocalDate.parse(value) }.isSuccess) value else null
}

/**
 * Horodatage ISO du Worker (« 2026-09-30T07:00:00.000Z », ou avec décalage
 * « +02:00 ») en Instant ; null s'il est illisible.
 */
fun parseTimestamp(value: String?): Instant? =
    value?.let { runCatching { OffsetDateTime.parse(it.trim().replace(' ', 'T')).toInstant() }.getOrNull() }
