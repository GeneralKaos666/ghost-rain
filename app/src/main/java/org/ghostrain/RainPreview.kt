// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import android.graphics.Paint
import android.graphics.Typeface
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

/**
 * Pure-Compose settings preview: a [Canvas] that drives the shared
 * [RainRenderer] with the same resize/draw/dt discipline as the wallpaper, so
 * the same prefs render the same image:
 *
 * - Box-sized rendering: the engine is sized to the preview box (`sw`/`sh`
 *   from layout), so the rain fills the card instead of pillarboxing a
 *   portrait display frame. Wallpaper placement rules still apply inside that
 *   box: same `size`/`pad`/`lh` factors and same clamp-into-rect positioning.
 * - Wall-clock dt: each frame advances by the time actually elapsed since the
 *   previous draw (first frame uses the nominal frame delay), clamped to
 *   0.1s like the wallpaper engine, so extra recompositions from slider drags
 *   or scrolling neither speed up nor slow down the rain.
 * - HUD box: measured with an `android.graphics.Paint` carrying the VT323
 *   typeface (loaded from assets, monospace fallback), same `size`/`pad`/`lh`
 *   factors, same clamp-into-rect positioning, same centered green text on a
 *   translucent fill — all rasterized through `nativeCanvas` with the same
 *   paint values, so pixels match the legacy view within rounding.
 * - Frame loop: a `LaunchedEffect` re-triggers a redraw every `frameDelayMs`
 *   while [animating]; leaving the composition cancels
 *   the loop with no leak. `resize(sw, sh, rain)` runs on first composition;
 *   later `fontSizeMul` changes use `setFontSize`, mirroring `setRain`.
 *
 * @param animating rain loop on/off; the caller passes the activity
 * `resumed` state (host screen open + activity lifecycle).
 */
@Composable
fun RainPreview(
        animating: Boolean,
        snapshotVersion: Int,
        modifier: Modifier = Modifier
) {
    // The preview owns its refresh signal: every pref write bumps this tick,
    // so a hue drag recolors the rain even when an ancestor skips a
    // recomposition because its own snapshotVersion did not change.
    var prefTick by remember { mutableIntStateOf(snapshotVersion) }
    DisposableEffect(Unit) {
        val listener: (String?) -> Unit = { prefTick++ }
        MatrixDataStore.addOnChangeListener(listener)
        onDispose { MatrixDataStore.removeOnChangeListener(listener) }
    }

    val px = MatrixDataStore.getInt("hudX", 50) / 100f
    val py = MatrixDataStore.getInt("hudPos", 50) / 100f
    val scale = MatrixDataStore.getInt("hudScale", 100) / 100f
    @Suppress("UNUSED_EXPRESSION")
    prefTick
    val lines = previewLines()
    val rain = remember(snapshotVersion, prefTick) {
        RainSettings.fromSnapshot(MatrixDataStore.snapshot())
    }
    // Per-screen opt-in Material You HUD: OFF keeps the legacy green paint
    // values (identical to the wallpaper engine defaults); ON follows the
    // Compose palette (the engine resolves the equivalent system accents).
    val dynamic = MatrixDataStore.getBoolean(HudPrefs.keyOf("hudDynamic"), HudPrefs.HUD_DYNAMIC_DEFAULT)
    val scheme = MaterialTheme.colorScheme
    val previewText = if (dynamic) scheme.primary else Color(0xFF00FF66)
    val previewFill = if (dynamic) scheme.surfaceVariant.copy(alpha = 0.78f) else Color(0x3300FF66)

    val context = LocalContext.current
    val metrics = context.resources.displayMetrics
    val density = metrics.density
    // The preview renders at its own box size (not the display aspect), so it
    // fills the card like the XMB preview instead of pillarboxing a portrait
    // phone frame inside a wide card.
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    val sw = viewSize.width
    val sh = viewSize.height
    val aspect = if (sh > 0) sw / sh.toFloat() else 1f
    fun dp(d: Float): Int = (d * density).roundToInt()

    // Sentinel outside the density key: reset it here so a fresh renderer
    // from a density change always gets resize() before its first draw.
    val lastFontSizeMul = remember { floatArrayOf(-1f) }
    val lastSurface = remember { intArrayOf(0, 0) }
    val renderer = remember(density) {
        lastFontSizeMul[0] = -1f
        lastSurface[0] = 0
        lastSurface[1] = 0
        RainRenderer(density)
    }
    val vt = remember {
        try {
            Typeface.createFromAsset(context.assets, "VT323-Regular.ttf")
        } catch (_: Exception) {
            Typeface.MONOSPACE
        }
    }
    // Paints configured exactly like the legacy PreviewView init block.
    val screen = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF000000.toInt() }
    }
    val box = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(1f).toFloat()
            color = 0xFF00FF66.toInt()
        }
    }
    val boxFill = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x3300FF66.toInt() }
    }
    val meas = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = vt }
    }
    val lineP = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = vt
            color = 0xFF00FF66.toInt()
            textAlign = Paint.Align.CENTER
        }
    }

    // Non-snapshot holder mutated from the draw block (writing snapshot
    // state during draw is disallowed, plain remembered holders are fine).
    val lastDraw = remember { longArrayOf(0L) }
    val previewTextArgb = previewText.toArgb()
    val previewFillArgb = previewFill.toArgb()
    // resize() is a side effect: keep it out of the composable body so a
    // size/density/font-size change resizes once per commit, not per compose.
    SideEffect {
        if (sw > 0 && sh > 0 && (sw != lastSurface[0] || sh != lastSurface[1])) {
            lastSurface[0] = sw
            lastSurface[1] = sh
            lastFontSizeMul[0] = rain.fontSizeMul
            renderer.resize(sw, sh, rain)
        } else if (lastFontSizeMul[0] >= 0f && rain.fontSizeMul != lastFontSizeMul[0]) {
            lastFontSizeMul[0] = rain.fontSizeMul
            renderer.setFontSize(rain)
        }
    }

    // Frame driver: bump tick every frameDelayMs while animating. Keyed on
    // the delay too so an FPS-slider change takes effect on the next frame
    // (the legacy handler re-read the delay each post; restarting the loop
    // resets lastDraw, i.e. the next dt is one nominal frame — a sub-frame
    // difference that self-corrects via the wall-clock clamp below).
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(animating, rain.frameDelayMs) {
        if (!animating) return@LaunchedEffect
        lastDraw[0] = 0L
        while (true) {
            kotlinx.coroutines.delay(rain.frameDelayMs.toLong())
            tick++
        }
    }

    Canvas(modifier = modifier.fillMaxWidth().onSizeChanged { viewSize = it }) {
        if (sw <= 0 || sh <= 0) return@Canvas
        @Suppress("UNUSED_EXPRESSION")
        tick // read in the draw scope: each bump invalidates the draw pass only
        val vw = size.width
        val vh = size.height
        val (rw, rh) = if (vw / vh > aspect) {
            Pair(vh * aspect, vh)
        } else {
            Pair(vw, vw / aspect)
        }
        val left = (vw - rw) / 2f
        val top = (vh - rh) / 2f
        drawIntoCanvas { nv ->
            val c = nv.nativeCanvas
            c.drawRect(left, top, left + rw, top + rh, screen)
            val now = SystemClock.uptimeMillis()
            val dt = if (lastDraw[0] == 0L) rain.frameDelayMs / 1000f
                    else minOf(0.1f, (now - lastDraw[0]) / 1000f)
            lastDraw[0] = now
            val pScale = rw / sw
            val save = c.save()
            c.translate(left, top)
            c.scale(pScale, pScale)
            renderer.draw(c, dt, rain)
            c.restoreToCount(save)

            if (lines.isEmpty()) return@drawIntoCanvas
            lineP.color = previewTextArgb
            box.color = previewTextArgb
            boxFill.color = previewFillArgb
            val textSize = HudLayout.hudTextSize(density, rain.fontSizeMul, scale)
            meas.textSize = textSize
            var panelW = 0f
            for (s in lines) panelW = maxOf(panelW, meas.measureText(s))
            // Same placement rule as the wallpaper engine, computed in
            // virtual-screen pixels and mapped through the fit transform.
            val p = HudLayout.place(sw.toFloat(), sh.toFloat(), panelW, lines.size, textSize, px, py)
            val boxLeft = left + p.panelLeft * pScale
            val boxTop = top + p.panelTop * pScale
            val boxRight = left + (p.panelLeft + p.panelWidth) * pScale
            val boxBottom = top + (p.panelTop + p.panelHeight) * pScale
            c.drawRect(boxLeft, boxTop, boxRight, boxBottom, boxFill)
            c.drawRect(boxLeft, boxTop, boxRight, boxBottom, box)

            lineP.textSize = textSize * pScale
            val plh = p.lineHeight * pScale
            val bcx = left + p.centerX * pScale
            val baseline = top + p.firstBaseline * pScale
            for (i in lines.indices) c.drawText(lines[i], bcx, baseline + i * plh, lineP)
        }
    }
}
