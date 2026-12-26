package com.ideary.app.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SimpleJsonParserTest {

    @Test
    fun parseObject_handlesNestedStructuresPrimitivesAndEscapes() {
        val json = """
            {
              "string": "quote:\" slash:\\ fwd:\/ b:\b f:\f n:\n r:\r t:\t unicode:\u0041",
              "int": 42,
              "negative": -7,
              "float": 3.14,
              "exp": 1e3,
              "boolTrue": true,
              "boolFalse": false,
              "nullValue": null,
              "emptyObj": {},
              "emptyArr": [],
              "nested": {
                "items": [1, "two", {"three": 3}]
              }
            }
        """.trimIndent()

        val result = SimpleJsonParser.parseObject(json)

        assertEquals("quote:\" slash:\\ fwd:/ b:\b f:\u000C n:\n r:\r t:\t unicode:A", result["string"])
        assertEquals(42L, result["int"])
        assertEquals(-7L, result["negative"])
        assertEquals(3.14, result["float"] as Double, 0.0001)
        assertEquals(1000.0, result["exp"] as Double, 0.0001)
        assertEquals(true, result["boolTrue"])
        assertEquals(false, result["boolFalse"])
        assertNull(result["nullValue"])
        assertEquals(emptyMap<String, Any?>(), result["emptyObj"])
        assertEquals(emptyList<Any?>(), result["emptyArr"])

        @Suppress("UNCHECKED_CAST")
        val nested = result["nested"] as Map<String, Any?>
        @Suppress("UNCHECKED_CAST")
        val items = nested["items"] as List<Any?>
        assertEquals(3, items.size)
        assertEquals(1L, items[0])
        assertEquals("two", items[1])
        @Suppress("UNCHECKED_CAST")
        assertEquals(3L, (items[2] as Map<String, Any?>)["three"])
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseObject_rejectsTopLevelArray() {
        SimpleJsonParser.parseObject("[1, 2, 3]")
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseObject_rejectsTrailingCharacters() {
        SimpleJsonParser.parseObject("""{"a": 1} trailing""")
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseObject_rejectsUnterminatedObject() {
        SimpleJsonParser.parseObject("""{"a": 1""")
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseObject_rejectsInvalidEscape() {
        SimpleJsonParser.parseObject("""{"a": "\x"}""")
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseObject_rejectsExcessiveNestingDepth() {
        val depth = 35
        val json = "{\"a\":".repeat(depth) + "1" + "}".repeat(depth)
        SimpleJsonParser.parseObject(json)
    }
}
