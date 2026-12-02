package io.karelisio.orbit.data.db

import androidx.room.TypeConverter
import io.karelisio.orbit.data.model.OrbitJson
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer

/** `reminder_minutes_before` : tableau d'entiers gardé en JSON (« [15,1440] »), comme en D1. */
class Converters {
    @TypeConverter
    fun minutesToJson(value: List<Int>): String = OrbitJson.encodeToString(MINUTES, value)

    @TypeConverter
    fun jsonToMinutes(value: String?): List<Int> =
        value?.let { runCatching { OrbitJson.decodeFromString(MINUTES, it) }.getOrNull() } ?: emptyList()

    private companion object {
        val MINUTES = ListSerializer(Int.serializer())
    }
}
