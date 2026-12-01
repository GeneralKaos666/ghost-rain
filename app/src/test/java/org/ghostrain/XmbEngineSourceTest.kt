// SPDX-License-Identifier: GPL-3.0-or-later

package org.ghostrain

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class XmbEngineSourceTest {
    private val src = File("src/main/java/org/ghostrain/XmbWallpaperService.kt").readText()

    @Test fun `virtual display uses presentation and own-content flags`() {
        assertTrue(src.contains("VIRTUAL_DISPLAY_FLAG_PRESENTATION"))
        assertTrue(src.contains("VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY"))
    }

    @Test fun `resize reuses virtual display`() =
        assertTrue(src.contains("virtualDisplay.resize"))

    @Test fun `visibility pauses JavaScript before WebView`() {
        val pause = src.indexOf("window.setPaused")
        val webPause = src.indexOf("webView.onPause")
        assertTrue(pause >= 0 && webPause > pause)
    }
}
