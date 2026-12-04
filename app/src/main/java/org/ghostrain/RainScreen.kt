// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Color presets. Each writes `rainHue` + `shimmer` only — every other rain key
 * is left untouched. Classic is the legacy default pair.
 */
private val RAIN_PRESETS = arrayOf(
        Triple(R.string.rain_preset_classic, 120, 60),
        Triple(R.string.rain_preset_amber, 35, 70),
        Triple(R.string.rain_preset_ice, 200, 50)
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
    val entries = LinkedHashMap<String, Any>()
    entries.putAll(snap.ints)
    entries.putAll(snap.glyphs)
    MatrixDataStore.putAll(entries)
}

private fun resetRain() {
    val defaults = LinkedHashMap<String, Any>()
    for ((k, d) in RainPrefs.intDefaults) defaults[k] = d
    for (k in RainPrefs.glyphKeys) defaults[k] = true
    MatrixDataStore.putAll(defaults)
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
        snacks: SnackbarHostState
) {
    var showReset by remember { mutableStateOf(false) }
    var previewOpen by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // Hoisted: showSnackbar runs in a click lambda, outside composition.
    val resetDoneText = stringResource(R.string.rain_reset_done)
    val undoText = stringResource(R.string.action_undo)
    val previewState = stringResource(
            if (previewOpen) R.string.preview_state_shown else R.string.preview_state_hidden
    )

    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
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
            PreviewBridge(
                    animating = animating,
                    snapshotVersion = snapshotVersion,
                    modifier = Modifier.padding(horizontal = 8.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
        Column(modifier = Modifier.padding(horizontal = 8.dp)) {
        DetailHeader(
                title = stringResource(R.string.rain_title),
                resetDescription = stringResource(R.string.rain_reset_description),
                onReset = { showReset = true }
        )

        Spacer(modifier = Modifier.height(8.dp))
        Text(stringResource(R.string.rain_preset_heading))
        val hue = MatrixDataStore.getInt("rainHue", RainPrefs.intDefault("rainHue"))
        val shimmer = MatrixDataStore.getInt("shimmer", RainPrefs.intDefault("shimmer"))
        val presetLabels = RAIN_PRESETS.map { (nameRes, presetHue, presetShimmer) ->
            Triple(stringResource(nameRes), presetHue, presetShimmer)
        }
        ActionGroup {
            for ((label, presetHue, presetShimmer) in presetLabels) {
                toggleableItem(
                        checked = hue == presetHue && shimmer == presetShimmer,
                        label = label,
                        onCheckedChange = { on ->
                            if (on) {
                                MatrixDataStore.putInt("rainHue", presetHue)
                                MatrixDataStore.putInt("shimmer", presetShimmer)
                            }
                        },
                        weight = 1f
                )
            }
        }

        HudSlider(
                label = stringResource(R.string.rain_shimmer),
                value = shimmer,
                min = RainPrefs.SHIMMER_MIN,
                max = RainPrefs.SHIMMER_MAX,
                suffix = "%",
                onValue = {
                    MatrixDataStore.putInt("shimmer", it)
                }
        )
        HudSlider(
                label = stringResource(R.string.rain_speed),
                value = MatrixDataStore.getInt("rainSpeed", RainPrefs.intDefault("rainSpeed")),
                min = RainPrefs.SPEED_MIN,
                max = RainPrefs.SPEED_MAX,
                suffix = "%",
                onValue = {
                    MatrixDataStore.putInt("rainSpeed", it)
                }
        )

        Spacer(modifier = Modifier.height(4.dp))
        Text(stringResource(R.string.rain_hue_value, hue))
        HueBar(
                hue = hue,
                onHue = {
                    MatrixDataStore.putInt("rainHue", it)
                },
                modifier = Modifier.fillMaxWidth()
        )

        HudSlider(
                label = stringResource(R.string.rain_font_size),
                value = MatrixDataStore.getInt("rainFontSize", RainPrefs.intDefault("rainFontSize")),
                min = RainPrefs.FONT_MIN,
                max = RainPrefs.FONT_MAX,
                suffix = "%",
                onValue = {
                    MatrixDataStore.putInt("rainFontSize", it)
                }
        )
        HudSlider(
                label = stringResource(R.string.rain_min_len),
                value = MatrixDataStore.getInt("rainMinLen", RainPrefs.intDefault("rainMinLen")),
                min = RainPrefs.LEN_MIN,
                max = RainPrefs.LEN_MAX,
                suffix = "",
                onValue = {
                    MatrixDataStore.putInt("rainMinLen", it)
                }
        )
        HudSlider(
                label = stringResource(R.string.rain_max_len),
                value = MatrixDataStore.getInt("rainMaxLen", RainPrefs.intDefault("rainMaxLen")),
                min = RainPrefs.LEN_MIN,
                max = RainPrefs.LEN_MAX,
                suffix = "",
                onValue = {
                    MatrixDataStore.putInt("rainMaxLen", it)
                }
        )
        HudSlider(
                label = stringResource(R.string.rain_fps),
                value = MatrixDataStore.getInt("rainFps", RainPrefs.intDefault("rainFps")),
                min = RainPrefs.FPS_MIN,
                max = RainPrefs.FPS_MAX,
                suffix = " fps",
                onValue = {
                    MatrixDataStore.putInt("rainFps", it)
                }
        )

        Spacer(modifier = Modifier.height(16.dp))
        Text(stringResource(R.string.rain_glyph_heading))
        for (key in RainPrefs.glyphKeys) {
            SwitchRow(
                    label = stringResource(glyphLabelRes(key)),
                    checked = MatrixDataStore.getBoolean(key, true),
                    onCheckedChange = {
                        MatrixDataStore.putBoolean(key, it)
                    }
            )
        }
        }
    }

    if (showReset) {
        AlertDialog(
                onDismissRequest = { showReset = false },
                title = { Text(stringResource(R.string.rain_reset_dialog_title)) },
                text = {
                    Text(stringResource(R.string.rain_reset_dialog_text))
                },
                confirmButton = {
                    TextButton(
                            onClick = {
                                val prev = snapshotRain()
                                resetRain()
                                showReset = false
                                scope.launch {
                                    if (snacks.showSnackbar(
                                            resetDoneText,
                                            undoText
                                    ) == SnackbarResult.ActionPerformed) {
                                        restoreRain(prev)
                                    }
                                }
                            },
                            colors = ButtonDefaults.textButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                            )
                    ) { Text(stringResource(R.string.action_reset)) }
                },
                dismissButton = {
                    TextButton(onClick = { showReset = false }) { Text(stringResource(R.string.action_cancel)) }
                }
        )
    }
}

/** Display label for a glyph-set pref key (mirrors the legacy rain rows). */
@StringRes
private fun glyphLabelRes(key: String): Int {
    return when (key) {
        "glyphKatakana" -> R.string.rain_glyph_katakana
        "glyphDigits" -> R.string.rain_glyph_digits
        "glyphLatin" -> R.string.rain_glyph_latin
        "glyphSymbols" -> R.string.rain_glyph_symbols
        else -> R.string.rain_glyph_katakana
    }
}
