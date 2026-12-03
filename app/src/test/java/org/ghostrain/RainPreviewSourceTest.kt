// SPDX-License-Identifier: GPL-3.0-or-later

package org.ghostrain

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RainPreviewSourceTest {
    private val src = File("src/main/java/org/ghostrain/RainPreview.kt").readText()

    @Test
    fun previewSubscribesToPrefWrites() {
        assertTrue(src.contains("MatrixDataStore.addOnChangeListener(listener)"))
        assertTrue(src.contains("MatrixDataStore.removeOnChangeListener(listener)"))
        assertTrue(src.contains("remember(snapshotVersion, prefTick)"))
    }

    @Test
    fun rainSettingsFollowHuePref() {
        val settings = RainSettings.fromSnapshot(mapOf("rainHue" to 200))
        assertEquals(200, settings.hue)
    }
}
