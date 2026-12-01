// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import org.junit.Assert.assertEquals
import org.junit.Test

class XmbColorTest {

    @Test fun `primary colors map to expected hue`() {
        assertEquals(0f, rgbToHsv(255, 0, 0).hue, 0.01f)
        assertEquals(120f, rgbToHsv(0, 255, 0).hue, 0.01f)
        assertEquals(240f, rgbToHsv(0, 0, 255).hue, 0.01f)
    }

    @Test fun `gray and black have zero saturation`() {
        assertEquals(0f, rgbToHsv(128, 128, 128).saturation, 0.001f)
        assertEquals(0f, rgbToHsv(0, 0, 0).value, 0.001f)
        assertEquals(0f, rgbToHsv(0, 0, 0).saturation, 0.001f)
        assertEquals(0f, rgbToHsv(0, 0, 0).hue, 0.001f)
        assertEquals(0f, rgbToHsv(128, 128, 128).hue, 0.001f)
    }

    @Test fun `hue 360 wraps to red`() {
        assertEquals(Triple(255, 0, 0), hsvToRgb(XmbHsv(360f, 1f, 1f)))
    }

    @Test fun `rgb round trips within one channel step`() {
        val colors = listOf(
            Triple(37, 89, 179),
            Triple(203, 89, 179),
            Triple(12, 200, 90),
            Triple(255, 255, 255)
        )
        for ((r, g, b) in colors) {
            val back = hsvToRgb(rgbToHsv(r, g, b))
            assertEquals(r.toFloat(), back.first.toFloat(), 1f)
            assertEquals(g.toFloat(), back.second.toFloat(), 1f)
            assertEquals(b.toFloat(), back.third.toFloat(), 1f)
        }
    }

    @Test fun `hsv values clamp`() {
        val red = hsvToRgb(XmbHsv(0f, 1f, 1f))
        assertEquals(red, hsvToRgb(XmbHsv(-30f, 2f, 2f)))
        assertEquals(red, hsvToRgb(XmbHsv(400f, 1f, 1f)))
    }
}
