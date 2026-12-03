// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

/**
 * System palette published by the wallpaper engine: the rain hue (or an XMB
 * preset accent) becomes the primary color, with two neighbouring hues so the
 * platform can derive a full Material You palette instead of a single flat
 * accent.
 *
 * Pure Kotlin (shared [hsvToRgb]) so it stays JVM-testable, like the other
 * derivation helpers.
 */
object WallpaperTint {

    /** ARGB colors in `WallpaperColors` slot order. */
    data class Colors(val primary: Int, val secondary: Int, val tertiary: Int)

    private const val ALPHA = 0xFF shl 24

    /** Hue degrees offset for the secondary/tertiary slots. */
    private const val SECONDARY_SHIFT = 40f
    private const val TERTIARY_SHIFT = -40f

    fun colors(hue: Int): Colors =
            fromHsv(XmbHsv(hue.mod(360).toFloat(), saturation = 1.0f, value = 1.0f))

    /**
     * Palette seeded by an actual RGB accent (the XMB preset color), so a muted
     * or gray wallpaper keeps its tone instead of being forced to full
     * saturation. The primary is [red], [green], [blue] verbatim.
     */
    fun fromRgb(red: Int, green: Int, blue: Int): Colors =
            fromHsv(rgbToHsv(red, green, blue))

    private fun fromHsv(hsv: XmbHsv): Colors = Colors(
            argb(hsv.hue, hsv.saturation, hsv.value),
            argb(hsv.hue + SECONDARY_SHIFT, hsv.saturation * 0.85f, hsv.value * 0.75f),
            argb(hsv.hue + TERTIARY_SHIFT, hsv.saturation * 0.7f, hsv.value * 0.9f)
    )

    private fun argb(hue: Float, saturation: Float, value: Float): Int {
        val (r, g, b) = hsvToRgb(XmbHsv(hue.mod(360f), saturation, value))
        return ALPHA or (r shl 16) or (g shl 8) or b
    }
}
