package com.raj.analytics

import com.google.common.truth.Truth.assertThat
import com.raj.analytics.internal.serialization.PropertyConverter
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import org.junit.Test

class PropertyConverterTest {

    @Test fun `primitives convert in place`() {
        val out = PropertyConverter.convert(
            mapOf("s" to "x", "n" to 7, "b" to true, "null" to null),
        )
        assertThat((out["s"] as JsonPrimitive).content).isEqualTo("x")
        assertThat((out["n"] as JsonPrimitive).intOrNull).isEqualTo(7)
        assertThat((out["b"] as JsonPrimitive).booleanOrNull).isTrue()
        assertThat(out["null"]).isEqualTo(JsonNull)
    }

    @Test fun `nested map and list survive`() {
        val out = PropertyConverter.convert(
            mapOf(
                "obj" to mapOf("k" to 1),
                "arr" to listOf("a", "b"),
            ),
        )
        assertThat(out["obj"]).isInstanceOf(JsonObject::class.java)
        assertThat(out["arr"]).isInstanceOf(JsonArray::class.java)
    }

    @Test fun `unsupported types are dropped silently`() {
        class Foo
        val out = PropertyConverter.convert(mapOf("bad" to Foo(), "good" to "ok"))
        assertThat(out).doesNotContainKey("bad")
        assertThat(out).containsKey("good")
    }
}