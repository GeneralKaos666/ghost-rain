// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import kotlin.math.abs
import kotlin.math.roundToInt

/** Hue in degrees `0..360`, saturation and value in `0..1`. */
internal data class XmbHsv(val hue: Float, val saturation: Float, val value: Float)

internal fun rgbToHsv(red: Int, green: Int, blue: Int): XmbHsv {
    val r = red.coerceIn(0, 255) / 255f
    val g = green.coerceIn(0, 255) / 255f
    val b = blue.coerceIn(0, 255) / 255f
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    val saturation = if (max == 0f) 0f else delta / max
    if (delta == 0f) return XmbHsv(0f, 0f, max)
    val sector = when (max) {
        r -> ((g - b) / delta).let { if (it < 0f) it + 6f else it }
        g -> (b - r) / delta + 2f
        else -> (r - g) / delta + 4f
    }
    return XmbHsv(sector * 60f, saturation, max)
}

internal fun hsvToRgb(hsv: XmbHsv): Triple<Int, Int, Int> {
    val hue = hsv.hue.coerceIn(0f, 360f).let { if (it == 360f) 0f else it }
    val saturation = hsv.saturation.coerceIn(0f, 1f)
    val value = hsv.value.coerceIn(0f, 1f)
    val chroma = value * saturation
    val sector = hue / 60f
    val second = chroma * (1f - abs(sector % 2f - 1f))
    val match = value - chroma
    val (r, g, b) = when (sector.toInt()) {
        0 -> Triple(chroma, second, 0f)
        1 -> Triple(second, chroma, 0f)
        2 -> Triple(0f, chroma, second)
        3 -> Triple(0f, second, chroma)
        4 -> Triple(second, 0f, chroma)
        else -> Triple(chroma, 0f, second)
    }
    return Triple(
        ((r + match) * 255f).roundToInt().coerceIn(0, 255),
        ((g + match) * 255f).roundToInt().coerceIn(0, 255),
        ((b + match) * 255f).roundToInt().coerceIn(0, 255)
    )
}
