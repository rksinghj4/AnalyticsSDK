package com.raj.analytics.internal.serialization

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Coerces the caller-supplied `Map<String, Any?>` into a `Map<String, JsonElement>` so we can
 * embed arbitrary typed properties without reflection.
 *
 * Accepts: String, Number, Boolean, null, Map<String, *>, List<*>/Array<*>.
 * Rejects: everything else — we don't want toString() of a random domain object leaking PII.
 */
internal object PropertyConverter {

    fun convert(props: Map<String, Any?>): Map<String, JsonElement> {
        val out = LinkedHashMap<String, JsonElement>(props.size)
        for ((k, v) in props) {
            out[k] = toJson(v) ?: continue
        }
        return out
    }

    private fun toJson(value: Any?): JsonElement? = when (value) {
        null -> JsonNull
        is String -> JsonPrimitive(value)
        is Boolean -> JsonPrimitive(value)
        is Number -> JsonPrimitive(value)
        is Map<*, *> -> {
            val inner = LinkedHashMap<String, JsonElement>(value.size)
            for ((k, v) in value) {
                if (k is String) toJson(v)?.let { inner[k] = it }
            }
            JsonObject(inner)
        }
        is Iterable<*> -> JsonArray(value.mapNotNull { toJson(it) })
        is Array<*> -> JsonArray(value.mapNotNull { toJson(it) })
        else -> null
    }
}