// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import java.util.Locale
import kotlin.math.roundToInt

/** Static detail header: title plus optional Reset action. */
@Composable
internal fun DetailHeader(
        title: String,
        resetDescription: String? = null,
        onReset: (() -> Unit)? = null
) {
    Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
        )
        if (onReset != null) {
            val resetContentDescription = resetDescription
                    ?: stringResource(R.string.reset_description, title)
            TextButton(
                    onClick = onReset,
                    modifier = Modifier.semantics { contentDescription = resetContentDescription }
            ) { Text(stringResource(R.string.action_reset)) }
        }
    }
}

/**
 * Expressive integer slider row backed by an int pref. While pressed, the
 * label pops on a spring (expressive press feedback using only stable APIs —
 * the value-based `Slider` thumb/track slots are experimental-or-deprecated
 * in material3 1.4.0 and their opt-in is internal). The label tracks the live
 * value every recomposition, so it follows drags (the host recomposes on any
 * pref write).
 */
@Composable
internal fun HudSlider(
        label: String,
        value: Int,
        min: Int,
        max: Int,
        suffix: String,
        onValue: (Int) -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    // Reduced motion: keep the live value label, skip the pop scale.
    val context = LocalContext.current
    val reduceMotion = remember(context) { animationsReduced(context) }
    val state = rememberSliderState(
            value = value.toFloat(),
            steps = (max - min - 1).coerceAtLeast(0),
            trackRange = min.toFloat()..max.toFloat()
    )
    // The slider state is the drag source of truth; mirror external pref
    // changes (reset, preset, layout restore) back into it.
    LaunchedEffect(value) { state.value = value.toFloat() }
    val labelScale by animateFloatAsState(
            targetValue = if (pressed && !reduceMotion) 1.12f else 1f,
            animationSpec = spring(stiffness = Spring.StiffnessMedium),
            label = "sliderLabel"
    )
    Column(
            modifier = Modifier.fillMaxWidth()
                    .pointerInput(Unit) {
                        // Observe only (never consume): the Slider keeps full
                        // gesture ownership; this just drives the label pop.
                        awaitEachGesture {
                            awaitFirstDown()
                            pressed = true
                            try {
                                do {
                                    val event = awaitPointerEvent()
                                    if (!event.changes.any { it.pressed }) break
                                } while (true)
                            } finally {
                                pressed = false
                            }
                        }
                    }
    ) {
        Text(
                "$label: $value$suffix",
                modifier = Modifier.graphicsLayer(
                        scaleX = labelScale,
                        scaleY = labelScale,
                        transformOrigin = TransformOrigin(0f, 0.5f)
                )
        )
        Slider(
                state = state,
                onValueChange = { onValue(it.roundToInt()) },
                modifier = Modifier.fillMaxWidth()
                        .semantics { contentDescription = label }
        )
    }
}

/**
 * Float slider row snapped to a fixed step and shown with fixed decimals. Used
 * by the XMB parameter rows, whose ranges are fractional.
 */
@Composable
internal fun XmbFloatSlider(
        label: String,
        value: Float,
        min: Float,
        max: Float,
        step: Float,
        decimals: Int,
        onValue: (Float) -> Unit
) {
    val shown = value.coerceIn(min, max)
    val state = rememberSliderState(value = shown, trackRange = min..max)
    LaunchedEffect(shown) { state.value = shown }
    Column(modifier = Modifier.fillMaxWidth()) {
        Text("$label: ${formatXmbValue(shown, decimals)}")
        Slider(
                state = state,
                onValueChange = { raw ->
                    val snapped = ((raw - min) / step).roundToInt() * step + min
                    onValue(snapped.coerceIn(min, max))
                },
                modifier = Modifier.fillMaxWidth()
                        .semantics { contentDescription = label }
        )
    }
}

private fun formatXmbValue(value: Float, decimals: Int): String =
        String.format(Locale.US, "%.${decimals}f", value)
