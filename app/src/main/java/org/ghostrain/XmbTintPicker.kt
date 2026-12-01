// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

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

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                    stringResource(R.string.xmb_tint_heading),
                    modifier = Modifier.weight(1f)
            )
            Box(
                    modifier = Modifier.size(32.dp)
                            .clip(CircleShape)
                            .background(Color(red, green, blue))
                            .semantics { contentDescription = swatchDescription }
            )
        }
        var padSize by remember { mutableStateOf(IntSize.Zero) }
        Canvas(
                modifier = Modifier.fillMaxWidth()
                        .height(160.dp)
                        .onSizeChanged { padSize = it }
                        .semantics { contentDescription = padDescription }
                        .pointerInput(padSize) {
                            if (padSize.width <= 0 || padSize.height <= 0) {
                                return@pointerInput
                            }
                            fun emit(x: Float, y: Float) {
                                val hue = (x / padSize.width * 360f).coerceIn(0f, 360f)
                                val value = (1f - y / padSize.height).coerceIn(0f, 1f)
                                latestEmit(latestHsv.copy(hue = hue, value = value))
                            }
                            detectDragGestures(
                                    onDragStart = { emit(it.x, it.y) },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        emit(change.position.x, change.position.y)
                                    }
                            )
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
            drawCircle(Color.Black, radius = thumbRadius + outline, center = center)
            drawCircle(Color.White, radius = thumbRadius, center = center)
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
