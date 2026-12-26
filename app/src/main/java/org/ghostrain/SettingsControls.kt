// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ButtonGroupScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.roundToInt

/** Consistent in-page section heading (Title Small, primary role). */
@Composable
internal fun SectionHeading(text: String, modifier: Modifier = Modifier) {
    Text(
            text,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = modifier.padding(bottom = 4.dp)
    )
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
                Text(
                        supporting,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

/**
 * One row in a single-select picker dialog: radio state, optional color
 * swatch, 48dp target, and a container tint on the selected row. Shared by
 * the saved-layouts dialog and the XMB preset chooser.
 */
@Composable
internal fun PickerRow(
        label: String,
        selected: Boolean,
        onClick: () -> Unit,
        supporting: String? = null,
        swatchColor: Color? = null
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
        if (swatchColor != null) {
            Box(
                    modifier = Modifier
                            .padding(start = 4.dp)
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(swatchColor)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
            )
        }
        Column(
                modifier = Modifier.padding(start = if (swatchColor != null) 8.dp else 4.dp)
        ) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (supporting != null) {
                Text(
                        supporting,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Shared numeric-entry dialog for precision sliders: shows the valid range and
 * keeps Save disabled until the input parses inside that range.
 */
@Composable
private fun EditValueDialog(
        title: String,
        initialText: String,
        rangeText: String,
        errorText: String,
        keyboardType: KeyboardType,
        isValid: (String) -> Boolean,
        onDismiss: () -> Unit,
        onSave: (String) -> Unit
) {
    var text by remember { mutableStateOf(initialText) }
    val cleaned = text.trim()
    val valid = isValid(cleaned)
    AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(title) },
            text = {
                OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { Text(stringResource(R.string.edit_value_label)) },
                        singleLine = true,
                        isError = !valid,
                        supportingText = {
                            Text(if (valid) rangeText else errorText)
                        },
                        keyboardOptions = KeyboardOptions(
                                keyboardType = keyboardType,
                                imeAction = ImeAction.Done
                        ),
                        modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                        onClick = { onSave(cleaned) },
                        enabled = valid
                ) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
    )
}

/**
 * Expressive integer slider row backed by an int pref. While pressed, the
 * label pops on a spring. Bounds stay visible and the Edit action opens a
 * numeric entry dialog for exact values.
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
    var editing by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val reduceMotion = remember(context) { animationsReduced(context) }
    val state = rememberSliderState(
            value = value.toFloat(),
            steps = (max - min - 1).coerceAtLeast(0),
            trackRange = min.toFloat()..max.toFloat()
    )
    LaunchedEffect(value) { state.value = value.toFloat() }
    val labelScale by animateFloatAsState(
            targetValue = if (pressed && !reduceMotion) 1.12f else 1f,
            animationSpec = spring(stiffness = Spring.StiffnessMedium),
            label = "sliderLabel"
    )
    val display = "$value$suffix"
    val minText = "$min$suffix"
    val maxText = "$max$suffix"
    val rangeText = stringResource(R.string.edit_value_range, minText, maxText)
    val errorText = stringResource(R.string.edit_value_invalid, minText, maxText)
    val editDescription = stringResource(R.string.edit_value_description, label, display)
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
        Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                    "$label: $display",
                    modifier = Modifier.weight(1f).graphicsLayer(
                            scaleX = labelScale,
                            scaleY = labelScale,
                            transformOrigin = TransformOrigin(0f, 0.5f)
                    )
            )
            TextButton(
                    onClick = { editing = true },
                    modifier = Modifier.semantics { contentDescription = editDescription }
            ) { Text(stringResource(R.string.action_edit)) }
        }
        Slider(
                state = state,
                onValueChange = { onValue(it.roundToInt()) },
                modifier = Modifier.fillMaxWidth().semantics {
                    contentDescription = label
                    stateDescription = display
                }
        )
        Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                    minText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                    maxText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    if (editing) {
        EditValueDialog(
                title = stringResource(R.string.edit_value_title, label),
                initialText = value.toString(),
                rangeText = rangeText,
                errorText = errorText,
                keyboardType = KeyboardType.Number,
                isValid = { raw -> raw.toIntOrNull()?.let { it in min..max } == true },
                onDismiss = { editing = false },
                onSave = { raw ->
                    val parsed = raw.toIntOrNull()
                    if (parsed != null && parsed in min..max) {
                        editing = false
                        onValue(parsed)
                    }
                }
        )
    }
}

/**
 * Float slider row snapped to a fixed step and shown with fixed decimals. Used
 * by the XMB parameter rows, whose ranges are fractional. Bounds stay visible
 * and Edit opens exact numeric entry for the small steps.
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
    var editing by remember { mutableStateOf(false) }
    val shown = value.coerceIn(min, max)
    val steps = (((max - min) / step).roundToInt() - 1).coerceAtLeast(0)
    val state = rememberSliderState(value = shown, steps = steps, trackRange = min..max)
    LaunchedEffect(shown) { state.value = shown }
    val display = formatXmbValue(shown, decimals)
    val minText = formatXmbValue(min, decimals)
    val maxText = formatXmbValue(max, decimals)
    val rangeText = stringResource(R.string.edit_value_range, minText, maxText)
    val errorText = stringResource(R.string.edit_value_invalid, minText, maxText)
    val editDescription = stringResource(R.string.edit_value_description, label, display)
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
        ) {
            Text("$label: $display", modifier = Modifier.weight(1f))
            TextButton(
                    onClick = { editing = true },
                    modifier = Modifier.semantics { contentDescription = editDescription }
            ) { Text(stringResource(R.string.action_edit)) }
        }
        Slider(
                state = state,
                onValueChange = { raw ->
                    val snapped = ((raw - min) / step).roundToInt() * step + min
                    onValue(snapped.coerceIn(min, max))
                },
                modifier = Modifier.fillMaxWidth().semantics {
                    contentDescription = label
                    stateDescription = display
                }
        )
        Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                    minText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                    maxText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    if (editing) {
        val parse: (String) -> Float? = { raw ->
            raw.replace(',', '.').toFloatOrNull()?.takeIf { it.isFinite() && it in min..max }
        }
        EditValueDialog(
                title = stringResource(R.string.edit_value_title, label),
                initialText = formatXmbValue(shown, decimals),
                rangeText = rangeText,
                errorText = errorText,
                keyboardType = KeyboardType.Decimal,
                isValid = { raw -> parse(raw) != null },
                onDismiss = { editing = false },
                onSave = { raw ->
                    val parsed = parse(raw)
                    if (parsed != null) {
                        editing = false
                        onValue(parsed)
                    }
                }
        )
    }
}

private fun formatXmbValue(value: Float, decimals: Int): String =
        String.format(Locale.US, "%.${decimals}f", value)
