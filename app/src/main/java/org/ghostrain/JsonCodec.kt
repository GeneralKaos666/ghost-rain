// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

/**
 * Minimal JSON reader/writer for the small subset used by saved layouts and
 * settings backups: arrays, objects with string keys, and
 * string/boolean/number/null values. Pure Kotlin so it runs on the JVM unit
 * test source set (`org.json` is a throwing stub there).
 */
internal object JsonCodec {

    fun read(s: String): Any? {
        val p = Parser(s)
        p.spaces()
        val v = p.value()
        p.spaces()
        if (!p.end()) throw IllegalArgumentException("Trailing characters")
        return v
    }

    fun writeStringInto(raw: String, sb: StringBuilder) {
        sb.append('"')
        for (c in raw) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                else -> if (c < ' ') sb.append("\\u%04x".format(c.code)) else sb.append(c)
            }
        }
        sb.append('"')
    }

    private class Parser(val s: String) {
        var i = 0

        fun end(): Boolean = i >= s.length

        fun spaces() {
            while (i < s.length && s[i].isWhitespace()) i++
        }

        fun value(): Any? {
            if (i >= s.length) throw IllegalArgumentException("Unexpected end of JSON")
            return when (s[i]) {
                '{' -> obj()
                '[' -> arr()
                '"' -> str()
                't' -> lit("true", true)
                'f' -> lit("false", false)
                'n' -> lit("null", null)
                else -> num()
            }
        }

        fun obj(): Map<String, Any?> {
            i++ // {
            val m = LinkedHashMap<String, Any?>()
            spaces()
            if (i < s.length && s[i] == '}') {
                i++
                return m
            }
            while (true) {
                spaces()
                if (i >= s.length || s[i] != '"') throw IllegalArgumentException("Expected string key")
                val k = str()
                spaces()
                if (i >= s.length || s[i] != ':') throw IllegalArgumentException("Expected ':'")
                i++
                spaces()
                m[k] = value()
                spaces()
                if (i >= s.length) throw IllegalArgumentException("Unterminated object")
                if (s[i] == '}') {
                    i++
                    return m
                }
                if (s[i] != ',') throw IllegalArgumentException("Expected ',' or '}'")
                i++
            }
        }

        fun arr(): List<Any?> {
            i++ // [
            val l = mutableListOf<Any?>()
            spaces()
            if (i < s.length && s[i] == ']') {
                i++
                return l
            }
            while (true) {
                spaces()
                l.add(value())
                spaces()
                if (i >= s.length) throw IllegalArgumentException("Unterminated array")
                if (s[i] == ']') {
                    i++
                    return l
                }
                if (s[i] != ',') throw IllegalArgumentException("Expected ',' or ']'")
                i++
            }
        }

        fun str(): String {
            i++ // opening quote
            val sb = StringBuilder()
            while (true) {
                if (i >= s.length) throw IllegalArgumentException("Unterminated string")
                val c = s[i++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (i >= s.length) throw IllegalArgumentException("Unterminated escape")
                        when (val e = s[i++]) {
                            '"', '\\', '/' -> sb.append(e)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (i + 4 > s.length) throw IllegalArgumentException("Bad \\u escape")
                                sb.append(s.substring(i, i + 4).toInt(16).toChar())
                                i += 4
                            }
                            else -> throw IllegalArgumentException("Bad escape: $e")
                        }
                    }
                    else -> sb.append(c)
                }
            }
        }

        fun lit(word: String, v: Any?): Any? {
            if (!s.startsWith(word, i)) throw IllegalArgumentException("Expected $word")
            i += word.length
            return v
        }

        fun num(): Number {
            val start = i
            if (i < s.length && (s[i] == '-' || s[i] == '+')) i++
            while (i < s.length && (s[i].isDigit() || s[i] == '.' ||
                            s[i] == 'e' || s[i] == 'E' || s[i] == '+' || s[i] == '-')) i++
            val tok = s.substring(start, i)
            return tok.toLongOrNull() ?: tok.toDoubleOrNull()
                    ?: throw IllegalArgumentException("Bad number: $tok")
        }
    }
}
