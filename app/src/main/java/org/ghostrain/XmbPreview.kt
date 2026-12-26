// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import android.graphics.Color
import android.view.ViewGroup
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay

private const val XMB_PAGE = "file:///android_asset/xmb/index.html"
private const val XMB_READY_SCRIPT =
        "window.xmbWebGL2 === true && window.xmbReady === true"
private const val XMB_READY_TIMEOUT_MS = 10_000L

/**
 * Live XMB preview: hosts the bundled WebGL2 page in a [WebView] and mirrors
 * the wallpaper engine's lifecycle.
 *
 * - The card starts on pure black with a loading state and only accepts prefs
 *   once its readiness probe answers `"true"`; a failed probe, page error, or
 *   timeout switches to a clear fallback message instead of a blank black card.
 * - One `evaluateJavascript` call per snapshot applies every parameter, the
 *   preset, and the speed through the shared [xmbApplyScript].
 * - [animating] drives both the JS pause flag and WebView rendering; the
 *   applied state is tracked so duplicate pause/resume calls are skipped.
 * - Leaving the composition pauses the page best-effort and destroys the
 *   WebView, so no GL context or script outlives the card.
 * - The card is display-only: a foreground observer watches the gesture without
 *   consuming it, so the scrolling parent still scrolls and the WebView never
 *   steals the drag.
 * - A concise semantics summary describes the preset, speed, and preview state
 *   so the live feedback is not visual-only.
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
    var failed by remember { mutableStateOf(false) }
    // The preview owns its refresh signal: every pref write re-applies the
    // script, even when an ancestor skips a recomposition.
    var prefTick by remember { mutableIntStateOf(snapshotVersion) }
    DisposableEffect(Unit) {
        val listener: (String?) -> Unit = { prefTick++ }
        MatrixDataStore.addOnChangeListener(listener)
        onDispose { MatrixDataStore.removeOnChangeListener(listener) }
    }
    // Null until the first effect: readiness may arrive after composition, so
    // the initial pause state must be pushed once instead of assumed.
    val paused = remember { arrayOfNulls<Boolean>(1) }

    val stateText = stringResource(
            when {
                ready -> R.string.xmb_preview_state_ready
                failed -> R.string.xmb_preview_state_failed
                else -> R.string.xmb_preview_state_loading
            }
    )
    val presetName = xmbPresetDisplayName(XmbPrefs.readPreset())
    val summary = stringResource(
            R.string.xmb_preview_summary,
            presetName,
            XmbPrefs.readSpeed(),
            stateText
    )

    LaunchedEffect(ready) {
        if (!ready && !failed) {
            delay(XMB_READY_TIMEOUT_MS)
            if (!ready) failed = true
        }
    }

    Box(
            modifier = modifier
                    .background(ComposeColor.Black)
                    .semantics(mergeDescendants = true) {
                        contentDescription = summary
                        stateDescription = stateText
                    }
    ) {
        AndroidView(
                modifier = Modifier.fillMaxSize(),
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
                                if (webViewHolder[0] !== view) return@evaluateJavascript
                                if (result == "true") {
                                    ready = true
                                } else {
                                    failed = true
                                }
                            }
                        }

                        override fun onReceivedError(
                                view: WebView,
                                request: WebResourceRequest,
                                error: WebResourceError
                        ) {
                            if (webViewHolder[0] === view && request.isForMainFrame) {
                                failed = true
                            }
                        }
                    }
                    webView.loadUrl(XMB_PAGE)
                    webView
                }
        )
        if (!ready) {
            Box(
                    modifier = Modifier.fillMaxSize().background(ComposeColor.Black),
                    contentAlignment = Alignment.Center
            ) {
                if (failed) {
                    Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.widthIn(max = 280.dp).padding(16.dp)
                    ) {
                        Text(
                                stringResource(R.string.xmb_preview_failed_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = ComposeColor.White,
                                textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(
                                stringResource(R.string.xmb_preview_failed_text),
                                style = MaterialTheme.typography.bodySmall,
                                color = ComposeColor.White.copy(alpha = 0.8f),
                                textAlign = TextAlign.Center
                        )
                    }
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                color = ComposeColor.White,
                                strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                                stringResource(R.string.xmb_preview_loading),
                                style = MaterialTheme.typography.bodySmall,
                                color = ComposeColor.White.copy(alpha = 0.8f)
                        )
                    }
                }
            }
        }
        // Foreground observer: tracks the gesture to the end and never calls
        // consume(), so the scrollable parent keeps the drag and the WebView
        // below stays untouched.
        Box(
                modifier = Modifier.fillMaxSize()
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (event.changes.none { it.pressed }) break
                                }
                            }
                        }
        )
    }

    LaunchedEffect(ready, snapshotVersion, prefTick) {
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
            try {
                webView.onPause()
                (webView.parent as? ViewGroup)?.removeView(webView)
                webView.destroy()
            } finally {
                webViewHolder[0] = null
            }
        }
    }
}
