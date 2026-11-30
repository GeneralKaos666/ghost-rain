// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * "Match system color" is opt-in, default OFF, and toggle-OFF output is
 * byte-identical to previous builds.
 */
class HudPaletteTest {

    @Test fun dynamicHudDefaultsOff() {
        assertEquals(false, HudPrefs.HUD_DYNAMIC_DEFAULT)
    }

    @Test fun dynamicOffKeepsLegacyColors() {
        val c = HudPalette.colors(
            dynamic = false,
            systemText = 0xFF123456.toInt(),
            systemPanel = 0xFF654321.toInt()
        )
        assertEquals(0xFF00FF66.toInt(), c.text)
        assertEquals(0xC8000A00.toInt(), c.panel)
    }

    @Test fun dynamicOnUsesSystemPalette() {
        val c = HudPalette.colors(
            dynamic = true,
            systemText = 0xFF123456.toInt(),
            systemPanel = 0xFF654321.toInt()
        )
        assertEquals(0xFF123456.toInt(), c.text)
        assertEquals(0xFF654321.toInt(), c.panel)
    }
}
