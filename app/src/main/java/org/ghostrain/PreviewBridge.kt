// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp

/**
 * Screen-agnostic layout keys (a layout = a snapshot of these for one
 * screen) live in [HudPrefs]; this file owns the preview plumbing shared by
 * the HUD, Rain, and XMB screens.
 */

/**
 * Sample HUD lines for the preview, mirroring the legacy `sampleLine()`:
 * fixed placeholder values (not live stats) with the same title/empty and
 * lock-redact rules the engine applies. Reads the [MatrixDataStore]
 * snapshot, like every other reader. Single config: no screen targeting.
 */
internal fun previewLines(): Array<String> {
    fun keyOf(base: String) = HudPrefs.keyOf(base)
    val lines = mutableListOf<String>()
    if (MatrixDataStore.getBoolean(keyOf("hud"), true)) {
        for (key in HudPrefs.orderKeys(MatrixDataStore.getString("order", HudPrefs.DEFAULT_ORDER))) {
            if (!MatrixDataStore.getBoolean(keyOf("el_$key"), true)) continue
            val line = when (key) {
                "title" -> HudLines.titleOrNull(
                    MatrixDataStore.getString(keyOf("title"), HudPrefs.TITLE_DEFAULT)
                )
                "ram" -> "RAM  [####\u00B7\u00B7\u00B7\u00B7] 62%"
                "disk" -> "DISK [######\u00B7\u00B7] 92/128G"
                "bat" -> "BAT  [#######\u00B7] 84% +"
                "cpu" -> "CPU  [##\u00B7\u00B7\u00B7\u00B7\u00B7\u00B7] 18%"
                "net" -> HudLines.netLine(
                    "192.168.7.127",
                    locked = false,
                    redact = MatrixDataStore.getBoolean(keyOf("redactIp"), true),
                    transport = "Wi-Fi",
                    ssid = "HomeNet",
                    signalLevel = 4
                )
                "up" -> "UP   3d 04:12"
                else -> null
            }
            if (line != null) lines.add(line)
        }
    }
    return lines.toTypedArray()
}

/**
 * Shared collapsible preview section for every detail screen: one heading,
 * one Show/Hide control, default open, and the same 8dp gutter on all sides.
 * Only this preview [Card] lifts with a subtle tonal shadow.
 */
@Composable
internal fun PreviewSection(
        modifier: Modifier = Modifier,
        content: @Composable () -> Unit
) {
    var previewOpen by rememberSaveable { mutableStateOf(true) }
    val previewState = stringResource(
            if (previewOpen) R.string.preview_state_shown else R.string.preview_state_hidden
    )
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                    stringResource(R.string.preview_heading),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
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
            Card(
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                    modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.fillMaxWidth().height(400.dp)) {
                    content()
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

/**
 * Live rain + HUD preview: a pure Compose [RainPreview] that reads the current
 * HUD geometry plus [RainSettings] on every recomposition. A concise semantics
 * summary exposes the live state to screen readers.
 *
 * @param animating rain loop on/off; the caller passes the activity
 * `resumed` state (host screen open + activity lifecycle).
 * [RainPreview] cancels its frame loop when this node leaves the composition,
 * so there is no leak.
 */
@Composable
fun PreviewBridge(
        animating: Boolean,
        snapshotVersion: Int,
        modifier: Modifier = Modifier
) {
    val hue = MatrixDataStore.getInt("rainHue", RainPrefs.intDefault("rainHue"))
    val speed = MatrixDataStore.getInt("rainSpeed", RainPrefs.intDefault("rainSpeed"))
    val lineCount = previewLines().size
    val summary = stringResource(R.string.preview_rain_summary, hue, speed, lineCount)
    Box(
            modifier = modifier.fillMaxSize().semantics(mergeDescendants = true) {
                contentDescription = summary
            }
    ) {
        RainPreview(
                animating = animating,
                snapshotVersion = snapshotVersion,
                modifier = Modifier.fillMaxSize()
        )
    }
}
