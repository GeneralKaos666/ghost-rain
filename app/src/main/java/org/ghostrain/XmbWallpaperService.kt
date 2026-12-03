// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import android.app.Presentation
import android.app.WallpaperColors
import android.content.Context
import android.graphics.Color
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import android.view.ViewGroup
import android.view.WindowManager.InvalidDisplayException
import android.webkit.WebView
import android.webkit.WebViewClient

/** Live wallpaper that renders the bundled XMB page onto a virtual display. */
class XmbWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = XmbEngine()

    inner class XmbEngine : Engine() {

        private val handler = Handler(Looper.getMainLooper())

        private var preset = XmbPrefs.DEFAULT_PRESET
        private var speed = XmbPrefs.DEFAULT_SPEED
        private var visible = false
        private var jsReady = false
        private var webViewPaused = false
        private var listenerRegistered = false
        private var readyAttempt = 0
        private var reportedColors: WallpaperTint.Colors? = null

        private var virtualDisplay: VirtualDisplay? = null
        private var webView: WebView? = null
        private var presentation: Presentation? = null

        // A timeout is not a definite negative: retry the probe once, then stop.
        private val readyTimeout = object : Runnable {
            override fun run() {
                val view = webView ?: return
                if (jsReady || readyAttempt > 0) return
                readyAttempt = 1
                retryReadyProbe(view)
                handler.postDelayed(this, 5_000L)
            }
        }

        private val repoListener: (String?) -> Unit = { key ->
            when {
                key == null -> {
                    refreshPrefs()
                    applyPrefs()
                    publishColors()
                }
                key.startsWith("xmb") -> {
                    when (key) {
                        XmbPrefs.KEY_SUPPORTED -> Unit
                        XmbPrefs.KEY_PRESET -> {
                            refreshPrefs()
                            applyPreset()
                            publishColors()
                        }
                        XmbPrefs.KEY_SPEED -> {
                            refreshPrefs()
                            applySpeed()
                        }
                        else -> XmbPrefs.paramForPrefKey(key)?.let { param ->
                            applyParam(param, XmbPrefs.readParam(param))
                            if (param.group == XmbGroup.TINT) publishColors()
                        }
                    }
                }
            }
        }

        override fun onCreate(holder: SurfaceHolder) {
            super.onCreate(holder)
            MatrixDataStore.startup(applicationContext)
            refreshPrefs()
            ensureListener()
        }

        private fun ensureListener() {
            if (listenerRegistered) return
            MatrixDataStore.addOnChangeListener(repoListener)
            listenerRegistered = true
        }

        private fun refreshPrefs() {
            preset = XmbPrefs.gradientPreset(XmbPrefs.readPreset())
            speed = XmbPrefs.readSpeed()
        }

        private fun applyPrefs() {
            if (!jsReady) return
            val webView = this.webView ?: return
            webView.evaluateJavascript(xmbApplyScript(XmbPrefs.allParamValues(), preset, speed), null)
        }

        private fun applyParam(param: XmbParam, value: Float) {
            if (!jsReady) return
            val webView = this.webView ?: return
            webView.evaluateJavascript(
                    "window.setParam(\"${param.target.wire}\", \"${param.key}\", $value)",
                    null
            )
        }

        private fun applyPreset() {
            if (!jsReady) return
            webView?.evaluateJavascript("window.setPreset(\"$preset\")", null)
        }

        private fun applySpeed() {
            if (!jsReady) return
            webView?.evaluateJavascript("window.setSpeed($speed)", null)
        }

        /**
         * Re-runs the readiness probe after a timeout. Only an explicit `false`
         * marks the wallpaper unsupported; any other result is left to the
         * second timeout.
         */
        private fun retryReadyProbe(view: WebView) {
            view.evaluateJavascript(
                "window.xmbWebGL2 === true && window.xmbReady === true"
            ) { result ->
                if (this@XmbEngine.webView !== view) return@evaluateJavascript
                if (jsReady) return@evaluateJavascript
                when (result) {
                    "true" -> {
                        jsReady = true
                        applyPrefs()
                    }
                    "false" -> markUnsupported()
                }
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            if (width <= 0 || height <= 0) return
            val densityDpi = resources.displayMetrics.densityDpi

            // Resize the existing display; JS and WebView state must survive it.
            val virtualDisplay = this.virtualDisplay
            if (virtualDisplay != null) {
                virtualDisplay.resize(width, height, densityDpi)
                return
            }

            if (!XmbPrefs.readSupported()) {
                clearSurface(holder)
                return
            }

            ensureListener()
            val displayManager = getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            if (displayManager == null) {
                markUnsupported(holder)
                return
            }
            val virtualDisplayNew = try {
                displayManager.createVirtualDisplay(
                    "XmbWallpaperDisplay",
                    width,
                    height,
                    densityDpi,
                    holder.surface,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION or
                            DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY
                )
            } catch (_: Exception) {
                markUnsupported(holder)
                return
            }
            this.virtualDisplay = virtualDisplayNew

            val displayContext = try {
                createDisplayContext(virtualDisplayNew.display)
            } catch (_: Exception) {
                markUnsupported(holder)
                return
            }
            val webView = try {
                WebView(displayContext)
            } catch (_: Exception) {
                markUnsupported(holder)
                return
            }
            readyAttempt = 0
            this.webView = webView
            webView.setBackgroundColor(Color.BLACK)
            webView.settings.javaScriptEnabled = true
            webView.settings.allowFileAccess = true
            webView.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) {
                    if (this@XmbEngine.webView !== view) return
                    view.evaluateJavascript(
                        "window.xmbWebGL2 === true && window.xmbReady === true"
                    ) { result ->
                        if (this@XmbEngine.webView !== view) return@evaluateJavascript
                        if (result == "false") {
                            markUnsupported()
                            return@evaluateJavascript
                        }
                        if (result != "true") return@evaluateJavascript
                        handler.removeCallbacks(readyTimeout)
                        jsReady = true
                        applyPrefs()
                        if (!visible) {
                            view.evaluateJavascript("window.setPaused(true)", null)
                            if (!webViewPaused) {
                                view.onPause()
                                webViewPaused = true
                            }
                        }
                    }
                    handler.postDelayed(readyTimeout, 5_000L)
                }
            }
            webView.loadUrl("file:///android_asset/xmb/index.html")

            val presentation = try {
                Presentation(displayContext, virtualDisplayNew.display)
            } catch (_: Exception) {
                markUnsupported(holder)
                return
            }
            this.presentation = presentation
            presentation.setContentView(webView, ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            ))
            try {
                presentation.show()
            } catch (_: InvalidDisplayException) {
                markUnsupported(holder)
            }
        }

        override fun onVisibilityChanged(visible: Boolean) {
            super.onVisibilityChanged(visible)
            this.visible = visible
            val webView = this.webView ?: return
            if (visible) {
                if (webViewPaused) {
                    webView.onResume()
                    webViewPaused = false
                }
                if (jsReady) webView.evaluateJavascript("window.setPaused(false)", null)
            } else {
                if (jsReady) webView.evaluateJavascript("window.setPaused(true)", null)
                if (!webViewPaused) {
                    webView.onPause()
                    webViewPaused = true
                }
            }
        }

        /**
         * Publish the XMB preset accent as the wallpaper colors so the platform
         * can theme from it. Without this override the framework default
         * returns `null` and every Material You palette falls back to baseline.
         */
        override fun onComputeColors(): WallpaperColors {
            val colors = computeColors()
            reportedColors = colors
            return WallpaperColors(
                    Color.valueOf(colors.primary),
                    Color.valueOf(colors.secondary),
                    Color.valueOf(colors.tertiary)
            )
        }

        private fun computeColors(): WallpaperTint.Colors {
            val (red, green, blue) = XmbPrefs.readColor()
            val (r, g, b) = XmbPrefs.accentRgb(XmbPrefs.readPreset(), red, green, blue)
            return WallpaperTint.fromRgb(r, g, b)
        }

        /** Re-publish only when the accent actually changed (slider bursts). */
        private fun publishColors() {
            val colors = computeColors()
            if (colors == reportedColors) return
            reportedColors = colors
            notifyColorsChanged()
        }

        private fun markUnsupported(holder: SurfaceHolder = surfaceHolder) {
            XmbPrefs.writeSupported(false)
            cleanup()
            clearSurface(holder)
        }

        private fun clearSurface(holder: SurfaceHolder) {
            try {
                val canvas = holder.lockCanvas() ?: return
                try {
                    canvas.drawColor(Color.BLACK)
                } finally {
                    holder.unlockCanvasAndPost(canvas)
                }
            } catch (_: Exception) {
                // Surface may already be gone; black is the normal background.
            }
        }

        private fun cleanup() {
            handler.removeCallbacks(readyTimeout)
            if (listenerRegistered) {
                MatrixDataStore.removeOnChangeListener(repoListener)
                listenerRegistered = false
            }
            jsReady = false
            webViewPaused = false
            readyAttempt = 0
            try {
                presentation?.dismiss()
            } catch (_: Exception) {
                // Already dismissed.
            }
            presentation = null
            try {
                webView?.destroy()
            } catch (_: Exception) {
                // WebView already released.
            }
            webView = null
            try {
                virtualDisplay?.release()
            } catch (_: Exception) {
                // Virtual display already released.
            }
            virtualDisplay = null
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            cleanup()
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            cleanup()
            super.onDestroy()
        }
    }
}
