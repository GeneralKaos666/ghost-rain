// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Featured presets shown inline; the 24 month presets sit behind disclosure. */
private val FEATURED_PRESETS = listOf(
        XmbPrefs.ORIGINAL_PRESET,
        "08_night",
        "09_night",
        "12_day"
)

/**
 * XMB screen: live preview, visual preset chooser with accent swatches, tint
 * pad for Original, wave speed, and curated Wave/Particles sliders. Prefs are
 * plain snapshot reads; the tick keys them so a write defeats strong skipping
 * and the slider values follow drags.
 */
@Composable
internal fun XmbSection(
        animating: Boolean,
        snapshotVersion: Int,
        snacks: SnackbarHostState,
        resetRequested: Boolean,
        onResetRequestHandled: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val supported = remember(snapshotVersion) { XmbPrefs.readSupported() }
    val preset = remember(snapshotVersion) { XmbPrefs.readPreset() }
    val speed = remember(snapshotVersion) { XmbPrefs.readSpeed() }
    var showReset by remember { mutableStateOf(false) }
    val resetDoneText = stringResource(R.string.xmb_reset_done)
    val undoText = stringResource(R.string.action_undo)

    LaunchedEffect(resetRequested) {
        if (resetRequested) {
            showReset = true
            onResetRequestHandled()
        }
    }

    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        PreviewSection {
            XmbPreview(
                    animating = animating,
                    snapshotVersion = snapshotVersion,
                    modifier = Modifier.fillMaxSize()
            )
        }
        Column(modifier = Modifier.padding(horizontal = 8.dp)) {
            if (!supported) {
                Text(
                        stringResource(R.string.xmb_unsupported),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            SectionHeading(stringResource(R.string.xmb_preset_heading))
            Text(
                    stringResource(R.string.xmb_preset_current, xmbPresetDisplayName(preset)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            PresetChooser(
                    current = preset,
                    onPick = { XmbPrefs.writePreset(it) }
            )

            Spacer(modifier = Modifier.height(16.dp))
            if (preset == XmbPrefs.ORIGINAL_PRESET) {
                val red = XmbPrefs.readParam(XmbPrefs.params.first { it.key == "colorR" })
                val green = XmbPrefs.readParam(XmbPrefs.params.first { it.key == "colorG" })
                val blue = XmbPrefs.readParam(XmbPrefs.params.first { it.key == "colorB" })
                XmbTintPicker(
                        red = red.toInt(),
                        green = green.toInt(),
                        blue = blue.toInt(),
                        onColor = { r, g, b -> XmbPrefs.writeColor(r, g, b) }
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            SectionHeading(stringResource(R.string.xmb_group_wave))
            HudSlider(
                    label = stringResource(R.string.xmb_speed),
                    value = speed,
                    min = XmbPrefs.MIN_SPEED,
                    max = XmbPrefs.MAX_SPEED,
                    suffix = "%",
                    onValue = { XmbPrefs.writeSpeed(it) }
            )
            for (param in XmbPrefs.curatedParams.filter { it.group == XmbGroup.WAVE }) {
                XmbParamRow(param, snapshotVersion)
            }

            Spacer(modifier = Modifier.height(16.dp))
            SectionHeading(stringResource(R.string.xmb_group_particles))
            for (param in XmbPrefs.curatedParams.filter { it.group == XmbGroup.PARTICLES }) {
                XmbParamRow(param, snapshotVersion)
            }
        }
    }

    if (showReset) {
        AlertDialog(
                onDismissRequest = { showReset = false },
                title = { Text(stringResource(R.string.xmb_reset_dialog_title)) },
                text = { Text(stringResource(R.string.xmb_reset_dialog_text)) },
                confirmButton = {
                    TextButton(
                            onClick = {
                                val prev = XmbPrefs.snapshotEntries()
                                XmbPrefs.resetAll()
                                showReset = false
                                scope.launch {
                                    if (snacks.showSnackbar(
                                            resetDoneText,
                                            undoText
                                    ) == SnackbarResult.ActionPerformed) {
                                        MatrixDataStore.putAll(prev)
                                    }
                                }
                            },
                            colors = ButtonDefaults.textButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                            )
                    ) { Text(stringResource(R.string.action_reset)) }
                },
                dismissButton = {
                    TextButton(onClick = { showReset = false }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
        )
    }
}

/** Readable display name for a whitelisted XMB preset id. */
@Composable
internal fun xmbPresetDisplayName(id: String): String {
    val canonical = XmbPrefs.preset(id)
    return when (canonical) {
        XmbPrefs.ORIGINAL_PRESET -> stringResource(R.string.xmb_preset_original)
        "08_night" -> stringResource(R.string.xmb_preset_ocean_night)
        "09_night" -> stringResource(R.string.xmb_preset_violet_night)
        "12_day" -> stringResource(R.string.xmb_preset_sunset_day)
        else -> {
            val month = canonical.substringBefore('_').toIntOrNull()?.coerceIn(1, 12) ?: 1
            val monthName = stringResource(monthNameRes(month))
            if (canonical.endsWith("_night")) {
                stringResource(R.string.xmb_preset_night, monthName)
            } else {
                stringResource(R.string.xmb_preset_day, monthName)
            }
        }
    }
}

/** Accent swatch for a preset; Original follows the live RGB tint. */
@Composable
private fun presetSwatchColor(id: String): Color {
    val accent = XmbPrefs.presetAccent(id)
    if (accent != null) return Color(0xFF000000.toInt() or accent)
    val (red, green, blue) = XmbPrefs.readColor()
    return Color(red / 255f, green / 255f, blue / 255f)
}

/**
 * Inline visual chooser: featured presets with full names and swatches, then a
 * secondary disclosure for the 24 month presets grouped Day/Night as compact
 * swatch chips. The live preview above stays visible while picking.
 */
@Composable
private fun PresetChooser(current: String, onPick: (String) -> Unit) {
    var monthsOpen by rememberSaveable { mutableStateOf(false) }
    for (id in FEATURED_PRESETS) {
        PickerRow(
                label = xmbPresetDisplayName(id),
                selected = current == id,
                onClick = { onPick(id) },
                supporting = if (id == XmbPrefs.ORIGINAL_PRESET) {
                    stringResource(R.string.xmb_preset_original_supporting)
                } else null,
                swatchColor = presetSwatchColor(id)
        )
    }
    TextButton(onClick = { monthsOpen = !monthsOpen }) {
        Text(
                stringResource(
                        if (monthsOpen) R.string.xmb_preset_hide_months
                        else R.string.xmb_preset_show_months
                )
        )
    }
    if (monthsOpen) {
        MonthPresetRow(
                label = stringResource(R.string.xmb_group_day),
                night = false,
                current = current,
                onPick = onPick
        )
        MonthPresetRow(
                label = stringResource(R.string.xmb_group_night),
                night = true,
                current = current,
                onPick = onPick
        )
    }
}

/** One horizontally scrolling row of month swatch chips (Day or Night). */
@Composable
private fun MonthPresetRow(
        label: String,
        night: Boolean,
        current: String,
        onPick: (String) -> Unit
) {
    Text(
            label,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
    )
    Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        for (month in 1..12) {
            val id = XmbPrefs.presetId(month, night)
            MonthPresetChip(
                    label = stringResource(monthShortRes(month)),
                    description = xmbPresetDisplayName(id),
                    selected = id == current,
                    color = presetSwatchColor(id),
                    onClick = { onPick(id) }
            )
        }
    }
}

/** Compact month preset target: accent swatch over short month label. */
@Composable
private fun MonthPresetChip(
        label: String,
        description: String,
        selected: Boolean,
        color: Color,
        onClick: () -> Unit
) {
    Column(
            modifier = Modifier
                    .widthIn(min = 56.dp)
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
                    .semantics { contentDescription = description }
                    .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
                modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(color)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

/** One curated parameter as a float slider bound to its pref. */
@Composable
private fun XmbParamRow(param: XmbParam, snapshotVersion: Int) {
    val value = remember(snapshotVersion) { XmbPrefs.readParam(param) }
    XmbFloatSlider(
            label = stringResource(param.labelRes),
            value = value,
            min = param.min,
            max = param.max,
            step = param.step,
            decimals = param.decimals,
            onValue = { XmbPrefs.writeParam(param, it) }
    )
}

@StringRes
private fun monthNameRes(month: Int): Int = when (month) {
    1 -> R.string.xmb_month_january
    2 -> R.string.xmb_month_february
    3 -> R.string.xmb_month_march
    4 -> R.string.xmb_month_april
    5 -> R.string.xmb_month_may
    6 -> R.string.xmb_month_june
    7 -> R.string.xmb_month_july
    8 -> R.string.xmb_month_august
    9 -> R.string.xmb_month_september
    10 -> R.string.xmb_month_october
    11 -> R.string.xmb_month_november
    else -> R.string.xmb_month_december
}

@StringRes
private fun monthShortRes(month: Int): Int = when (month) {
    1 -> R.string.xmb_month_short_jan
    2 -> R.string.xmb_month_short_feb
    3 -> R.string.xmb_month_short_mar
    4 -> R.string.xmb_month_short_apr
    5 -> R.string.xmb_month_short_may
    6 -> R.string.xmb_month_short_jun
    7 -> R.string.xmb_month_short_jul
    8 -> R.string.xmb_month_short_aug
    9 -> R.string.xmb_month_short_sep
    10 -> R.string.xmb_month_short_oct
    11 -> R.string.xmb_month_short_nov
    else -> R.string.xmb_month_short_dec
}
