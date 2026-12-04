// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ButtonGroupScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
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
 * Full-width expressive action row: children are `ButtonGroupScope.clickableItem`
 * or `toggleableItem` entries. Items overflow into a menu instead of clipping
 * when the window is too narrow.
 */
@Composable
internal fun ActionGroup(
        modifier: Modifier = Modifier,
        content: ButtonGroupScope.() -> Unit
) {
    ButtonGroup(
            overflowIndicator = { ButtonGroupDefaults.OverflowIndicator(it) },
            modifier = modifier.fillMaxWidth(),
            content = content
    )
}

/**
 * One switch row shared by every screen: label, optional supporting text, and
 * an expressive [Switch] with a 48dp minimum touch target. The whole row
 * toggles, so the label is not a dead tap target.
 */
@Composable
internal fun SwitchRow(
        label: String,
        checked: Boolean,
        onCheckedChange: (Boolean) -> Unit,
        supporting: String? = null
) {
    Row(
            modifier = Modifier.fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(
                            value = checked,
                            onValueChange = onCheckedChange,
                            role = Role.Switch
                    )
                    .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (supporting != null) {
                Text(supporting, style = MaterialTheme.typography.bodySmall)
            }
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}


/**
 * One row in a single-select picker dialog: radio state, 48dp target, and a
 * container tint on the selected row. Shared by the saved-layouts dialog and
 * the XMB preset dialog so both pickers read the same.
 */
@Composable
internal fun PickerRow(
        label: String,
        selected: Boolean,
        onClick: () -> Unit,
        supporting: String? = null
) {
    Row(
            modifier = Modifier.fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .background(
                            if (selected) MaterialTheme.colorScheme.secondaryContainer
                            else Color.Transparent
                    )
                    .selectable(
                            selected = selected,
                            onClick = onClick,
                            role = Role.RadioButton
                    )
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(modifier = Modifier.padding(start = 4.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (supporting != null) {
                Text(supporting, style = MaterialTheme.typography.bodySmall)
            }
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
    // Snap steps let TalkBack announce discrete values instead of a continuous range.
    val steps = (((max - min) / step).roundToInt() - 1).coerceAtLeast(0)
    val state = rememberSliderState(value = shown, steps = steps, trackRange = min..max)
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
