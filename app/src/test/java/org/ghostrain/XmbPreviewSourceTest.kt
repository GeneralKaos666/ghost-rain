// SPDX-License-Identifier: GPL-3.0-or-later

package org.ghostrain

import java.io.File
import org.junit.Assert.assertFalse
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

    @Test fun `preview observation never consumes the drag`() {
        assertTrue(src.contains("awaitEachGesture"))
        assertTrue(src.contains("requireUnconsumed = false"))
        assertFalse(src.contains("awaitPointerEvent().consume()"))
        assertFalse(src.contains("change.consume()"))
    }

    @Test fun `preview detaches the webview before destroying it`() {
        assertTrue(src.contains("webView.onPause()"))
        assertTrue(src.contains("(webView.parent as? ViewGroup)?.removeView(webView)"))
    }

    @Test fun `preview re-applies prefs on direct writes`() {
        assertTrue(src.contains("MatrixDataStore.addOnChangeListener(listener)"))
        assertTrue(src.contains("MatrixDataStore.removeOnChangeListener(listener)"))
        assertTrue(src.contains("LaunchedEffect(ready, snapshotVersion, prefTick)"))
    }

    @Test fun `preview exposes loading failure and accessible summary`() {
        assertTrue(src.contains("xmb_preview_loading"))
        assertTrue(src.contains("xmb_preview_failed_title"))
        assertTrue(src.contains("xmb_preview_failed_text"))
        assertTrue(src.contains("contentDescription = summary"))
        assertTrue(src.contains("stateDescription = stateText"))
        assertTrue(src.contains("onReceivedError"))
    }
}
