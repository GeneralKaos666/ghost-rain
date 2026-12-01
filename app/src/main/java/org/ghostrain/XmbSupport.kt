// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

private const val PROBE_SCRIPT = "!!document.createElement('canvas').getContext('webgl2')"
private const val PROBE_PAGE = "<html><body></body></html>"
private const val PROBE_TIMEOUT_MS = 5_000L

/**
 * Remembers whether WebGL2 is usable by the XMB wallpaper.
 *
 * A hidden WebView evaluates a canvas context probe on a local data page. The
 * result is cached through [XmbPrefs.writeSupported]; the returned state starts
 * from the stored value so the Settings row does not blink during the probe.
 * A missing WebView feature, an exception, or an explicit negative result writes
 * `false`. A probe timeout is not a definite negative: it leaves the stored
 * value unchanged and retries the probe once.
 */
@Composable
fun rememberXmbWebGl2Supported(): Boolean {
    val context = LocalContext.current
    var supported by remember { mutableStateOf(XmbPrefs.readSupported()) }
    val webViewHolder = remember { arrayOfNulls<WebView>(1) }
    val settled = remember { booleanArrayOf(false) }
    val handler = remember { Handler(Looper.getMainLooper()) }

    fun settle(value: Boolean) {
        if (settled[0]) return
        settled[0] = true
        XmbPrefs.writeSupported(value)
        supported = value
    }

    val canProbe = remember(context) {
        context.findActivity() != null && try {
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_WEBVIEW)
        } catch (e: SecurityException) {
            false
        }
    }

    // Timeout retry: a slow page must not be recorded as unsupported.
    fun retryProbe() {
        val webView = webViewHolder[0] ?: return
        try {
            webView.evaluateJavascript(PROBE_SCRIPT) { result ->
                when (result) {
                    "true" -> settle(true)
                    "false" -> settle(false)
                    else -> Unit
                }
            }
        } catch (e: Exception) {
            settle(false)
        }
    }

    DisposableEffect(canProbe) {
        var attempt = 0
        val timeout = object : Runnable {
            override fun run() {
                if (settled[0]) return
                if (attempt > 0) return
                attempt = 1
                retryProbe()
                handler.postDelayed(this, PROBE_TIMEOUT_MS)
            }
        }
        if (canProbe) {
            handler.postDelayed(timeout, PROBE_TIMEOUT_MS)
        } else {
            settle(false)
        }
        onDispose {
            handler.removeCallbacks(timeout)
            webViewHolder[0]?.destroy()
            webViewHolder[0] = null
        }
    }

    AndroidView(
        modifier = Modifier
                .size(1.dp)
                .alpha(0f),
        factory = { ctx ->
            if (!canProbe) {
                View(ctx)
            } else {
                try {
                    val webView = WebView(context.findActivity() ?: ctx)
                    webViewHolder[0] = webView
                    webView.apply {
                        settings.javaScriptEnabled = true
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView, url: String) {
                                try {
                                    view.evaluateJavascript(PROBE_SCRIPT) { result ->
                                        when (result) {
                                            "true" -> settle(true)
                                            "false" -> settle(false)
                                            else -> Unit
                                        }
                                    }
                                } catch (e: Exception) {
                                    settle(false)
                                }
                            }
                        }
                        loadData(PROBE_PAGE, "text/html", "UTF-8")
                    }
                } catch (e: Exception) {
                    settle(false)
                    View(ctx)
                }
            }
        }
    )
    return supported
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
