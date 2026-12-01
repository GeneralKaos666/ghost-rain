// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import android.content.Context
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.provider.Settings
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * True when the user disabled system animations (animator duration scale 0):
 * press-feedback springs keep their state indication but skip the scale.
 */
internal fun animationsReduced(context: Context): Boolean {
    return try {
        Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE, 1f
        ) == 0f
    } catch (_: Exception) {
        false
    }
}

/**
 * Pure-Compose hue picker: a [Canvas] with an 18dp HSV gradient bar (seven
 * stops, red at both ends), a gray hairline border, a 10dp white thumb with a
 * dark outline, and an inner dot showing the selected color.
 *
 * Pressing or dragging anywhere on the bar selects a hue degree (0-360) from
 * the x position with the legacy mapping
 * `(360 * (x - barL) / (barR - barL)).roundToInt().coerceIn(0, 360)` and
 * reports it via [onHue]; the caller persists `rainHue` and refreshes the
 * preview (single write path — this composable holds no prefs reference).
 * Drawing goes through `nativeCanvas` with `android.graphics.Paint`, so the
 * bar/thumb rasterize exactly like the legacy view.
 */
@Composable
fun HueBar(
        hue: Int,
        onHue: (Int) -> Unit,
        modifier: Modifier = Modifier
) {
    val density = LocalContext.current.resources.displayMetrics.density
    fun dpPx(d: Float): Int = (d * density).roundToInt()
    val coerced = hue.coerceIn(0, 360)
    val context = LocalContext.current
    // Constant gradient stops (same seven hues the legacy view used): hoisted
    // so thumb-swell animation frames don't allocate per draw. The shader
    // itself depends on width, so it is rebuilt only when the width changes
    // (plain holders, not state — writing state during draw is disallowed).
    val gradientColors = remember {
        IntArray(7) { i -> Color.HSVToColor(255, floatArrayOf(i * 60f, 1f, 1f)) }
    }
    val gradientStops = remember {
        floatArrayOf(0f, 1f / 6f, 2f / 6f, 3f / 6f, 4f / 6f, 5f / 6f, 1f)
    }
    val shaderCache = remember { arrayOfNulls<Shader>(1) }
    val shaderWidth = remember { floatArrayOf(-1f) }
    val dotPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }

    val thumbR = dpPx(10f)
    val edge = dpPx(3f)
    val barH = dpPx(18f)
    val corner = dpPx(4f).toFloat()
    val barPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG)
    }
    val borderColor = MaterialTheme.colorScheme.outline
    val thumbFillColor = MaterialTheme.colorScheme.surface
    val thumbStrokeColor = MaterialTheme.colorScheme.onSurface
    val borderPaint = remember(borderColor, density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = borderColor.toArgb()
            strokeWidth = dpPx(0.5f).toFloat()
        }
    }
    val thumbFill = remember(thumbFillColor, density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = thumbFillColor.toArgb() }
    }
    val thumbStroke = remember(thumbStrokeColor, density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = thumbStrokeColor.toArgb()
            style = Paint.Style.STROKE
            strokeWidth = dpPx(1.5f).toFloat()
        }
    }

    // View width in px for the touch mapping (same value the draw block sees
    // as size.width once laid out).
    var widthPx by remember { mutableFloatStateOf(0f) }
    // Latest values for the drag closure: pointerInput is keyed on widthPx,
    // so without these the mid-drag emitHue would use a stale hue/callback.
    val latestCoerced by rememberUpdatedState(coerced)
    val latestOnHue by rememberUpdatedState(onHue)
    // Expressive press feedback: the thumb swells on touch and settles back
    // on a spring, matching the M3 slider treatment in SettingsScreen.
    var pressed by remember { mutableStateOf(false) }
    // Reduced motion: keep the hue update (state indication), skip the swell.
    val reduceMotion = remember(context) { animationsReduced(context) }
    val pickerDescription = stringResource(R.string.hue_picker_description, coerced)
    val thumbScale by animateFloatAsState(
            if (pressed && !reduceMotion) 1.35f else 1f,
            spring(stiffness = Spring.StiffnessMedium),
            label = "hueThumb"
    )
    fun emitHue(x: Float) {
        if (widthPx <= 0f) return
        val barL = (thumbR + edge).toFloat()
        val barR = widthPx - thumbR - edge
        if (barR <= barL) return
        val newHue = (360 * (x.coerceIn(barL, barR) - barL) / (barR - barL))
                .roundToInt().coerceIn(0, 360)
        if (newHue != latestCoerced) latestOnHue(newHue)
    }

    Canvas(
            modifier = modifier.fillMaxWidth().height(48.dp)
                    .onSizeChanged { widthPx = it.width.toFloat() }
                    .semantics {
                        contentDescription = pickerDescription
                        progressBarRangeInfo = ProgressBarRangeInfo(
                                current = coerced.toFloat(),
                                range = 0f..360f
                        )
                        setProgress { target ->
                            latestOnHue(target.roundToInt().coerceIn(0, 360))
                            true
                        }
                    }
                    .pointerInput(widthPx) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            pressed = true
                            try {
                                emitHue(down.position.x)
                                do {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull() ?: break
                                    emitHue(change.position.x)
                                    change.consume()
                                    if (!event.changes.any { it.pressed }) break
                                } while (true)
                            } finally {
                                pressed = false
                            }
                        }
                    }
    ) {
        val w = size.width
        val h = size.height
        val barL = (thumbR + edge).toFloat()
        val barR = w - thumbR - edge
        val barTop = (h - barH) / 2f
        val cy = barTop + barH / 2f
        val thumbCX = barL + (barR - barL) * (coerced / 360f)
        val thumbPx = thumbR * thumbScale
        drawIntoCanvas { nv ->
            val c = nv.nativeCanvas
            if (shaderWidth[0] != w) {
                shaderWidth[0] = w
                shaderCache[0] = LinearGradient(
                        0f, 0f, w, 0f, gradientColors, gradientStops, Shader.TileMode.CLAMP
                )
            }
            barPaint.shader = shaderCache[0]
            c.drawRoundRect(barL, barTop, barR, barTop + barH, corner, corner, barPaint)
            c.drawRoundRect(barL, barTop, barR, barTop + barH, corner, corner, borderPaint)

            c.drawCircle(thumbCX, cy, thumbPx, thumbFill)
            c.drawCircle(thumbCX, cy, thumbPx, thumbStroke)

            dotPaint.color = Color.HSVToColor(255, floatArrayOf(coerced.toFloat(), 1f, 1f))
            c.drawCircle(thumbCX, cy, thumbPx * 0.45f, dotPaint)
        }
    }
}
