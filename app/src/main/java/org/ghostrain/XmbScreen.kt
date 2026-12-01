// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

private val XMB_PRESETS = arrayOf(
        "default" to R.string.xmb_preset_original,
        "08_night" to R.string.xmb_preset_ocean_night,
        "09_night" to R.string.xmb_preset_violet_night,
        "12_day" to R.string.xmb_preset_sunset_day
)

/**
 * XMB screen: preset and speed controls only. The engine's WebGL2 surface is
 * owned by the wallpaper service, so this screen has no preview and no WebView.
 * Prefs are plain snapshot reads; the tick keys them so a write defeats strong
 * skipping and the slider value follows drags.
 */
@Composable
internal fun XmbSection(snapshotVersion: Int) {
    val supported = remember(snapshotVersion) { XmbPrefs.readSupported() }
    val speed = remember(snapshotVersion) { XmbPrefs.readSpeed() }

    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Column(modifier = Modifier.padding(horizontal = 8.dp)) {
            DetailHeader(title = stringResource(R.string.title_xmb))
            if (!supported) {
                Text(stringResource(R.string.xmb_unsupported))
            }
            Text(stringResource(R.string.xmb_preset_heading))
            Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for ((id, labelRes) in XMB_PRESETS) {
                    Button(
                            onClick = { XmbPrefs.writePreset(id) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text(stringResource(labelRes)) }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            HudSlider(
                    label = stringResource(R.string.xmb_speed),
                    value = speed,
                    min = XmbPrefs.MIN_SPEED,
                    max = XmbPrefs.MAX_SPEED,
                    suffix = "%",
                    onValue = { XmbPrefs.writeSpeed(it) }
            )
        }
    }
}
