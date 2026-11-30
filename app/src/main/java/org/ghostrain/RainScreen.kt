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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Color presets. Each writes `rainHue` + `shimmer` only — every other rain key
 * is left untouched. Classic is the legacy default pair.
 */
private val RAIN_PRESETS = arrayOf(
        Triple("Classic", 120, 60),
        Triple("Amber", 35, 70),
        Triple("Ice", 200, 50)
)

/** Snapshot of all rain prefs, for Reset Undo. */
private data class RainSnapshot(val ints: Map<String, Int>, val glyphs: Map<String, Boolean>)

private fun snapshotRain(): RainSnapshot {
    val ints = LinkedHashMap<String, Int>()
    for ((k, d) in RainPrefs.intDefaults) ints[k] = MatrixDataStore.getInt(k, d)
    val glyphs = LinkedHashMap<String, Boolean>()
    for (k in RainPrefs.glyphKeys) glyphs[k] = MatrixDataStore.getBoolean(k, true)
    return RainSnapshot(ints, glyphs)
}

private fun restoreRain(snap: RainSnapshot) {
    for ((k, v) in snap.ints) MatrixDataStore.putInt(k, v)
    for ((k, v) in snap.glyphs) MatrixDataStore.putBoolean(k, v)
}

private fun resetRain() {
    for ((k, d) in RainPrefs.intDefaults) MatrixDataStore.putInt(k, d)
    for (k in RainPrefs.glyphKeys) MatrixDataStore.putBoolean(k, true)
}

/**
 * RAIN screen: global matrix-rain config. Slider/switch writes go straight to
 * the [MatrixDataStore] snapshot; the tick read in [SettingsScreen] recomposes
 * on any write, so the preview at the top stays in sync.
 */
@Composable
internal fun RainSection(
        animating: Boolean,
        // See HudSection: defeats strong skipping so sliders follow drags.
        snapshotVersion: Int,
        onChanged: () -> Unit,
        snacks: SnackbarHostState
) {
    @Suppress("UNUSED_EXPRESSION")
    snapshotVersion // subscribed refresh token (see above)
    var showReset by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        PreviewBridge(
                animating = animating,
                snapshotVersion = snapshotVersion,
                modifier = Modifier
        )
        Spacer(modifier = Modifier.height(8.dp))
        Column(modifier = Modifier.padding(horizontal = 8.dp)) {
        DetailHeader(
                title = "Rain (global)",
                resetDescription = "Reset rain to defaults",
                onReset = { showReset = true }
        )

        Text("Preset (color + shimmer only):")
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((name, hue, shimmer) in RAIN_PRESETS) {
                Button(
                        onClick = {
                            MatrixDataStore.putInt("rainHue", hue)
                            MatrixDataStore.putInt("shimmer", shimmer)
                            onChanged()
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) { Text(name) }
            }
        }

        HudSlider(
                label = "Glyph shimmer",
                value = MatrixDataStore.getInt("shimmer", RainPrefs.intDefault("shimmer")),
                min = RainPrefs.SHIMMER_MIN,
                max = RainPrefs.SHIMMER_MAX,
                suffix = "%",
                onValue = {
                    MatrixDataStore.putInt("shimmer", it)
                    onChanged()
                }
        )
        HudSlider(
                label = "Rain speed",
                value = MatrixDataStore.getInt("rainSpeed", RainPrefs.intDefault("rainSpeed")),
                min = RainPrefs.SPEED_MIN,
                max = RainPrefs.SPEED_MAX,
                suffix = "%",
                onValue = {
                    MatrixDataStore.putInt("rainSpeed", it)
                    onChanged()
                }
        )

        val hue = MatrixDataStore.getInt("rainHue", RainPrefs.intDefault("rainHue"))
        Spacer(modifier = Modifier.height(4.dp))
        Text("Rain color hue:  $hue\u00B0")
        HueBar(
                hue = hue,
                onHue = {
                    MatrixDataStore.putInt("rainHue", it)
                    onChanged()
                },
                modifier = Modifier.fillMaxWidth()
        )

        HudSlider(
                label = "Glyph font size",
                value = MatrixDataStore.getInt("rainFontSize", RainPrefs.intDefault("rainFontSize")),
                min = RainPrefs.FONT_MIN,
                max = RainPrefs.FONT_MAX,
                suffix = "%",
                onValue = {
                    MatrixDataStore.putInt("rainFontSize", it)
                    onChanged()
                }
        )
        HudSlider(
                label = "Column min length",
                value = MatrixDataStore.getInt("rainMinLen", RainPrefs.intDefault("rainMinLen")),
                min = RainPrefs.LEN_MIN,
                max = RainPrefs.LEN_MAX,
                suffix = "",
                onValue = {
                    MatrixDataStore.putInt("rainMinLen", it)
                    onChanged()
                }
        )
        HudSlider(
                label = "Column max length",
                value = MatrixDataStore.getInt("rainMaxLen", RainPrefs.intDefault("rainMaxLen")),
                min = RainPrefs.LEN_MIN,
                max = RainPrefs.LEN_MAX,
                suffix = "",
                onValue = {
                    MatrixDataStore.putInt("rainMaxLen", it)
                    onChanged()
                }
        )
        HudSlider(
                label = "Frame rate",
                value = MatrixDataStore.getInt("rainFps", RainPrefs.intDefault("rainFps")),
                min = RainPrefs.FPS_MIN,
                max = RainPrefs.FPS_MAX,
                suffix = " fps",
                onValue = {
                    MatrixDataStore.putInt("rainFps", it)
                    onChanged()
                }
        )

        Spacer(modifier = Modifier.height(4.dp))
        Text("Glyph set:")
        for (key in RainPrefs.glyphKeys) {
            Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
            ) {
                Text(glyphLabel(key), modifier = Modifier.weight(1f))
                Switch(
                        checked = MatrixDataStore.getBoolean(key, true),
                        onCheckedChange = {
                            MatrixDataStore.putBoolean(key, it)
                            onChanged()
                        }
                )
            }
        }
        }
    }

    if (showReset) {
        AlertDialog(
                onDismissRequest = { showReset = false },
                title = { Text("Reset rain to defaults?") },
                text = {
                    Text("Restores speed, color, glyph sets, column length and frame rate.")
                },
                confirmButton = {
                    TextButton(
                            onClick = {
                                val prev = snapshotRain()
                                resetRain()
                                showReset = false
                                onChanged()
                                scope.launch {
                                    if (snacks.showSnackbar(
                                            "Rain reset to defaults",
                                            "Undo"
                                    ) == SnackbarResult.ActionPerformed) {
                                        restoreRain(prev)
                                        onChanged()
                                    }
                                }
                            }
                    ) { Text("Reset") }
                },
                dismissButton = {
                    TextButton(onClick = { showReset = false }) { Text("Cancel") }
                }
        )
    }
}

/** Display label for a glyph-set pref key (mirrors the legacy rain rows). */
private fun glyphLabel(key: String): String {
    return when (key) {
        "glyphKatakana" -> "Katakana"
        "glyphDigits" -> "Digits"
        "glyphLatin" -> "Latin"
        "glyphSymbols" -> "Symbols"
        else -> key
    }
}
