// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp

/**
 * XMB screen: preset, speed, and curated parameter controls plus a collapsible
 * live preview. Prefs are plain snapshot reads; the tick keys them so a write
 * defeats strong skipping and the slider values follow drags.
 */
@Composable
internal fun XmbSection(animating: Boolean, snapshotVersion: Int) {
    val supported = remember(snapshotVersion) { XmbPrefs.readSupported() }
    val preset = remember(snapshotVersion) { XmbPrefs.readPreset() }
    val speed = remember(snapshotVersion) { XmbPrefs.readSpeed() }
    var previewOpen by remember { mutableStateOf(false) }
    var showReset by remember { mutableStateOf(false) }
    val previewState = stringResource(
            if (previewOpen) R.string.preview_state_shown else R.string.preview_state_hidden
    )

    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Column(modifier = Modifier.padding(horizontal = 8.dp)) {
            DetailHeader(
                    title = stringResource(R.string.title_xmb),
                    resetDescription = stringResource(R.string.xmb_reset_description),
                    onReset = { showReset = true }
            )
            Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                        stringResource(R.string.preview_heading),
                        modifier = Modifier.weight(1f)
                )
                TextButton(
                        onClick = { previewOpen = !previewOpen },
                        modifier = Modifier.semantics { stateDescription = previewState }
                ) {
                    Text(
                            stringResource(
                                    if (previewOpen) R.string.preview_hide
                                    else R.string.preview_show
                            )
                    )
                }
            }
            if (previewOpen) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    XmbPreview(
                            animating = animating,
                            snapshotVersion = snapshotVersion,
                            modifier = Modifier.fillMaxWidth().height(400.dp)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            if (!supported) {
                Text(stringResource(R.string.xmb_unsupported))
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(stringResource(R.string.xmb_group_background))
            PresetPicker(preset)
            Spacer(modifier = Modifier.height(8.dp))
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
            }
            HudSlider(
                    label = stringResource(R.string.xmb_speed),
                    value = speed,
                    min = XmbPrefs.MIN_SPEED,
                    max = XmbPrefs.MAX_SPEED,
                    suffix = "%",
                    onValue = { XmbPrefs.writeSpeed(it) }
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(stringResource(R.string.xmb_group_wave))
            for (param in XmbPrefs.curatedParams.filter { it.group == XmbGroup.WAVE }) {
                XmbParamRow(param, snapshotVersion)
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(stringResource(R.string.xmb_group_particles))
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
                                XmbPrefs.resetAll()
                                showReset = false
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

/** Preset id minus the day/night suffix, for the menu label. */
private fun presetMonth(id: String): String = id.substringBefore('_')

/** Full preset list (original plus every day/night month) in one picker dialog. */
@Composable
private fun PresetPicker(current: String) {
    var open by remember { mutableStateOf(false) }
    val originalLabel = stringResource(R.string.xmb_preset_original)
    val dayGroup = stringResource(R.string.xmb_group_day)
    val nightGroup = stringResource(R.string.xmb_group_night)
    val months = (1..12).toList()
    Box {
        Button(
                onClick = { open = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        ) {
            Text(
                    when {
                        current == XmbPrefs.ORIGINAL_PRESET -> originalLabel
                        current.endsWith("_day") ->
                            stringResource(R.string.xmb_preset_day, presetMonth(current))
                        current.endsWith("_night") ->
                            stringResource(R.string.xmb_preset_night, presetMonth(current))
                        else -> originalLabel
                    }
            )
        }
    }
    if (open) {
        AlertDialog(
                onDismissRequest = { open = false },
                title = { Text(stringResource(R.string.xmb_preset_title)) },
                text = {
                    Column(
                            modifier = Modifier
                                    .heightIn(max = 400.dp)
                                    .verticalScroll(rememberScrollState())
                    ) {
                        PickerRow(
                                label = originalLabel,
                                selected = current == XmbPrefs.ORIGINAL_PRESET,
                                onClick = {
                                    XmbPrefs.writePreset(XmbPrefs.ORIGINAL_PRESET)
                                    open = false
                                }
                        )
                        Text(
                                dayGroup,
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                        for (m in months) {
                            val id = XmbPrefs.presetId(m, night = false)
                            PickerRow(
                                    label = stringResource(R.string.xmb_preset_day, presetMonth(id)),
                                    selected = id == current,
                                    onClick = {
                                        XmbPrefs.writePreset(id)
                                        open = false
                                    }
                            )
                        }
                        Text(
                                nightGroup,
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                        for (m in months) {
                            val id = XmbPrefs.presetId(m, night = true)
                            PickerRow(
                                    label = stringResource(R.string.xmb_preset_night, presetMonth(id)),
                                    selected = id == current,
                                    onClick = {
                                        XmbPrefs.writePreset(id)
                                        open = false
                                    }
                            )
                        }
                    }
                },
                confirmButton = { },
                dismissButton = {
                    TextButton(onClick = { open = false }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
        )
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
