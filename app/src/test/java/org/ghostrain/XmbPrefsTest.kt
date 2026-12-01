// SPDX-License-Identifier: GPL-3.0-or-later

package org.ghostrain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class XmbPrefsTest {
    @Test fun `default preset is ocean night`() =
        assertEquals("08_night", XmbPrefs.DEFAULT_PRESET)

    @Test fun `unknown preset falls back to default`() =
        assertEquals(XmbPrefs.DEFAULT_PRESET, XmbPrefs.preset("bogus"))

    @Test fun `preset ids are whitelisted`() =
        assertEquals(listOf("default", "08_night", "09_night", "12_day"), XmbPrefs.PRESET_IDS)

    @Test fun `gradient preset mapping is exact`() {
        for (id in XmbPrefs.PRESET_IDS) assertEquals(id, XmbPrefs.gradientPreset(id))
        assertEquals("12_day", XmbPrefs.gradientPreset("12_day"))
        assertEquals("default", XmbPrefs.gradientPreset("default"))
        assertEquals("08_night", XmbPrefs.gradientPreset("08_night"))
        assertEquals("09_night", XmbPrefs.gradientPreset("09_night"))
    }

    @Test fun `rgb only applies to default preset`() {
        assertEquals(Triple(37, 89, 179), XmbPrefs.presetRgb("default"))
        assertNull(XmbPrefs.presetRgb("08_night"))
    }

    @Test fun `speed clamps to 25 through 200`() {
        assertEquals(25, XmbPrefs.clampSpeed(1))
        assertEquals(200, XmbPrefs.clampSpeed(999))
        assertEquals(100, XmbPrefs.clampSpeed(100))
    }

    @Test fun `speed multiplier is percent over 100`() {
        assertEquals(1f, XmbPrefs.speedMultiplier(100))
        assertEquals(2f, XmbPrefs.speedMultiplier(200))
    }

    @Test fun `unsupported flag defaults to true`() {
        assertEquals(true, XmbPrefs.supportedFrom(null))
        assertEquals(false, XmbPrefs.supportedFrom(false))
    }

    @Test fun `xmb screen id is stable`() = assertEquals("xmb", SCREEN_XMB)
}
