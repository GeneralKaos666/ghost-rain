// SPDX-License-Identifier: GPL-3.0-or-later

package org.ghostrain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class XmbBridgeScriptTest {

    @Test fun `apply script keeps both opacities separate`() {
        val spline = XmbPrefs.params.first { it.target == XmbTarget.SPLINE && it.key == "opacity" }
        val particle = XmbPrefs.params.first { it.target == XmbTarget.PARTICLE && it.key == "opacity" }
        val script = xmbApplyScript(mapOf(spline to 0.6f, particle to 0.4f), "08_night", 150)
        assertTrue(script.contains("spline:{\"opacity\":0.6"))
        assertTrue(script.contains("particle:{\"opacity\":0.4"))
        assertTrue(script.contains("window.setPreset(\"08_night\")"))
        assertTrue(script.contains("window.setSpeed(150)"))
        assertFalse(script.contains("NaN"))
        assertFalse(script.contains("Infinity"))
    }
}
