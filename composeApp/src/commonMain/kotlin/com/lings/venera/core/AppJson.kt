package com.lings.venera.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

val AppJson =
    Json {
        allowStructuredMapKeys = true
        coerceInputValues = true
        encodeDefaults = true
        explicitNulls = false
        ignoreUnknownKeys = true
        isLenient = true
    }

fun JsonObject.string(name: String): String? =
    (this[name] as? JsonPrimitive)?.contentOrNull

fun JsonObject.string(vararg names: String): String? =
    names.firstNotNullOfOrNull(this::string)

fun JsonObject.boolean(name: String): Boolean? =
    (this[name] as? JsonPrimitive)?.booleanOrNull

fun JsonObject.int(name: String): Int? =
    (this[name] as? JsonPrimitive)?.intOrNull

fun JsonObject.long(name: String): Long? =
    (this[name] as? JsonPrimitive)?.longOrNull

fun JsonObject.double(name: String): Double? =
    (this[name] as? JsonPrimitive)?.doubleOrNull

fun JsonObject.array(name: String): JsonArray? = this[name] as? JsonArray

fun JsonObject.obj(name: String): JsonObject? = this[name] as? JsonObject
