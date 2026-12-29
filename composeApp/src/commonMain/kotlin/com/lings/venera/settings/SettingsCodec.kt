package com.lings.venera.settings

import com.lings.venera.core.AppJson
import com.lings.venera.core.AppLogger
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.elementNames
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject

/** File compatibility stays local to preferences, independent of network and source JSON parsing. */
internal object SettingsCodec {
    private val json =
        Json(AppJson) {
            allowTrailingComma = true
            explicitNulls = true
        }
    private val serializer = AppSettings.serializer()
    private val knownKeys = serializer.descriptor.elementNames.toSet()
    private val defaults by lazy { encodeForSync(AppSettings()) }

    fun parseObject(text: String): JsonObject =
        requireNotNull(json.parseToJsonElement(text.removePrefix("\uFEFF")) as? JsonObject) {
            "Expected a settings object"
        }

    fun parseDocument(text: String): JsonObject {
        val root = parseObject(text)
        val historyOnly =
            "settings" !in root &&
                (root[SearchHistoryCodec.LEGACY_KEY] is JsonArray || root[SearchHistoryCodec.ENTRIES_KEY] is JsonArray)
        require(root["settings"] is JsonObject || historyOnly) { "Missing or invalid settings section" }
        return root
    }

    /** Omission means "keep local" in a snapshot, while null explicitly clears an optional setting. */
    fun encodeForSync(settings: AppSettings): JsonObject = json.encodeToJsonElement(serializer, settings).jsonObject

    data class Decoded(
        val settings: AppSettings,
        val preserved: JsonObject,
    )

    /**
     * Decode once on the normal path. On an incompatible field, retry just the incoming fields
     * separately so a single old representation cannot discard a user's other preferences.
     */
    fun decode(fields: JsonObject, local: AppSettings? = null): Decoded {
        val fallback = local?.let(::encodeForSync)
        val values =
            if (fallback == null) {
                fields
            } else {
                val valid = fields.filter { (key, value) -> value !== JsonNull || defaults[key] === JsonNull }
                JsonObject(fallback + valid)
            }
        val preserved = fields.filterKeys { it !in knownKeys }.toMutableMap()
        val settings =
            decodeOrNull(values) ?: run {
                val repaired = values.toMutableMap()
                for ((key, value) in fields) {
                    if (key !in knownKeys || decodeOrNull(JsonObject(mapOf(key to value))) != null) continue
                    val flag = legacyFlag(key, value as? JsonPrimitive)
                    if (flag != null) {
                        repaired[key] = flag
                        continue
                    }
                    preserved[key] = value
                    val previous = fallback?.get(key)
                    if (previous == null) repaired.remove(key) else repaired[key] = previous
                    AppLogger.warning("SettingsStore", "Skipped incompatible setting: $key")
                }
                AppJson.decodeFromJsonElement(serializer, JsonObject(repaired))
            }
        return Decoded(settings.normalized(), JsonObject(preserved))
    }

    private fun decodeOrNull(values: JsonObject): AppSettings? =
        try {
            AppJson.decodeFromJsonElement(serializer, values)
        } catch (_: SerializationException) {
            null
        }

    private fun legacyFlag(key: String, value: JsonPrimitive?): JsonPrimitive? {
        if ((defaults[key] as? JsonPrimitive)?.booleanOrNull == null) return null
        return value?.compatibleBoolean()?.let(::JsonPrimitive)
    }

    /** Retain unrecognised data locally until the user actually provides a replacement. */
    fun retain(preserved: JsonObject, encoded: JsonObject): JsonObject =
        JsonObject(
            preserved.filterKeys { key ->
                key !in knownKeys || (encoded[key] ?: JsonNull) == defaults[key]
            },
        )
}

internal fun JsonPrimitive.compatibleBoolean(): Boolean? =
    when (content) {
        "1" -> true
        "0" -> false
        else -> booleanOrNull
    }
