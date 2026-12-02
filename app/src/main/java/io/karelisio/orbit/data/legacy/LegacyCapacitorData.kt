package io.karelisio.orbit.data.legacy

import io.karelisio.orbit.data.model.OrbitJson
import io.karelisio.orbit.data.model.Role
import io.karelisio.orbit.data.prefs.Session
import io.karelisio.orbit.data.prefs.WennTokenStore
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

// Lecture pure des valeurs recopiées par l'appli Capacitor dans ses
// Preferences (src/lib/nativeHandoff.ts) : "orbit-device" (JSON de
// AuthContext.tsx) et "orbit-wenn-token" (chaîne brute `orb_…`).

private fun parseJson(raw: String?): JsonElement? =
    raw?.takeIf { it.isNotBlank() }?.let { runCatching { OrbitJson.parseToJsonElement(it) }.getOrNull() }

private fun JsonObject.string(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotEmpty() }

/**
 * `{token, member_id, household_id, role}` → session, null si incomplet ou
 * illisible. Rôle absent ou inconnu : partenaire (corrigé par le `space` de la
 * première sync).
 */
fun parseLegacyDevice(raw: String?): Session? {
    val obj = parseJson(raw) as? JsonObject ?: return null
    val token = obj.string("token") ?: return null
    val member = obj.string("member_id") ?: return null
    val household = obj.string("household_id") ?: return null
    val role = Role.fromWire(obj.string("role")) ?: Role.PARTNER
    return Session(token, member, household, role)
}

/** Jeton Wenn brut (`orb_…`, éventuellement entre guillemets JSON) ; null s'il n'en a pas la forme. */
fun parseLegacyWennToken(raw: String?): String? {
    val trimmed = raw?.trim() ?: return null
    val unquoted = if (trimmed.length >= 2 && trimmed.startsWith('"') && trimmed.endsWith('"')) {
        (parseJson(trimmed) as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim() ?: return null
    } else {
        trimmed
    }
    return unquoted.takeIf(WennTokenStore::isWennToken)
}
