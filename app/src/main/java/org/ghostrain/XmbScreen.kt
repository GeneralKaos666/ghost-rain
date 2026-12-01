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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
    var advancedOpen by remember { mutableStateOf(false) }
    var showReset by remember { mutableStateOf(false) }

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
                        stringResource(R.string.xmb_preview_heading),
                        modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { previewOpen = !previewOpen }) {
                    Text(
                            stringResource(
                                    if (previewOpen) R.string.xmb_preview_hide
                                    else R.string.xmb_preview_show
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
            Text(stringResource(R.string.xmb_group_wave))
            for (param in XmbPrefs.curatedParams.filter { it.group == XmbGroup.WAVE }) {
                XmbParamRow(param, snapshotVersion)
            }
            Text(stringResource(R.string.xmb_group_particles))
            for (param in XmbPrefs.curatedParams.filter { it.group == XmbGroup.PARTICLES }) {
                XmbParamRow(param, snapshotVersion)
            }
            Spacer(Modifier.height(8.dp))
            TextButton(
                    onClick = { advancedOpen = !advancedOpen },
                    modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                        stringResource(
                                if (advancedOpen) R.string.xmb_advanced_hide
                                else R.string.xmb_advanced_toggle
                        )
                )
            }
            if (advancedOpen) {
                val groups = listOf(
                        R.string.xmb_advanced_wave_model to XmbAdvancedGroup.WAVE_MODEL,
                        R.string.xmb_advanced_reverse_pipeline to
                                XmbAdvancedGroup.REVERSE_PIPELINE,
                        R.string.xmb_advanced_distortion_ffd to XmbAdvancedGroup.DISTORTION_FFD,
                        R.string.xmb_advanced_particle_extras to XmbAdvancedGroup.PARTICLE_EXTRAS
                )
                for ((titleRes, group) in groups) {
                    Text(stringResource(titleRes))
                    for (param in XmbPrefs.advancedParams.filter {
                        it.advancedGroup == group
                    }) {
                        XmbParamRow(param, snapshotVersion)
                    }
                }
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
                            }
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

/** Full preset list (original plus every day/night month) behind a dropdown. */
@Composable
private fun PresetPicker(current: String) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Button(
                onClick = { expanded = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        ) {
            Text(
                    when {
                        current == XmbPrefs.ORIGINAL_PRESET ->
                            stringResource(R.string.xmb_preset_original)
                        current.endsWith("_day") ->
                            stringResource(R.string.xmb_preset_day, presetMonth(current))
                        current.endsWith("_night") ->
                            stringResource(R.string.xmb_preset_night, presetMonth(current))
                        else -> stringResource(R.string.xmb_preset_original)
                    }
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                    text = { Text(stringResource(R.string.xmb_preset_original)) },
                    onClick = { XmbPrefs.writePreset(XmbPrefs.ORIGINAL_PRESET); expanded = false }
            )
            Text(
                    stringResource(R.string.xmb_group_day),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            for (m in 1..12) {
                val id = XmbPrefs.presetId(m, night = false)
                DropdownMenuItem(
                        text = { Text(stringResource(R.string.xmb_preset_day, presetMonth(id))) },
                        onClick = { XmbPrefs.writePreset(id); expanded = false }
                )
            }
            Text(
                    stringResource(R.string.xmb_group_night),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            for (m in 1..12) {
                val id = XmbPrefs.presetId(m, night = true)
                DropdownMenuItem(
                        text = { Text(stringResource(R.string.xmb_preset_night, presetMonth(id))) },
                        onClick = { XmbPrefs.writePreset(id); expanded = false }
                )
            }
        }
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
