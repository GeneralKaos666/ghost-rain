// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import kotlin.math.round

/**
 * Pure glyph pool for the rain renderer. Each enabled glyph is repeated in
 * proportion to its category weight, preserving the original distribution
 * without per-glyph weight arithmetic in the frame loop. A 1000-repeat scale
 * keeps every glyph reachable and the category mix within rounding error of
 * the original weighted draw.
 */
object RainGlyphs {

    private const val SCALE = 1000
    private const val KATA_WEIGHT = 40
    private const val DIGIT_WEIGHT = 25
    private const val LATIN_WEIGHT = 23
    private const val SYMBOL_WEIGHT = 12

    private const val KATA_FIRST = 0x30A1
    private const val KATA_COUNT = 83
    private const val DIGITS = "0123456789"
    private const val LATIN = "ABCDEFGHJKLMNPQRSTUVWXYZ" // no I/O (look like 1/0)
    private const val SYMBOLS = "+=<>/\\|[]{}#$%&*"

    fun pool(katakana: Boolean, digits: Boolean, latin: Boolean, symbols: Boolean): CharArray {
        val kata = if (katakana) CharArray(KATA_COUNT) { (KATA_FIRST + it).toChar() } else CharArray(0)
        val dig = if (digits) DIGITS.toCharArray() else CharArray(0)
        val lat = if (latin) LATIN.toCharArray() else CharArray(0)
        val sym = if (symbols) SYMBOLS.toCharArray() else CharArray(0)
        val kataN = repeatCount(KATA_WEIGHT, kata.size)
        val digitN = repeatCount(DIGIT_WEIGHT, dig.size)
        val latinN = repeatCount(LATIN_WEIGHT, lat.size)
        val symbolN = repeatCount(SYMBOL_WEIGHT, sym.size)
        val out = CharArray(kata.size * kataN + dig.size * digitN +
                lat.size * latinN + sym.size * symbolN)
        var p = 0
        fun append(chars: CharArray, n: Int) {
            for (c in chars) repeat(n) { out[p++] = c }
        }
        append(kata, kataN)
        append(dig, digitN)
        append(lat, latinN)
        append(sym, symbolN)
        return out
    }

    private fun repeatCount(weight: Int, glyphCount: Int): Int =
            if (glyphCount == 0) 0 else round(weight * SCALE.toFloat() / glyphCount).toInt()
}
