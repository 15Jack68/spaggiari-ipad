package it.restyle.classeviva

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

// Piccole funzioni con i nomi di org.json, così il codice che legge le risposte dell'API resta com'era.

internal fun parseObj(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

private fun JsonObject.prim(k: String): JsonPrimitive? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }

internal fun JsonObject.isNull(k: String): Boolean = this[k] == null || this[k] is JsonNull
internal fun JsonObject.str(k: String): String = prim(k)?.content ?: ""
internal fun JsonObject.optString(k: String): String = str(k)
internal fun JsonObject.getString(k: String): String =
    prim(k)?.content ?: throw NoSuchElementException("Manca il campo $k")
internal fun JsonObject.optInt(k: String, def: Int = 0): Int = prim(k)?.intOrNull ?: def
internal fun JsonObject.optLong(k: String, def: Long = 0L): Long = prim(k)?.longOrNull ?: def
internal fun JsonObject.optDouble(k: String, def: Double = Double.NaN): Double = prim(k)?.doubleOrNull ?: def
internal fun JsonObject.optBoolean(k: String, def: Boolean = false): Boolean = prim(k)?.booleanOrNull ?: def
internal fun JsonObject.optJSONArray(k: String): JsonArray? = this[k] as? JsonArray
internal fun JsonObject.optJSONObject(k: String): JsonObject? = this[k] as? JsonObject

internal fun JsonArray.length(): Int = size
internal fun JsonArray.getJSONObject(i: Int): JsonObject = this[i].jsonObject
