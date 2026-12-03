package com.lings.venera.source

import com.lings.venera.core.AppJson
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class JsValuesTest {
    @Test
    fun roundTripsNestedUnicodeBridgeValues() {
        val original =
            mapOf(
                "text" to "\u4e2d\u6587 😀",
                "\u4e2d\u6587\u952e" to "\u503c",
                "zero\u0000key" to "zero\u0000value",
                "values" to listOf("ASCII", "\u65e5\u672c\u8a9e"),
            )

        assertEquals(original, original.toJsBridgeValue().fromJsBridgeValue())
    }

    @Test
    fun preservesOrdinaryObjectsThatUseTheUtf8SentinelKey() {
        val original = mapOf("__venera_bridge_utf8__" to "ordinary value")

        assertEquals(original, original.fromJsBridgeValue())
    }

    @Test
    fun escapesReservedBridgeKeysInOrdinaryObjects() {
        val bytes = byteArrayOf(0x41)
        val original =
            mapOf(
                "__venera_bridge_utf8__" to bytes,
                "__venera_bridge_json__" to "\"ordinary JSON string\"",
                "__venera_bridge_uri__" to "%22ordinary%20URI%20string%22",
                "__venera_bridge_key__:custom" to "prefix",
                "__proto__" to "prototype value",
                "constructor" to "constructor value",
            )

        val restored = assertIs<Map<*, *>>(original.toJsBridgeValue().fromJsBridgeValue())
        assertEquals(original.keys, restored.keys)
        assertContentEquals(bytes, restored["__venera_bridge_utf8__"] as? ByteArray)
        assertEquals("prefix", restored["__venera_bridge_key__:custom"])
        assertEquals(original["__venera_bridge_json__"], restored["__venera_bridge_json__"])
        assertEquals(original["__venera_bridge_uri__"], restored["__venera_bridge_uri__"])
        assertEquals("prototype value", restored["__proto__"])
        assertEquals("constructor value", restored["constructor"])
    }

    @Test
    fun rejectsMalformedUtf8BridgePayloads() {
        assertFails {
            mapOf("__venera_bridge_utf8__" to byteArrayOf(0xFF.toByte())).fromJsBridgeValue()
        }
    }

    @Test
    fun rejectsMalformedEncodedBridgeKeys() {
        assertFails {
            mapOf("__venera_bridge_key__:not-hex" to "value").fromJsBridgeValue()
        }
    }

    @Test
    fun rejectsInvalidTextEnvelopes() {
        assertFails { mapOf("__venera_bridge_json__" to "{}").fromJsBridgeValue() }
        assertFails { mapOf("__venera_bridge_uri__" to "%ZZ").fromJsBridgeValue() }
        assertFails { mapOf("__venera_bridge_uri__" to "123").fromJsBridgeValue() }
    }

    @Test
    fun asciiJsonPreservesEscapesAndSurrogates() {
        val original = "\u4e2d\u6587😀\u0000\n\\\"%+\uD800"
        val encoded = JsonPrimitive(original).toString().toAsciiJson()
        assertTrue(encoded.all { it.code <= 0x7F })
        assertEquals(JsonPrimitive(original), AppJson.parseToJsonElement(encoded))
    }

    @Test
    fun rejectsExcessivelyNestedBridgeValues() {
        var nestedValue: Any? = "leaf"
        var nestedJson: JsonElement = JsonPrimitive("leaf")
        repeat(130) {
            nestedValue = listOf(nestedValue)
            nestedJson = JsonArray(listOf(nestedJson))
        }

        assertFailsWith<IllegalArgumentException> { nestedValue.fromJsBridgeValue() }
        assertFailsWith<IllegalArgumentException> { nestedValue.toJsBridgeValue() }
        assertFailsWith<IllegalArgumentException> { nestedValue.toJsonElement() }
        assertFailsWith<IllegalArgumentException> { nestedJson.toJvmValue() }
    }
}
