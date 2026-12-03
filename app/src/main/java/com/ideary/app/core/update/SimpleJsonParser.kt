package com.ideary.app.core.update

/**
 * Minimal, zero-dependency recursive-descent RFC-8259 JSON parser for pure JVM & Android use
 * without relying on Android SDK `org.json` stubs in unit tests.
 */
object SimpleJsonParser {

    private const val MAX_DEPTH = 32

    fun parseObject(json: String): Map<String, Any?> {
        val parser = Parser(json)
        val value = parser.parseValue(0)
        parser.skipWhitespace()
        require(parser.isAtEnd) { "Unexpected trailing characters in JSON" }
        @Suppress("UNCHECKED_CAST")
        return value as? Map<String, Any?> ?: throw IllegalArgumentException("Expected JSON object")
    }

    private class Parser(private val src: String) {
        private var pos = 0

        val isAtEnd: Boolean
            get() = pos >= src.length

        fun skipWhitespace() {
            while (pos < src.length && src[pos].isJsonWhitespace()) {
                pos++
            }
        }

        fun parseValue(depth: Int): Any? {
            require(depth <= MAX_DEPTH) { "JSON nesting exceeds maximum depth ($MAX_DEPTH)" }
            skipWhitespace()
            require(pos < src.length) { "Unexpected end of JSON" }
            return when (src[pos]) {
                '{' -> parseObjectInternal(depth + 1)
                '[' -> parseArrayInternal(depth + 1)
                '"' -> parseString()
                't' -> expectLiteral("true", true)
                'f' -> expectLiteral("false", false)
                'n' -> expectLiteral("null", null)
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Unexpected token '${src[pos]}' at index $pos")
            }
        }

        private fun parseObjectInternal(depth: Int): Map<String, Any?> {
            pos++ // consume '{'
            skipWhitespace()
            val map = LinkedHashMap<String, Any?>()
            if (pos < src.length && src[pos] == '}') {
                pos++
                return map
            }
            while (true) {
                skipWhitespace()
                require(pos < src.length && src[pos] == '"') { "Expected string key at index $pos" }
                val key = parseString()
                skipWhitespace()
                require(pos < src.length && src[pos] == ':') { "Expected ':' at index $pos" }
                pos++
                map[key] = parseValue(depth)
                skipWhitespace()
                require(pos < src.length) { "Unterminated JSON object" }
                when (src[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' at index $pos")
                }
            }
        }

        private fun parseArrayInternal(depth: Int): List<Any?> {
            pos++ // consume '['
            skipWhitespace()
            val list = ArrayList<Any?>()
            if (pos < src.length && src[pos] == ']') {
                pos++
                return list
            }
            while (true) {
                list.add(parseValue(depth))
                skipWhitespace()
                require(pos < src.length) { "Unterminated JSON array" }
                when (src[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' at index $pos")
                }
            }
        }

        private fun parseString(): String {
            pos++ // consume opening '"'
            val sb = StringBuilder()
            while (pos < src.length) {
                val c = src[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        require(pos < src.length) { "Unterminated escape sequence" }
                        when (val esc = src[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                require(pos + 4 <= src.length) { "Invalid unicode escape" }
                                val code = src.substring(pos, pos + 4).toInt(16)
                                sb.append(code.toChar())
                                pos += 4
                            }
                            else -> throw IllegalArgumentException("Invalid escape '\\$esc'")
                        }
                    }
                    else -> sb.append(c)
                }
            }
            throw IllegalArgumentException("Unterminated JSON string")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (src[pos] == '-') pos++
            while (pos < src.length && src[pos] in '0'..'9') pos++
            var isFloat = false
            if (pos < src.length && src[pos] == '.') {
                isFloat = true
                pos++
                while (pos < src.length && src[pos] in '0'..'9') pos++
            }
            if (pos < src.length && (src[pos] == 'e' || src[pos] == 'E')) {
                isFloat = true
                pos++
                if (pos < src.length && (src[pos] == '+' || src[pos] == '-')) pos++
                while (pos < src.length && src[pos] in '0'..'9') pos++
            }
            val raw = src.substring(start, pos)
            return if (isFloat) raw.toDouble() else raw.toLong()
        }

        private fun <T> expectLiteral(literal: String, result: T): T {
            require(src.startsWith(literal, startIndex = pos)) { "Invalid token at index $pos" }
            pos += literal.length
            return result
        }

        private fun Char.isJsonWhitespace(): Boolean =
            this == ' ' || this == '\n' || this == '\r' || this == '\t'
    }
}
