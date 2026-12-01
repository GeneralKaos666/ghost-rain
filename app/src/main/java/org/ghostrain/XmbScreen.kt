// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/**
 * XMB screen: preset, speed, and curated parameter controls. The engine's
 * WebGL2 surface is owned by the wallpaper service, so this screen has no
 * preview and no WebView. Prefs are plain snapshot reads; the tick keys them so
 * a write defeats strong skipping and the slider values follow drags.
 */
@Composable
internal fun XmbSection(snapshotVersion: Int) {
    val supported = remember(snapshotVersion) { XmbPrefs.readSupported() }
    val preset = remember(snapshotVersion) { XmbPrefs.readPreset() }
    val speed = remember(snapshotVersion) { XmbPrefs.readSpeed() }

    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Column(modifier = Modifier.padding(horizontal = 8.dp)) {
            DetailHeader(title = stringResource(R.string.title_xmb))
            if (!supported) {
                Text(stringResource(R.string.xmb_unsupported))
            }
            Text(stringResource(R.string.xmb_group_background))
            PresetPicker(preset)
            Spacer(modifier = Modifier.height(8.dp))
            if (preset == "default") {
                for (param in XmbPrefs.curatedParams.filter { it.group == XmbGroup.TINT }) {
                    XmbParamRow(param, snapshotVersion)
                }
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
        }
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
                        current == "default" -> stringResource(R.string.xmb_preset_original)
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
                    onClick = { XmbPrefs.writePreset("default"); expanded = false }
            )
            Text(
                    stringResource(R.string.xmb_group_day),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            for (m in 1..12) {
                val id = "%02d_day".format(m)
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
                val id = "%02d_night".format(m)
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
