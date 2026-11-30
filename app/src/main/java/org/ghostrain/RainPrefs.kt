// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

/**
 * Single source of the matrix-rain pref keys, defaults, and UI ranges.
 *
 * The Settings sliders, the reset/undo loops, and [RainSettings.fromSnapshot]
 * all read these values, so a default or range change is made here only.
 */
object RainPrefs {

    /** Every integer rain pref and its default, in Settings display order. */
    val intDefaults: Map<String, Int> = linkedMapOf(
            "shimmer" to 60,
            "rainSpeed" to 100,
            "rainHue" to 120,
            "rainFontSize" to 100,
            "rainMinLen" to 6,
            "rainMaxLen" to 32,
            "rainFps" to 30
    )

    /** Glyph-set toggles; all default to `true`. */
    val glyphKeys: List<String> = listOf(
            "glyphKatakana", "glyphDigits", "glyphLatin", "glyphSymbols"
    )

    const val SPEED_MIN = 10
    const val SPEED_MAX = 300
    const val HUE_MIN = 0
    const val HUE_MAX = 360
    const val FONT_MIN = 50
    const val FONT_MAX = 200
    const val SHIMMER_MIN = 0
    const val SHIMMER_MAX = 100
    const val LEN_MIN = 1
    const val LEN_MAX = 50
    const val FPS_MIN = 10
    const val FPS_MAX = 60

    /** Default for a rain integer pref; `0` for an unknown key. */
    fun intDefault(key: String): Int = intDefaults[key] ?: 0
}
