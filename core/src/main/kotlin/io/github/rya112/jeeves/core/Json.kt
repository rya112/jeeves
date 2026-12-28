package io.github.rya112.jeeves.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.longOrNull
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeParseException

// Lenient reading: a field that is missing or of another type is the same as absent.

private val EMPTY = JsonObject(emptyMap())

/**
 * Throws `IllegalArgumentException` if the text is not a JSON object. The parser alone takes
 * "<html>" as loose text, and an error page would look like an empty list.
 */
internal fun parseObject(text: String): JsonObject = requireNotNull(Json.parseToJsonElement(text) as? JsonObject) { "not an object" }

/** What was stored; a corrupted file must not keep the app from opening. */
internal fun parseStoredObject(text: String): JsonObject? =
    try {
        parseObject(text)
    } catch (_: IllegalArgumentException) {
        null
    }

internal fun JsonElement?.asObject(): JsonObject = this as? JsonObject ?: EMPTY

internal fun JsonObject.objects(key: String): List<JsonObject> = (this[key] as? JsonArray).orEmpty().map { it.asObject() }

/** Anything that is not a text becomes an empty one. */
internal fun JsonObject.texts(key: String): List<String> =
    (this[key] as? JsonArray).orEmpty().map { item -> (item as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty() }

internal fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

internal fun JsonObject.isTrue(key: String): Boolean = flag(key) == true

internal fun JsonObject.flag(key: String): Boolean? = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull

internal fun JsonObject.number(key: String): Long? = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull

internal fun <T> parseOrNull(
    text: String?,
    parse: (String) -> T,
): T? =
    try {
        text?.let(parse)
    } catch (_: DateTimeParseException) {
        null
    }

internal fun JsonObject.date(key: String): LocalDate? = parseOrNull(text(key), LocalDate::parse)

internal fun JsonObject.time(key: String): LocalTime? = parseOrNull(text(key), LocalTime::parse)

/** Paginated lists as Google's APIs answer them. */
class Page<T>(
    val items: List<T>,
    /** Used to request the next page; `null` on the last one. */
    val nextPageToken: String?,
)

/** Parses each item; those that become `null` are left out. */
internal fun <T : Any> parsePage(
    body: String,
    parse: (JsonObject) -> T?,
): Page<T> {
    val response = parseObject(body)
    // Empty list: Google sends the response without `items`.
    return Page(response.objects("items").mapNotNull(parse), response.text("nextPageToken")?.ifEmpty { null })
}
