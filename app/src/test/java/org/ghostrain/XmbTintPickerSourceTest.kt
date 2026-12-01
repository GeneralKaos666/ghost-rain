// SPDX-License-Identifier: GPL-3.0-or-later

package org.ghostrain

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class XmbTintPickerSourceTest {
    private val src = File("src/main/java/org/ghostrain/XmbTintPicker.kt").readText()

    @Test fun `pad exposes state description`() {
        assertTrue(src.contains("stateDescription = padState"))
    }

    @Test fun `pad exposes hue and brightness actions`() {
        assertTrue(src.contains("customActions = padActions"))
        assertTrue(src.contains("xmb_tint_hue_up"))
        assertTrue(src.contains("xmb_tint_hue_down"))
        assertTrue(src.contains("xmb_tint_brightness_up"))
        assertTrue(src.contains("xmb_tint_brightness_down"))
    }

    @Test fun `pad moves the thumb on tap and drag`() {
        assertTrue(src.contains("detectTapGestures"))
        assertTrue(src.contains("detectDragGestures"))
    }
}
