// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Combined hue/brightness pad plus a saturation slider for the RGB tint of the
 * original preset. X selects hue, Y selects value (bright, 1, at the top), and
 * the slider selects saturation. Every change writes all three channels as one
 * pref batch, so the preview never dips through a partial color.
 */
@Composable
internal fun XmbTintPicker(red: Int, green: Int, blue: Int, onColor: (Int, Int, Int) -> Unit) {
    var hsv by remember { mutableStateOf(rgbToHsv(red, green, blue)) }
    var lastWritten by remember { mutableStateOf(Triple(red, green, blue)) }
    // External writes (reset, restore) arrive as new RGB; follow them unless
    // they are the echo of the color this pad just emitted.
    LaunchedEffect(red, green, blue) {
        val current = Triple(red, green, blue)
        if (current != lastWritten) {
            hsv = rgbToHsv(red, green, blue)
            lastWritten = current
        }
    }
    // Pointer handlers outlive the composition that installed them, so they
    // read the newest hsv and callback instead of those of the first frame.
    val latestHsv by rememberUpdatedState(hsv)
    val latestEmit by rememberUpdatedState<(XmbHsv) -> Unit> { next ->
        hsv = next
        val rgb = hsvToRgb(next)
        lastWritten = rgb
        onColor(rgb.first, rgb.second, rgb.third)
    }
    val swatchDescription = stringResource(R.string.xmb_tint_swatch)
    val padDescription = stringResource(R.string.xmb_tint_pad)
    val swatchState =
            stringResource(R.string.xmb_tint_swatch_value, red, green, blue)
    val padState = stringResource(
            R.string.xmb_tint_state,
            hsv.hue.roundToInt(),
            (hsv.value * 100f).roundToInt()
    )
    // Screen-reader actions run outside composition, so they read the newest
    // hsv through latestHsv and never a stale frame.
    val padActions = listOf(
            CustomAccessibilityAction(stringResource(R.string.xmb_tint_hue_up)) {
                latestEmit(latestHsv.copy(hue = (latestHsv.hue + 10f).coerceIn(0f, 360f)))
                true
            },
            CustomAccessibilityAction(stringResource(R.string.xmb_tint_hue_down)) {
                latestEmit(latestHsv.copy(hue = (latestHsv.hue - 10f).coerceIn(0f, 360f)))
                true
            },
            CustomAccessibilityAction(stringResource(R.string.xmb_tint_brightness_up)) {
                latestEmit(latestHsv.copy(value = (latestHsv.value + 0.05f).coerceIn(0f, 1f)))
                true
            },
            CustomAccessibilityAction(stringResource(R.string.xmb_tint_brightness_down)) {
                latestEmit(latestHsv.copy(value = (latestHsv.value - 0.05f).coerceIn(0f, 1f)))
                true
            }
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        // Hoisted: theme reads are composable-only, the Canvas draw scope is not.
        val thumbFillColor = MaterialTheme.colorScheme.surface
        val thumbOutlineColor = MaterialTheme.colorScheme.onSurface
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                    stringResource(R.string.xmb_tint_heading),
                    modifier = Modifier.weight(1f)
            )
            Box(
                    modifier = Modifier.size(32.dp)
                            .clip(CircleShape)
                            .background(Color(red, green, blue))
                            .semantics {
                                contentDescription = swatchDescription
                                stateDescription = swatchState
                            }
            )
        }
        var padSize by remember { mutableStateOf(IntSize.Zero) }
        // Shared by the drag and tap handlers so both pick the same hue/value.
        val emitAt = { x: Float, y: Float ->
            if (padSize.width > 0 && padSize.height > 0) {
                val hue = (x / padSize.width * 360f).coerceIn(0f, 360f)
                val value = (1f - y / padSize.height).coerceIn(0f, 1f)
                latestEmit(latestHsv.copy(hue = hue, value = value))
            }
        }
        Canvas(
                modifier = Modifier.fillMaxWidth()
                        .height(160.dp)
                        .onSizeChanged { padSize = it }
                        .semantics {
                            contentDescription = padDescription
                            stateDescription = padState
                            customActions = padActions
                        }
                        .pointerInput(padSize) {
                            if (padSize.width <= 0 || padSize.height <= 0) {
                                return@pointerInput
                            }
                            detectDragGestures(
                                    onDragStart = { emitAt(it.x, it.y) },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        emitAt(change.position.x, change.position.y)
                                    }
                            )
                        }
                        .pointerInput(padSize) {
                            if (padSize.width <= 0 || padSize.height <= 0) {
                                return@pointerInput
                            }
                            detectTapGestures { offset -> emitAt(offset.x, offset.y) }
                        }
        ) {
            val saturation = hsv.saturation
            val stops = Array(7) { i ->
                val hue = i * 60f
                val rgb = hsvToRgb(XmbHsv(hue, saturation, 1f))
                hue / 360f to Color(rgb.first, rgb.second, rgb.third)
            }
            drawRect(brush = Brush.horizontalGradient(*stops))
            drawRect(
                    brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black))
            )
            val thumbRadius = 8.dp.toPx()
            val outline = 2.dp.toPx()
            val thumbX = (hsv.hue / 360f * size.width)
                    .coerceIn(thumbRadius + outline, size.width - thumbRadius - outline)
            val thumbY = ((1f - hsv.value) * size.height)
                    .coerceIn(thumbRadius + outline, size.height - thumbRadius - outline)
            val center = Offset(thumbX, thumbY)
            drawCircle(thumbOutlineColor, radius = thumbRadius + outline, center = center)
            drawCircle(thumbFillColor, radius = thumbRadius, center = center)
        }
        Spacer(modifier = Modifier.height(8.dp))
        XmbFloatSlider(
                label = stringResource(R.string.xmb_tint_saturation),
                value = hsv.saturation,
                min = 0f,
                max = 1f,
                step = 0.01f,
                decimals = 2,
                onValue = { latestEmit(hsv.copy(saturation = it)) }
        )
    }
}
