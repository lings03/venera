package com.lings.venera.source

import com.dokar.quickjs.binding.JsObject
import com.lings.venera.core.AppJson
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import java.net.URLDecoder

internal fun Any?.toJsonElement(): JsonElement = toJsonElement(depth = 0)

private fun Any?.toJsonElement(depth: Int): JsonElement =
    when (this) {
        null -> {
            JsonNull
        }

        is JsonElement -> {
            this
        }

        is Boolean -> {
            JsonPrimitive(this)
        }

        is Byte -> {
            JsonPrimitive(toInt())
        }

        is Short -> {
            JsonPrimitive(toInt())
        }

        is Int -> {
            JsonPrimitive(this)
        }

        is Long -> {
            JsonPrimitive(this)
        }

        is Float -> {
            JsonPrimitive(this)
        }

        is Double -> {
            JsonPrimitive(this)
        }

        is Number -> {
            JsonPrimitive(toDouble())
        }

        is String -> {
            JsonPrimitive(this)
        }

        is ByteArray -> {
            JsonArray(map { byte -> JsonPrimitive(byte.toInt() and 0xFF) })
        }

        is Array<*> -> {
            requireBridgeDepth(depth)
            JsonArray(map { value -> value.toJsonElement(depth + 1) })
        }

        is Iterable<*> -> {
            requireBridgeDepth(depth)
            JsonArray(map { value -> value.toJsonElement(depth + 1) })
        }

        is Map<*, *> -> {
            requireBridgeDepth(depth)
            JsonObject(
                entries.associate { (key, value) -> key.toString() to value.toJsonElement(depth + 1) },
            )
        }

        else -> {
            JsonPrimitive(toString())
        }
    }

internal fun JsonElement.toJvmValue(): Any? = toJvmValue(depth = 0)

private fun JsonElement.toJvmValue(depth: Int): Any? =
    when (this) {
        JsonNull -> {
            null
        }

        is JsonObject -> {
            requireBridgeDepth(depth)
            mapValues { (_, value) -> value.toJvmValue(depth + 1) }
        }

        is JsonArray -> {
            requireBridgeDepth(depth)
            map { value -> value.toJvmValue(depth + 1) }
        }

        is JsonPrimitive -> {
            if (isString) {
                contentOrNull
            } else {
                booleanOrNull ?: longOrNull ?: doubleOrNull ?: contentOrNull
            }
        }
    }

internal fun Any?.asStringMap(): Map<String, String> =
    (this as? Map<*, *>)?.entries?.associate { (key, value) -> key.toString() to value.toString() }.orEmpty()

internal fun Any?.asObjectMap(): Map<String, Any?> =
    when (this) {
        is JsObject -> entries.associate { (key, value) -> key to value }
        is Map<*, *> -> entries.associate { (key, value) -> key.toString() to value }
        else -> emptyMap()
    }

internal fun Any?.fromJsBridgeValue(): Any? = fromJsBridgeValue(depth = 0)

private fun Any?.fromJsBridgeValue(depth: Int): Any? =
    when (this) {
        is Map<*, *> -> {
            requireBridgeDepth(depth)
            val utf8Bytes = get(JS_UTF8_VALUE_KEY) as? ByteArray
            val jsonText = get(JS_JSON_VALUE_KEY) as? String
            val uriText = get(JS_URI_VALUE_KEY) as? String
            when {
                size == 1 && utf8Bytes != null -> {
                    utf8Bytes.decodeToString(throwOnInvalidSequence = true)
                }

                size == 1 && jsonText != null -> {
                    jsonText.decodeBridgeString()
                }

                size == 1 && uriText != null -> {
                    uriText.decodeJsResult().decodeBridgeString()
                }

                else -> {
                    entries.associate { (key, value) ->
                        key.toString().fromJsBridgeKey() to value.fromJsBridgeValue(depth + 1)
                    }
                }
            }
        }

        is Array<*> -> {
            requireBridgeDepth(depth)
            map { value -> value.fromJsBridgeValue(depth + 1) }
        }

        is Iterable<*> -> {
            requireBridgeDepth(depth)
            map { value -> value.fromJsBridgeValue(depth + 1) }
        }

        else -> {
            this
        }
    }

internal fun Any?.toJsBridgeValue(): Any? = toJsBridgeValue(depth = 0)

private fun Any?.toJsBridgeValue(depth: Int): Any? =
    when (this) {
        is String -> {
            if (isAscii()) this else JsObject(mapOf(JS_JSON_VALUE_KEY to JsonPrimitive(this).toString().toAsciiJson()))
        }

        is JsObject -> {
            requireBridgeDepth(depth)
            JsObject(entries.associate { (key, value) -> key.toJsBridgeKey() to value.toJsBridgeValue(depth + 1) })
        }

        is Map<*, *> -> {
            requireBridgeDepth(depth)
            JsObject(
                entries.associate { (key, value) ->
                    key.toString().toJsBridgeKey() to value.toJsBridgeValue(depth + 1)
                },
            )
        }

        is Array<*> -> {
            requireBridgeDepth(depth)
            map { value -> value.toJsBridgeValue(depth + 1) }
        }

        is Iterable<*> -> {
            requireBridgeDepth(depth)
            map { value -> value.toJsBridgeValue(depth + 1) }
        }

        else -> {
            this
        }
    }

internal fun Throwable.rethrowIfFatal() {
    if (this is Error) throw this
}

internal fun JsonElement.toJsonString(): String = AppJson.encodeToString(JsonElement.serializer(), this)

// JNI strings cannot safely carry NUL and supplementary Unicode characters.
internal fun String.toAsciiJson(): String {
    val first = indexOfFirst { it.code > 0x7F }
    if (first < 0) return this
    return buildString(length + 16) {
        append(this@toAsciiJson, 0, first)
        for (index in first until this@toAsciiJson.length) {
            val code = this@toAsciiJson[index].code
            if (code <= 0x7F) {
                append(code.toChar())
            } else {
                append("\\u")
                append(HEX_DIGITS[(code ushr 12) and 15])
                append(HEX_DIGITS[(code ushr 8) and 15])
                append(HEX_DIGITS[(code ushr 4) and 15])
                append(HEX_DIGITS[code and 15])
            }
        }
    }
}

internal fun String.decodeJsResult(): String = URLDecoder.decode(this, "UTF-8")

private fun String.decodeBridgeString(): String {
    val value = AppJson.parseToJsonElement(this)
    require(value is JsonPrimitive && value.isString) { "Invalid bridge string" }
    return value.content
}

private fun String.isAscii(): Boolean {
    for (character in this) {
        if (character.code == 0 || character.code > 0x7F) return false
    }
    return true
}

private fun String.toJsBridgeKey(): String {
    if (isSafeJsBridgeKey() && this !in jsBridgeReservedKeys && !startsWith(JS_BRIDGE_KEY_PREFIX)) return this
    return JS_BRIDGE_KEY_PREFIX +
        encodeToByteArray().joinToString(separator = "") { byte ->
            (byte.toInt() and 0xFF).toString(16).padStart(2, '0')
        }
}

private fun String.isSafeJsBridgeKey(): Boolean {
    for (character in this) {
        if (character.code !in 0x20..0x7E) return false
    }
    return true
}

private fun String.fromJsBridgeKey(): String {
    if (!startsWith(JS_BRIDGE_KEY_PREFIX)) return this
    val hex = removePrefix(JS_BRIDGE_KEY_PREFIX)
    require(hex.isNotEmpty() && hex.length % 2 == 0) { "Invalid encoded bridge key" }
    val bytes =
        ByteArray(hex.length / 2) { index ->
            val offset = index * 2
            val high = hex[offset].digitToIntOrNull(16) ?: error("Invalid encoded bridge key")
            val low = hex[offset + 1].digitToIntOrNull(16) ?: error("Invalid encoded bridge key")
            ((high shl 4) or low).toByte()
        }
    return bytes.decodeToString(throwOnInvalidSequence = true)
}

private fun requireBridgeDepth(depth: Int) {
    require(depth < MAX_BRIDGE_VALUE_DEPTH) { "Bridge value nesting is too deep" }
}

private const val JS_UTF8_VALUE_KEY = "__venera_bridge_utf8__"
private const val JS_JSON_VALUE_KEY = "__venera_bridge_json__"
private const val JS_URI_VALUE_KEY = "__venera_bridge_uri__"
private const val JS_BRIDGE_KEY_PREFIX = "__venera_bridge_key__:"
private const val MAX_BRIDGE_VALUE_DEPTH = 128
private const val HEX_DIGITS = "0123456789abcdef"
private val jsBridgeReservedKeys =
    setOf(JS_UTF8_VALUE_KEY, JS_JSON_VALUE_KEY, JS_URI_VALUE_KEY, "__proto__", "constructor", "prototype")
