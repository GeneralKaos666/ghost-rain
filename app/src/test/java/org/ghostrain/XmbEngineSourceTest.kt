// SPDX-License-Identifier: GPL-3.0-or-later

package org.ghostrain

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class XmbEngineSourceTest {
    private val src = File("src/main/java/org/ghostrain/XmbWallpaperService.kt").readText()

    private fun blockFrom(source: String, open: Int): String {
        var depth = 0
        for (i in open until source.length) {
            when (source[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return source.substring(open, i + 1)
                }
            }
        }
        error("Unbalanced braces in source")
    }

    private fun bodyOf(signature: String): String {
        val at = src.indexOf(signature).also { check(it >= 0) { "Missing signature: $signature" } }
        val open = src.indexOf('{', at + signature.length - 1)
            .also { check(it >= 0) { "Missing body: $signature" } }
        return blockFrom(src, open)
    }

    private fun blockAfter(source: String, marker: String): String {
        val at = source.indexOf(marker).also { check(it >= 0) { "Missing block: $marker" } }
        val open = source.indexOf('{', at + marker.length - 1)
            .also { check(it >= 0) { "Missing brace: $marker" } }
        return blockFrom(source, open)
    }

    private fun section(source: String, startMarker: String, endMarker: String): String {
        val start = source.indexOf(startMarker)
            .also { check(it >= 0) { "Missing section start: $startMarker" } }
        val end = source.indexOf(endMarker, start)
            .also { check(it >= 0) { "Missing section end: $endMarker" } }
        return source.substring(start, end)
    }

    @Test fun `virtual display creation uses required flags`() {
        val surface = bodyOf("override fun onSurfaceChanged(")
        val create = section(surface, "displayManager.createVirtualDisplay(", "this.virtualDisplay =")
        assertTrue(create.contains("\"XmbWallpaperDisplay\""))
        assertTrue(create.contains("holder.surface"))
        assertTrue(create.contains("densityDpi"))
        assertTrue(create.contains("VIRTUAL_DISPLAY_FLAG_PRESENTATION"))
        assertTrue(create.contains("VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY"))
    }

    @Test fun `resize reuses virtual display without rebuilding WebView`() {
        val surface = bodyOf("override fun onSurfaceChanged(")
        val resize = section(surface, "val virtualDisplay = this.virtualDisplay", "if (!XmbPrefs.readSupported())")
        assertTrue(resize.contains("virtualDisplay.resize(width, height, densityDpi)"))
        assertFalse(resize.contains("createVirtualDisplay("))
        assertFalse(resize.contains("WebView("))
        assertFalse(resize.contains("Presentation("))
        assertFalse(resize.contains("destroy()"))
    }

    @Test fun `hidden visibility pauses JavaScript before WebView once`() {
        val body = bodyOf("override fun onVisibilityChanged(")
        val hidden = blockAfter(body, "} else {")
        val jsPause = hidden.indexOf("window.setPaused(true)")
        val webPause = hidden.indexOf("webView.onPause()")
        assertTrue(jsPause >= 0 && webPause > jsPause)
        assertTrue(hidden.contains("if (!webViewPaused)"))
    }

    @Test fun `visible visibility resumes WebView before JavaScript`() {
        val body = bodyOf("override fun onVisibilityChanged(")
        val visible = section(body, "if (visible) {", "} else {")
        val webResume = visible.indexOf("webView.onResume()")
        val jsResume = visible.indexOf("window.setPaused(false)")
        assertTrue(webResume >= 0 && jsResume > webResume)
        assertTrue(visible.contains("if (webViewPaused)"))
    }

    @Test fun `page finish hidden path pauses WebView after JavaScript`() {
        val page = bodyOf("override fun onPageFinished(")
        val hidden = blockAfter(page, "if (!visible) {")
        val jsPause = hidden.indexOf("window.setPaused(true)")
        val webPause = hidden.indexOf("view.onPause()")
        assertTrue(jsPause >= 0 && webPause > jsPause)
        assertTrue(hidden.contains("if (!webViewPaused)"))
    }

    @Test fun `page finish ignores callbacks from a replaced WebView`() {
        val page = bodyOf("override fun onPageFinished(")
        val guard = page.indexOf("this@XmbEngine.webView !== view")
        val probe = page.indexOf("view.evaluateJavascript(")
        assertTrue("missing identity guard", guard >= 0)
        assertTrue("evaluateJavascript runs before identity guard", probe > guard)
    }

    @Test fun `ready timeout retries without marking unsupported`() {
        val timeout = section(src, "private val readyTimeout", "private val repoListener")
        assertTrue(timeout.contains("retryReadyProbe("))
        assertFalse(timeout.contains("markUnsupported"))
        assertFalse(timeout.contains("XmbPrefs.writeSupported(false)"))
    }

    @Test fun `cleanup releases every engine resource`() {
        val cleanup = bodyOf("private fun cleanup()")
        assertTrue(cleanup.contains("MatrixDataStore.removeOnChangeListener"))
        assertTrue(cleanup.contains("presentation?.dismiss()"))
        assertTrue(cleanup.contains("webView?.destroy()"))
        assertTrue(cleanup.contains("virtualDisplay?.release()"))
        assertTrue(cleanup.contains("webViewPaused = false"))
    }

    @Test fun `pref listener reacts to every xmb key`() {
        val listener = section(src, "private val repoListener", "override fun onCreate(")
        assertTrue(listener.contains("key == null"))
        assertTrue(listener.contains("applyPrefs()"))
        assertTrue(listener.contains("key.startsWith(\"xmb\")"))
        assertTrue(listener.contains("applyParam("))
    }

    @Test fun `ready apply sends all params and dedicated calls`() {
        val apply = bodyOf("private fun applyPrefs()")
        assertTrue(apply.contains("xmbApplyScript("))
        assertTrue(apply.contains("allParamValues()"))
    }

    @Test fun `single param apply is target qualified`() {
        val apply = bodyOf("private fun applyParam(")
        assertTrue(apply.contains("window.setParam("))
        assertTrue(apply.contains("param.target.wire"))
    }

    @Test fun `engine publishes the preset accent as wallpaper colors`() {
        val compute = bodyOf("override fun onComputeColors(): WallpaperColors")
        assertTrue(compute.contains("computeColors()"))
        assertTrue(compute.contains("WallpaperColors("))
        val accent = bodyOf("private fun computeColors(): WallpaperTint.Colors")
        assertTrue(accent.contains("XmbPrefs.accentRgb("))
        assertTrue(accent.contains("WallpaperTint.fromRgb("))
    }

    @Test fun `accent changes republish colors`() {
        val listener = section(src, "private val repoListener", "override fun onCreate(")
        assertTrue(listener.contains("publishColors()"))
        assertTrue(listener.contains("XmbGroup.TINT"))
    }
}
