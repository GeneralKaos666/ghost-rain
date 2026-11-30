// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import java.util.Random
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Rain configuration shared by the live wallpaper engine and the Settings preview,
 * so both render from exactly the same values. Single source of rain pref keys and
 * defaults.
 */
data class RainSettings(
        val speedMul: Float,
        val hue: Int,
        val fontSizeMul: Float,
        val glyphKatakana: Boolean,
        val glyphDigits: Boolean,
        val glyphLatin: Boolean,
        val glyphSymbols: Boolean,
        val minLen: Int,
        val maxLen: Int,
        val shimmer: Float,
        val frameDelayMs: Int) {

    companion object {
        /**
         * Full-fidelity reader over a [MatrixDataStore.snapshot]: one rule for
         * keys, defaults, and clamping, shared by the engine and the preview.
         * Every numeric field is clamped to the [RainPrefs] UI range, so a
         * corrupt or hand-edited pref can never drive the renderer out of
         * bounds.
         */
        fun fromSnapshot(s: Map<String, Any?>): RainSettings {
            fun i(k: String) = (s[k] as? Int) ?: RainPrefs.intDefault(k)
            fun b(k: String) = (s[k] as? Boolean) ?: true
            val rawMin = i("rainMinLen").coerceIn(RainPrefs.LEN_MIN, RainPrefs.LEN_MAX)
            val rawMax = i("rainMaxLen").coerceIn(RainPrefs.LEN_MIN, RainPrefs.LEN_MAX)
            val fps = i("rainFps").coerceIn(RainPrefs.FPS_MIN, RainPrefs.FPS_MAX)
            return RainSettings(
                    speedMul = i("rainSpeed").coerceIn(RainPrefs.SPEED_MIN, RainPrefs.SPEED_MAX) / 100f,
                    hue = i("rainHue").coerceIn(RainPrefs.HUE_MIN, RainPrefs.HUE_MAX),
                    fontSizeMul = i("rainFontSize").coerceIn(RainPrefs.FONT_MIN, RainPrefs.FONT_MAX) / 100f,
                    glyphKatakana = b("glyphKatakana"),
                    glyphDigits = b("glyphDigits"),
                    glyphLatin = b("glyphLatin"),
                    glyphSymbols = b("glyphSymbols"),
                    minLen = minOf(rawMin, rawMax),
                    maxLen = maxOf(rawMin, rawMax),
                    shimmer = i("shimmer").coerceIn(RainPrefs.SHIMMER_MIN, RainPrefs.SHIMMER_MAX) / 100f,
                    frameDelayMs = (1000f / fps).roundToInt().coerceIn(16, 100))
        }
    }
}

/**
 * Stateful matrix-rain renderer. Owns per-column state and draws onto any Canvas.
 * The wallpaper drives it at full screen size; the Settings preview drives it at the
 * virtual screen size and scales the canvas down, so both look identical.
 */
private const val BODY_BUCKETS = 256

class RainRenderer(private val density: Float) {

    private val rnd = Random()

    // Cached weighted glyph pool; rebuilt only when the enabled flags change.
    private var glyphMask = -1
    private var glyphPool = CharArray(0)

    private val rain = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.MONOSPACE   // fallback covers katakana
    }
    private val hsvTemp = FloatArray(3)

    private var w = 0
    private var h = 0
    var cell = 0f
        private set
    private var cols = 0

    private var headY = FloatArray(0)
    private var speed = FloatArray(0)
    private var len = IntArray(0)
    private var cellGlyphs: Array<CharArray>? = null
    private var brightness: Array<FloatArray>? = null

    // Body colours depend only on (hue, brightness). Precompute one table per
    // hue so the frame loop never calls Color.HSVToColor per glyph.
    private val bodyColors = IntArray(BODY_BUCKETS)
    private val colorHsv = FloatArray(3)
    private var colorHue = Int.MIN_VALUE

    /** Recompute geometry and respawn every column. Call on surface size change. */
    fun resize(width: Int, height: Int, s: RainSettings) {
        w = width
        h = height
        cell = RainGeometry.cellSize(density, s.fontSizeMul)
        rain.textSize = cell * 0.92f
        cols = RainGeometry.columns(w, cell)
        headY = FloatArray(cols)
        speed = FloatArray(cols)
        len = IntArray(cols)
        cellGlyphs = Array(cols) { CharArray(0) }
        brightness = Array(cols) { FloatArray(0) }
        ensureGlyphPool(s)
        for (i in 0 until cols) respawn(i, true, s)
    }

    /**
     * Change glyph size without respawning existing columns: positions scale
     * with the cell size, while speed stays pixel-based like a fresh respawn.
     * Glyphs and brightness stay put, and only newly added columns are created.
     * Used while dragging the font-size slider so rain keeps falling continuously.
     */
    fun setFontSize(s: RainSettings) {
        val glyphs = cellGlyphs
        val brights = brightness
        if (w <= 0 || h <= 0 || cell <= 0f || glyphs == null || brights == null) {
            resize(w, h, s)
            return
        }
        val newCell = RainGeometry.cellSize(density, s.fontSizeMul)
        if (newCell == cell) return
        ensureGlyphPool(s)
        val newCols = RainGeometry.columns(w, newCell)
        val keep = minOf(cols, newCols)
        val newHeadY = FloatArray(newCols)
        val newSpeed = FloatArray(newCols)
        val newLen = IntArray(newCols)
        val newGlyphs = Array(newCols) { CharArray(0) }
        val newBrights = Array(newCols) { FloatArray(0) }
        for (i in 0 until keep) {
            newHeadY[i] = RainGeometry.rescale(headY[i], cell, newCell)
            // respawn() derives speed from h and speedMul, never from cell.
            // Rescaling here would make a drag fall faster than a fresh build.
            newSpeed[i] = speed[i]
            newLen[i] = len[i]
            newGlyphs[i] = glyphs[i]
            newBrights[i] = brights[i]
        }
        cell = newCell
        rain.textSize = cell * 0.92f
        cols = newCols
        headY = newHeadY
        speed = newSpeed
        len = newLen
        cellGlyphs = newGlyphs
        brightness = newBrights
        for (i in keep until newCols) respawn(i, true, s)
    }

    /** Advance and draw one frame. */
    fun draw(c: Canvas, dt: Float, s: RainSettings) {
        val glyphs = cellGlyphs ?: return
        val brights = brightness ?: return
        ensureGlyphPool(s)
        hsvTemp[0] = s.hue.toFloat()
        hsvTemp[1] = 0.30f
        hsvTemp[2] = 1.0f
        val leadColor = Color.HSVToColor(255, hsvTemp)
        ensureBodyColors(s.hue)
        for (i in 0 until cols) {
            headY[i] += speed[i] * dt                   // FALL
            if (headY[i] - len[i] * cell > h) respawn(i, false, s)

            val x = i * cell
            val columnGlyphs = glyphs[i]
            val columnBright = brights[i]
            for (j in 0 until columnGlyphs.size) {
                if (rnd.nextFloat() < s.shimmer) columnGlyphs[j] = randGlyph()  // SHIMMER
                val y = headY[i] - j * cell
                if (y < -cell || y > h + cell) continue
                if (j == 0) {
                    rain.color = leadColor
                } else {
                    val b = if (j < columnBright.size) columnBright[j] else 0.08f
                    rain.color = bodyColors[(b * (BODY_BUCKETS - 1)).roundToInt()
                            .coerceIn(0, BODY_BUCKETS - 1)]
                }
                c.drawText(columnGlyphs, j, 1, x, y, rain)
            }
        }
    }

    /** Rebuild the body-colour table only when the hue changes. */
    private fun ensureBodyColors(hue: Int) {
        if (hue == colorHue) return
        colorHue = hue
        colorHsv[0] = hue.toFloat()
        colorHsv[1] = 1.0f
        for (b in 0 until BODY_BUCKETS) {
            // Matches the per-glyph falloff floor in respawn().
            colorHsv[2] = maxOf(0.08f, b / (BODY_BUCKETS - 1f))
            bodyColors[b] = Color.HSVToColor(255, colorHsv)
        }
    }

    /** Rebuild the flat glyph pool only when a glyph toggle changes. */
    private fun ensureGlyphPool(s: RainSettings) {
        val flags = (if (s.glyphKatakana) 1 else 0) or
                (if (s.glyphDigits) 2 else 0) or
                (if (s.glyphLatin) 4 else 0) or
                (if (s.glyphSymbols) 8 else 0)
        if (flags == glyphMask) return
        glyphMask = flags
        glyphPool = RainGlyphs.pool(
                s.glyphKatakana, s.glyphDigits, s.glyphLatin, s.glyphSymbols)
    }

    private fun randGlyph(): Char =
            if (glyphPool.isEmpty()) ' ' else glyphPool[rnd.nextInt(glyphPool.size)]

    private fun respawn(i: Int, initial: Boolean, s: RainSettings) {
        len[i] = s.minLen + rnd.nextInt(s.maxLen - s.minLen + 1)
        cellGlyphs!![i] = CharArray(len[i]) { randGlyph() }
        // Precompute this column's brightness falloff once, so the frame loop
        // never calls Math.pow per glyph.
        val n = len[i]
        val denom = maxOf(n - 1, 1).toFloat()
        val b = FloatArray(n)
        for (j in 0 until n) {
            b[j] = maxOf(0.08f, (1 - j / denom).toDouble().pow(1.4).toFloat())
        }
        brightness!![i] = b
        speed[i] = h * (0.12f + rnd.nextFloat() * 0.42f) * s.speedMul
        headY[i] = if (initial) {
            rnd.nextFloat() * (h + len[i] * cell) - len[i] * cell
        } else {
            -len[i] * cell - if (rnd.nextFloat() < 0.35f) rnd.nextFloat() * h else 0f
        }
    }
}
