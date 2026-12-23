package io.github.hankhali.mytv.data.api

import android.util.Base64
import io.github.hankhali.mytv.data.AppError
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

// Providers send messy JSON: numbers as strings, strings as numbers, nulls, "" and "null",
// and [] where an object belongs. These helpers read any of that without throwing.

/** A field as text, whatever type was sent. Blank values and the text "null" become null. */
internal fun JsonObject.string(key: String): String? {
    val primitive = this[key] as? JsonPrimitive ?: return null
    val text = primitive.contentOrNull?.trim() ?: return null
    return if (text.isEmpty() || text.equals("null", ignoreCase = true)) null else text
}

internal fun JsonObject.long(key: String): Long? =
    string(key)?.let { it.toLongOrNull() ?: it.replace(',', '.').toDoubleOrNull()?.toLong() }

internal fun JsonObject.int(key: String): Int? = long(key)?.toInt()

internal fun JsonObject.double(key: String): Double? = string(key)?.replace(',', '.')?.toDoubleOrNull()

internal fun JsonObject.flag(key: String): Boolean = when (string(key)?.lowercase()) {
    "1", "true", "yes" -> true
    else -> false
}

internal fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

internal fun JsonObject.array(key: String): JsonArray? = this[key] as? JsonArray

internal fun JsonArray.strings(): List<String> =
    mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }

/**
 * A list of objects, whether the provider sent an array or an object keyed by "0", "1", ...
 * A {"user_info": {...}} answer where a list belongs means the login was refused.
 */
internal fun JsonElement.objectList(): List<JsonObject> = when (this) {
    is JsonArray -> this.mapNotNull { it as? JsonObject }
    is JsonObject -> {
        if (this.containsKey("user_info")) throw AppError.WrongLogin()
        this.values.mapNotNull { it as? JsonObject }
    }
    else -> emptyList()
}

/** EPG titles and descriptions usually arrive base64-encoded, but not always. */
internal fun decodeMaybeBase64(value: String?): String {
    if (value.isNullOrBlank()) return ""
    val decoded = try {
        String(Base64.decode(value, Base64.DEFAULT), Charsets.UTF_8)
    } catch (e: IllegalArgumentException) {
        return value.trim()
    }
    val looksLikeText = decoded.isNotBlank() &&
        decoded.none { it == '�' || (it.isISOControl() && it != '\n' && it != '\r' && it != '\t') }
    return if (looksLikeText) decoded.trim() else value.trim()
}
