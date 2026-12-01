// SPDX-License-Identifier: GPL-3.0-or-later

package org.ghostrain

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class XmbPreviewSourceTest {
    private val src = File("src/main/java/org/ghostrain/XmbPreview.kt").readText()

    @Test fun `preview loads the bundled page`() =
        assertTrue(src.contains("file:///android_asset/xmb/index.html"))

    @Test fun `preview applies shared script and pauses`() {
        assertTrue(src.contains("xmbApplyScript"))
        assertTrue(src.contains("window.setPaused"))
        assertTrue(src.contains("onPause()"))
        assertTrue(src.contains("onResume()"))
    }

    @Test fun `preview destroys the webview`() =
        assertTrue(src.contains("webView.destroy()"))
}
