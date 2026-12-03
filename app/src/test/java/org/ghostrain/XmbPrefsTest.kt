// SPDX-License-Identifier: GPL-3.0-or-later

package org.ghostrain

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class XmbPrefsTest {
    @Test fun `default preset is ocean night`() =
        assertEquals("08_night", XmbPrefs.DEFAULT_PRESET)

    @Test fun `unknown preset falls back to default`() =
        assertEquals(XmbPrefs.DEFAULT_PRESET, XmbPrefs.preset("bogus"))

    @Test fun `preset ids are whitelisted`() =
        assertEquals(
            listOf(XmbPrefs.ORIGINAL_PRESET) +
                (1..12).map { XmbPrefs.presetId(it, night = false) } +
                (1..12).map { XmbPrefs.presetId(it, night = true) },
            XmbPrefs.PRESET_IDS
        )

    @Test fun `gradient preset mapping is exact`() {
        for (id in XmbPrefs.PRESET_IDS) assertEquals(id, XmbPrefs.gradientPreset(id))
        assertEquals("12_day", XmbPrefs.gradientPreset("12_day"))
        assertEquals("default", XmbPrefs.gradientPreset(XmbPrefs.ORIGINAL_PRESET))
        assertEquals("08_night", XmbPrefs.gradientPreset("08_night"))
        assertEquals("09_night", XmbPrefs.gradientPreset("09_night"))
    }

    @Test fun `rgb only applies to default preset`() {
        assertEquals(Triple(37, 89, 179), XmbPrefs.presetRgb(XmbPrefs.ORIGINAL_PRESET))
        assertNull(XmbPrefs.presetRgb("08_night"))
    }

    @Test fun `preset accent is the visible gradient color`() {
        assertNull(XmbPrefs.presetAccent(XmbPrefs.ORIGINAL_PRESET))
        assertEquals(0x149FB0, XmbPrefs.presetAccent("08_night"))
        assertEquals(0xB5B5B5, XmbPrefs.presetAccent("01_night"))
        assertEquals(
            XmbPrefs.presetAccent(XmbPrefs.DEFAULT_PRESET),
            XmbPrefs.presetAccent("bogus")
        )
    }

    @Test fun `accent rgb follows the preset or the slider tint`() {
        assertEquals(Triple(0x14, 0x9F, 0xB0), XmbPrefs.accentRgb("08_night", 37, 89, 179))
        assertEquals(
            Triple(37, 89, 179),
            XmbPrefs.accentRgb(XmbPrefs.ORIGINAL_PRESET, 37, 89, 179)
        )
    }

    @Test fun `every preset accent is a bundled gradient stop`() {
        val stops = parseGradientStops(File("src/main/assets/xmb/background-gradients-day.js"), "day") +
                parseGradientStops(File("src/main/assets/xmb/background-gradients-night.js"), "night")
        for (id in XmbPrefs.PRESET_IDS) {
            if (id == XmbPrefs.ORIGINAL_PRESET) continue
            val accent = XmbPrefs.presetAccent(id)
            assertTrue("missing accent for $id", accent != null)
            assertTrue(
                "$id accent is not a gradient stop",
                accent!! in stops.getValue(id)
            )
        }
    }

    private fun parseGradientStops(file: File, suffix: String): Map<String, Set<Int>> {
        val out = LinkedHashMap<String, MutableSet<Int>>()
        var month: String? = null
        for (line in file.readLines()) {
            val key = Regex("'([0-9]{2})': \\{").find(line)?.groupValues?.get(1)
            if (key != null) month = key
            val stop = Regex("color(Start|End): \\[(\\d+), (\\d+), (\\d+)").find(line)
            if (stop != null && month != null) {
                val (_, r, g, b) = stop.destructured
                out.getOrPut("${month}_$suffix") { mutableSetOf() } +=
                    (r.toInt() shl 16) or (g.toInt() shl 8) or b.toInt()
            }
        }
        return out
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

    @Test fun `registry keys are unique per target`() {
        val ids = XmbPrefs.params.map { "${it.target.name}.${it.key}" }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test fun `registry defaults stay inside ranges`() {
        for (p in XmbPrefs.params) {
            assertTrue("${p.key} default < min", p.default >= p.min)
            assertTrue("${p.key} default > max", p.default <= p.max)
            assertTrue("${p.key} step <= 0", p.step > 0f)
            assertTrue("${p.key} decimals < 0", p.decimals >= 0)
        }
    }

    @Test fun `spline and particle opacity coexist`() {
        val spline = XmbPrefs.params.first { it.target == XmbTarget.SPLINE && it.key == "opacity" }
        val particle = XmbPrefs.params.first { it.target == XmbTarget.PARTICLE && it.key == "opacity" }
        assertEquals("xmb.spline.opacity", XmbPrefs.prefKey(spline))
        assertEquals("xmb.particle.opacity", XmbPrefs.prefKey(particle))
        assertEquals(spline, XmbPrefs.paramForPrefKey("xmb.spline.opacity"))
        assertEquals(particle, XmbPrefs.paramForPrefKey("xmb.particle.opacity"))
    }

    @Test fun `preset list has every month day and night`() {
        assertEquals(25, XmbPrefs.PRESET_IDS.size)
        assertEquals(XmbPrefs.ORIGINAL_PRESET, XmbPrefs.PRESET_IDS.first())
        for (m in 1..12) {
            assertTrue(XmbPrefs.PRESET_IDS.contains(XmbPrefs.presetId(m, night = false)))
            assertTrue(XmbPrefs.PRESET_IDS.contains(XmbPrefs.presetId(m, night = true)))
        }
    }

    @Test fun `preset ids stay ascii under arabic locale`() {
        val previous = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.forLanguageTag("ar-EG"))
            assertEquals("01_day", XmbPrefs.presetId(1, night = false))
            assertEquals("01_night", XmbPrefs.presetId(1, night = true))
            assertEquals("01_day", XmbPrefs.PRESET_IDS[1])
            assertTrue(XmbPrefs.PRESET_IDS.all { id -> id.all { it.code < 128 } })
        } finally {
            java.util.Locale.setDefault(previous)
        }
    }

    @Test fun `reset entries cover preset speed and both opacities`() {
        val entries = XmbPrefs.resetEntries()
        assertEquals(XmbPrefs.DEFAULT_PRESET, entries[XmbPrefs.KEY_PRESET])
        assertEquals(XmbPrefs.DEFAULT_SPEED, entries[XmbPrefs.KEY_SPEED])
        assertFalse(entries.containsKey(XmbPrefs.KEY_SUPPORTED))
        assertEquals(XmbPrefs.params.size + 2, entries.size)
        val spline = XmbPrefs.params.first { it.target == XmbTarget.SPLINE && it.key == "opacity" }
        val particle = XmbPrefs.params.first { it.target == XmbTarget.PARTICLE && it.key == "opacity" }
        assertEquals(spline.default, entries[XmbPrefs.prefKey(spline)])
        assertEquals(particle.default, entries[XmbPrefs.prefKey(particle)])
    }

    @Test fun `clampParam rejects non-finite and clamps range`() {
        val p = XmbPrefs.params.first()
        assertEquals(p.default, XmbPrefs.clampParam(p, Float.NaN))
        assertEquals(p.default, XmbPrefs.clampParam(p, Float.POSITIVE_INFINITY))
        assertEquals(p.max, XmbPrefs.clampParam(p, p.max + 1f))
        assertEquals(p.min, XmbPrefs.clampParam(p, p.min - 1f))
    }
}
