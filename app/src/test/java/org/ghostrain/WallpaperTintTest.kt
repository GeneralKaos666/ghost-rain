// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperTintTest {

    private fun alpha(argb: Int) = (argb ushr 24) and 0xFF
    private fun red(argb: Int) = (argb ushr 16) and 0xFF
    private fun green(argb: Int) = (argb ushr 8) and 0xFF
    private fun blue(argb: Int) = argb and 0xFF

    @Test
    fun `primary is the rain hue fully saturated and opaque`() {
        val tint = WallpaperTint.colors(120)
        assertEquals(0xFF, alpha(tint.primary))
        assertTrue(green(tint.primary) > red(tint.primary))
        assertTrue(green(tint.primary) > blue(tint.primary))
    }

    @Test
    fun `hue wraps in both directions`() {
        assertEquals(WallpaperTint.colors(0), WallpaperTint.colors(360))
        assertEquals(WallpaperTint.colors(10), WallpaperTint.colors(370))
        assertEquals(WallpaperTint.colors(0), WallpaperTint.colors(-360))
    }

    @Test
    fun `each color is distinct so the system palette has a root set`() {
        val tint = WallpaperTint.colors(200)
        assertEquals(3, setOf(tint.primary, tint.secondary, tint.tertiary).size)
        assertEquals(0xFF, alpha(tint.secondary))
        assertEquals(0xFF, alpha(tint.tertiary))
    }

    @Test
    fun `default rain hue maps to matrix green`() {
        val tint = WallpaperTint.colors(RainPrefs.intDefault("rainHue"))
        assertEquals(0xFF00FF00.toInt(), tint.primary)
    }
}
