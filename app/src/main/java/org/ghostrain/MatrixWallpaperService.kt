// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import android.app.KeyguardManager
import android.app.WallpaperColors
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.ConnectivityManager
import android.net.Network
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder

/**
 * Matrix-rain live wallpaper with one configurable HUD for both the home and
 * the lock screen. The rain itself is drawn by [RainRenderer]; HUD lines come
 * from [StatsSource] off the frame thread.
 *
 * The HUD's NET line respects the real lock state at runtime (IP only when
 * unlocked); in the wallpaper-picker preview (`isPreview()`) it shows the IP so
 * the preview reflects what was configured.
 */
class MatrixWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = MatrixEngine()

    inner class MatrixEngine : Engine() {

        private val handler = Handler(Looper.getMainLooper())
        private var visible = false
        private var w = 0
        private var h = 0
        private var lastFrame = 0L

        private lateinit var hudText: Paint
        private lateinit var panel: Paint
        private lateinit var vt: Typeface

        private lateinit var km: KeyguardManager
        private var netCm: ConnectivityManager? = null
        private var netCb: ConnectivityManager.NetworkCallback? = null
        private var showHud = true
        private var hudPos = 0.5f
        private var hudX = 0.5f
        private var hudScale = 1.0f
        private var density = 1f
        private lateinit var rainRenderer: RainRenderer
        private lateinit var rainSettings: RainSettings
        private lateinit var stats: StatsSource

        private var lastStats = 0L
        private var lastLocked = false
        private var hudFrame: StatsSource.HudFrame? = null

        private val frame: Runnable = object : Runnable {
            override fun run() {
                drawFrame()
                if (visible) handler.postDelayed(this, rainSettings.frameDelayMs.toLong())
            }
        }

        override fun onCreate(holder: SurfaceHolder) {
            super.onCreate(holder)
            density = resources.displayMetrics.density
            rainRenderer = RainRenderer(density)
            stats = StatsSource(applicationContext)

            vt = try {
                Typeface.createFromAsset(assets, "VT323-Regular.ttf")
            } catch (_: Exception) {
                Typeface.MONOSPACE
            }

            hudText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = vt
                color = 0xFF00FF66.toInt()
            }

            panel = Paint().apply {
                color = 0xC8000A00.toInt()
            }

            // DataStore is the source of truth: one blocking load runs the
            // one-time legacy migration, then every read hits the snapshot.
            MatrixDataStore.startup(this@MatrixWallpaperService)
            MatrixDataStore.addOnChangeListener(repoListener)
            readPrefs()
            km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager

            // Force an immediate stat refresh whenever the active network changes,
            // so the IP updates instantly on Wi-Fi <-> cellular switches.
            netCm = applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            if (netCm != null) {
                netCb = object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(n: Network) { lastStats = 0 }
                    override fun onLost(n: Network) { lastStats = 0 }
                }
                try { netCm!!.registerDefaultNetworkCallback(netCb!!) } catch (_: Exception) { }
            }
        }

        // Snapshot reader: replaces the old OnSharedPreferenceChangeListener
        // (Settings writes land in the snapshot synchronously, so the engine
        // sees them on the next frame at the latest — this listener rebuilds
        // immediately, exactly like before).
        private val repoListener: (String?) -> Unit = { _ ->
            // Batches notify with a null key, so detect the font change from the
            // snapshot instead of relying on the changed-key argument.
            val oldFontMul = rainSettings.fontSizeMul
            val oldHue = rainSettings.hue
            readPrefs()
            if (oldFontMul != rainSettings.fontSizeMul && w > 0 && h > 0) {
                rainRenderer.setFontSize(rainSettings)
            }
            // The system caches the colors it extracted at the last request;
            // without this the new hue never reaches the Material You palette.
            if (oldHue != rainSettings.hue) notifyColorsChanged()
        }

        private fun readPrefs() {
            showHud = MatrixDataStore.getBoolean(HudPrefs.keyOf("hud"), true)
            hudPos = HudPrefs.clampInt(
                    "hudPos", MatrixDataStore.getInt("hudPos", HudPrefs.intDefault("hudPos"))) / 100f
            hudX = HudPrefs.clampInt(
                    "hudX", MatrixDataStore.getInt("hudX", HudPrefs.intDefault("hudX"))) / 100f
            hudScale = HudPrefs.clampInt(
                    "hudScale", MatrixDataStore.getInt("hudScale", HudPrefs.intDefault("hudScale"))) / 100f
            rainSettings = RainSettings.fromSnapshot(MatrixDataStore.snapshot())
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            w = width
            h = height
            rainRenderer.resize(w, h, rainSettings)
        }

        override fun onVisibilityChanged(v: Boolean) {
            visible = v
            handler.removeCallbacks(frame)
            if (v) {
                lastFrame = 0
                lastStats = 0
                handler.post(frame)
            }
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            visible = false
            handler.removeCallbacks(frame)
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            handler.removeCallbacks(frame)
            stats.shutdown()
            MatrixDataStore.removeOnChangeListener(repoListener)
            netCm?.let { cm ->
                netCb?.let { cb ->
                    try { cm.unregisterNetworkCallback(cb) } catch (_: Exception) { }
                }
            }
            super.onDestroy()
        }

        /**
         * Publish the rain hue as the wallpaper colors so the platform can
         * theme from it. Without this override the framework default returns
         * `null` and every Material You palette falls back to the baseline.
         */
        override fun onComputeColors(): WallpaperColors {
            val hue = if (::rainSettings.isInitialized) {
                rainSettings.hue
            } else {
                RainPrefs.intDefault("rainHue")
            }
            val tint = WallpaperTint.colors(hue)
            return WallpaperColors(
                    Color.valueOf(tint.primary),
                    Color.valueOf(tint.secondary),
                    Color.valueOf(tint.tertiary)
            )
        }

        private fun drawFrame() {
            val now = SystemClock.elapsedRealtime()
            val dt = if (lastFrame == 0L) 0.033f else minOf(0.1f, (now - lastFrame) / 1000f)
            lastFrame = now

            val holder = surfaceHolder
            var c: Canvas? = null
            try {
                c = holder.lockCanvas()
                if (c == null) return
                c.drawColor(0xFF000000.toInt())
                rainRenderer.draw(c, dt, rainSettings)
                val locked = !isPreview && km.isKeyguardLocked()
                if (locked != lastLocked) {
                    lastStats = 0
                    lastLocked = locked
                }  // rebuild HUD instantly on (un)lock
                if (showHud) drawHud(c, locked)
            } finally {
                if (c != null) holder.unlockCanvasAndPost(c)
            }
        }

        private fun drawHud(c: Canvas, locked: Boolean) {
            val now = SystemClock.elapsedRealtime()
            // `lastStats == 0` is the "never gathered" sentinel. It must stay a
            // sentinel: an empty HUD (all elements off) used to re-gather here
            // every frame, paying binder and /proc costs 30 times a second.
            if (lastStats == 0L || now - lastStats > 1000) {
                lastStats = now
                stats.request(locked, handler) { frame -> hudFrame = frame }
            }
            val frame = hudFrame ?: return
            val hud = frame.lines
            hudText.color = frame.textColor
            panel.color = frame.panelColor
            val n = hud.size
            if (n == 0) return
            val size = HudLayout.hudTextSize(density, rainSettings.fontSizeMul, hudScale)
            hudText.textSize = size
            hudText.textAlign = Paint.Align.CENTER
            var panelW = 0f
            for (s in hud) panelW = maxOf(panelW, hudText.measureText(s))
            // One placement rule, shared with the Settings preview.
            val p = HudLayout.place(w.toFloat(), h.toFloat(), panelW, n, size, hudX, hudPos)
            c.drawRect(p.panelLeft, p.panelTop,
                    p.panelLeft + p.panelWidth, p.panelTop + p.panelHeight, panel)
            for (i in 0 until n) c.drawText(hud[i], p.centerX, p.firstBaseline + i * p.lineHeight, hudText)
        }


    }
}
