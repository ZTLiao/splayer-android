package com.splayer.android.data.model

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser

fun parseJson(text: String): JsonObject =
    JsonParser.parseString(text).asJsonObject

fun JsonElement?.objOrNull(): JsonObject? = if (this != null && isJsonObject) asJsonObject else null
fun JsonElement?.arrOrNull(): JsonArray? = if (this != null && isJsonArray) asJsonArray else null

fun JsonObject.str(key: String, def: String = ""): String {
    val e = get(key) ?: return def
    return if (e.isJsonNull) def else runCatching { e.asString }.getOrElse { def }
}

fun JsonObject.strOrNull(key: String): String? {
    val e = get(key) ?: return null
    return if (e.isJsonNull) null else runCatching { e.asString }.getOrNull()
}

fun JsonObject.long(key: String, def: Long = 0): Long {
    val e = get(key) ?: return def
    return if (e.isJsonNull) def else runCatching { e.asLong }.getOrElse { def }
}

fun JsonObject.int(key: String, def: Int = 0): Int {
    val e = get(key) ?: return def
    return if (e.isJsonNull) def else runCatching { e.asInt }.getOrElse { def }
}

fun JsonObject.bool(key: String, def: Boolean = false): Boolean {
    val e = get(key) ?: return def
    return if (e.isJsonNull) def else runCatching { e.asBoolean }.getOrElse { def }
}

fun JsonObject.obj(key: String): JsonObject? = get(key).objOrNull()
fun JsonObject.arr(key: String): JsonArray? = get(key).arrOrNull()

fun JsonObject.objList(key: String): List<JsonObject> =
    arr(key)?.mapNotNull { it.objOrNull() } ?: emptyList()

fun JsonObject.firstString(vararg keys: String): String =
    keys.firstNotNullOfOrNull { strOrNull(it)?.takeIf { s -> s.isNotBlank() } } ?: ""

fun JsonObject.firstObject(vararg keys: String): JsonObject? =
    keys.firstNotNullOfOrNull { obj(it) }

fun JsonObject.firstArray(vararg keys: String): List<JsonObject> =
    keys.firstNotNullOfOrNull { arr(it)?.mapNotNull { e -> e.objOrNull() } } ?: emptyList()

fun JsonObject.firstLong(vararg keys: String): Long =
    keys.firstNotNullOfOrNull { k -> if (has(k) && !get(k).isJsonNull) long(k) else null } ?: 0L

fun JsonObject.firstInt(vararg keys: String): Int =
    keys.firstNotNullOfOrNull { k -> if (has(k) && !get(k).isJsonNull) int(k) else null } ?: 0

fun JsonObject.firstBool(vararg keys: String): Boolean =
    keys.firstNotNullOfOrNull { k -> if (has(k) && !get(k).isJsonNull) bool(k) else null } ?: false