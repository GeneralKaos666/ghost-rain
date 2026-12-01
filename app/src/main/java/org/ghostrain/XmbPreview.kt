// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import android.graphics.Color
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

private const val XMB_PAGE = "file:///android_asset/xmb/index.html"
private const val XMB_READY_SCRIPT =
        "window.xmbWebGL2 === true && window.xmbReady === true"

/**
 * Live XMB preview: hosts the bundled WebGL2 page in a [WebView] and mirrors
 * the wallpaper engine's lifecycle.
 *
 * - The page starts hidden behind a black background and only accepts prefs
 *   once its readiness probe answers `"true"`; until then the card stays black.
 * - One `evaluateJavascript` call per snapshot applies every parameter, the
 *   preset, and the speed through the shared [xmbApplyScript].
 * - [animating] drives both the JS pause flag and WebView rendering; the
 *   applied state is tracked so duplicate pause/resume calls are skipped.
 * - Leaving the composition pauses the page best-effort and destroys the
 *   WebView, so no GL context or script outlives the card.
 *
 * @param animating preview loop on/off; the caller passes the activity
 * `resumed` state.
 * @param snapshotVersion tick that re-applies prefs after a write.
 */
@Composable
internal fun XmbPreview(
        animating: Boolean,
        snapshotVersion: Int,
        modifier: Modifier = Modifier
) {
    val webViewHolder = remember { arrayOfNulls<WebView>(1) }
    var ready by remember { mutableStateOf(false) }
    // Null until the first effect: readiness may arrive after composition, so
    // the initial pause state must be pushed once instead of assumed.
    val paused = remember { arrayOfNulls<Boolean>(1) }

    AndroidView(
            modifier = modifier,
            factory = { ctx ->
                val webView = WebView(ctx)
                webViewHolder[0] = webView
                webView.setBackgroundColor(Color.BLACK)
                webView.settings.javaScriptEnabled = true
                webView.settings.allowFileAccess = true
                webView.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String) {
                        // A replaced WebView must not flip this card's state.
                        if (webViewHolder[0] !== view) return
                        view.evaluateJavascript(XMB_READY_SCRIPT) { result ->
                            if (result == "true") ready = true
                        }
                    }
                }
                webView.loadUrl(XMB_PAGE)
                webView
            }
    )

    LaunchedEffect(ready, snapshotVersion) {
        if (!ready) return@LaunchedEffect
        val webView = webViewHolder[0] ?: return@LaunchedEffect
        webView.evaluateJavascript(
                xmbApplyScript(
                        XmbPrefs.allParamValues(),
                        XmbPrefs.gradientPreset(XmbPrefs.readPreset()),
                        XmbPrefs.readSpeed()
                ),
                null
        )
    }

    LaunchedEffect(ready, animating) {
        if (!ready) return@LaunchedEffect
        val webView = webViewHolder[0] ?: return@LaunchedEffect
        if (paused[0] == !animating) return@LaunchedEffect
        paused[0] = !animating
        if (animating) {
            webView.evaluateJavascript("window.setPaused(false)", null)
            webView.onResume()
        } else {
            webView.evaluateJavascript("window.setPaused(true)", null)
            webView.onPause()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            val webView = webViewHolder[0] ?: return@onDispose
            try {
                webView.evaluateJavascript("window.setPaused(true)", null)
            } catch (_: Exception) {
                // The page may already be torn down; disposal is best-effort.
            }
            webView.destroy()
            webViewHolder[0] = null
        }
    }
}
