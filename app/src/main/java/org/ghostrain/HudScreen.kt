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
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * HUD screen: single overlay config (no HOME/LOCK split) plus named
 * [LayoutsRow] snapshots. Every key is the base pref key — see
 * [HudPrefs.keyOf]. Live [PreviewBridge] on top so position/size/visibility
 * tweaks give instant feedback.
 */
@Composable
internal fun HudSection(
        animating: Boolean,
        // Changed on every pref write (caller passes prefsTick): a changed arg
        // defeats strong skipping, so slider thumbs/labels re-read fresh values
        // mid-drag instead of only on scroll.
        snapshotVersion: Int,
        onChanged: () -> Unit,
        snacks: SnackbarHostState,
        currentLayout: String?,
        onLayoutChange: (String?) -> Unit
) {
    var showReset by remember { mutableStateOf(false) }
    var showRedactConfirm by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // Hoisted: showSnackbar runs in a click lambda, outside composition.
    val resetDoneText = stringResource(R.string.hud_reset_done)
    val undoText = stringResource(R.string.action_undo)

    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        PreviewBridge(
                animating = animating,
                snapshotVersion = snapshotVersion,
                modifier = Modifier
        )
        Spacer(modifier = Modifier.height(8.dp))
        Column(modifier = Modifier.padding(horizontal = 8.dp)) {
        LayoutsRow(
                onChanged = onChanged,
                currentLayout = currentLayout,
                onLayoutChange = onLayoutChange
        )
        Text(
                stringResource(R.string.hud_layouts_hint),
                style = MaterialTheme.typography.bodySmall
        )
        Spacer(modifier = Modifier.height(8.dp))
        DetailHeader(
                title = stringResource(R.string.title_hud),
                resetDescription = stringResource(R.string.hud_reset_description),
                onReset = { showReset = true }
        )

        Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.hud_show_overlay), modifier = Modifier.weight(1f))
            Switch(
                    checked = MatrixDataStore.getBoolean(HudPrefs.keyOf("hud"), true),
                    onCheckedChange = {
                        MatrixDataStore.putBoolean(HudPrefs.keyOf("hud"), it)
                        onChanged()
                    }
            )
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(stringResource(R.string.hud_title_label))
        OutlinedTextField(
                value = MatrixDataStore.getString(HudPrefs.keyOf("title"), HudPrefs.TITLE_DEFAULT)
                        ?: HudPrefs.TITLE_DEFAULT,
                onValueChange = {
                    MatrixDataStore.putString(HudPrefs.keyOf("title"), it)
                    onChanged()
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
        )

        HudSlider(
                label = stringResource(R.string.hud_position_x),
                value = MatrixDataStore.getInt("hudX", 50),
                min = 0,
                max = 100,
                suffix = "%",
                onValue = {
                    MatrixDataStore.putInt("hudX", it)
                    onChanged()
                }
        )
        HudSlider(
                label = stringResource(R.string.hud_position_y),
                value = MatrixDataStore.getInt("hudPos", 50),
                min = 0,
                max = 100,
                suffix = "%",
                onValue = {
                    MatrixDataStore.putInt("hudPos", it)
                    onChanged()
                }
        )
        HudSlider(
                label = stringResource(R.string.hud_size),
                value = MatrixDataStore.getInt("hudScale", 100),
                min = 50,
                max = 200,
                suffix = "%",
                onValue = {
                    MatrixDataStore.putInt("hudScale", it)
                    onChanged()
                }
        )

        Spacer(modifier = Modifier.height(4.dp))
        Text(stringResource(R.string.hud_elements_heading))
        val order = HudPrefs.orderKeys(MatrixDataStore.getString(HudPrefs.keyOf("order"), HudPrefs.DEFAULT_ORDER))
        for ((idx, key) in order.withIndex()) {
            val elKey = HudPrefs.keyOf("el_$key")
            val elementLabel = stringResource(labelRes(key))
            val moveUpDescription = stringResource(R.string.move_up, elementLabel)
            val moveDownDescription = stringResource(R.string.move_down, elementLabel)
            ListItem(
                    headlineContent = { Text(elementLabel) },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Switch(
                                    checked = MatrixDataStore.getBoolean(elKey, true),
                                    onCheckedChange = {
                                        MatrixDataStore.putBoolean(elKey, it)
                                        onChanged()
                                    }
                            )
                            IconButton(
                                    onClick = { moveOrder(order, idx, -1, onChanged) },
                                    enabled = idx > 0,
                                    modifier = Modifier.semantics {
                                        contentDescription = moveUpDescription
                                    }
                            ) { Text("\u25B2") }
                            IconButton(
                                    onClick = { moveOrder(order, idx, 1, onChanged) },
                                    enabled = idx < order.size - 1,
                                    modifier = Modifier.semantics {
                                        contentDescription = moveDownDescription
                                    }
                            ) { Text("\u25BC") }
                        }
                    }
            )
        }

        Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.hud_redact_lock), modifier = Modifier.weight(1f))
            Switch(
                    checked = MatrixDataStore.getBoolean(HudPrefs.keyOf("redactIp"), true),
                    onCheckedChange = { checked ->
                        if (checked) {
                            MatrixDataStore.putBoolean(HudPrefs.keyOf("redactIp"), true)
                            onChanged()
                        } else {
                            showRedactConfirm = true
                        }
                    }
            )
        }

        Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.hud_dynamic))
                Text(
                        stringResource(R.string.hud_dynamic_hint),
                        style = MaterialTheme.typography.bodySmall
                )
            }
            Switch(
                    checked = MatrixDataStore.getBoolean(HudPrefs.keyOf("hudDynamic"), HudPrefs.HUD_DYNAMIC_DEFAULT),
                    onCheckedChange = {
                        MatrixDataStore.putBoolean(HudPrefs.keyOf("hudDynamic"), it)
                        onChanged()
                    }
            )
        }
        }
    }

    if (showRedactConfirm) {
        AlertDialog(
                onDismissRequest = { showRedactConfirm = false },
                title = { Text(stringResource(R.string.hud_redact_dialog_title)) },
                text = {
                    Text(
                        stringResource(R.string.hud_redact_dialog_text)
                    )
                },
                confirmButton = {
                    TextButton(
                            onClick = {
                                MatrixDataStore.putBoolean(HudPrefs.keyOf("redactIp"), false)
                                showRedactConfirm = false
                                onChanged()
                            }
                    ) { Text(stringResource(R.string.hud_redact_confirm)) }
                },
                dismissButton = {
                    TextButton(onClick = { showRedactConfirm = false }) {
                        Text(stringResource(R.string.hud_redact_keep))
                    }
                }
        )
    }
    if (showReset) {
        AlertDialog(
                onDismissRequest = { showReset = false },
                title = { Text(stringResource(R.string.hud_reset_dialog_title)) },
                text = {
                    Text(stringResource(R.string.hud_reset_dialog_text))
                },
                confirmButton = {
                    TextButton(
                            onClick = {
                                val prev = snapshotHud(currentLayout)
                                for (k in HudPrefs.LAYOUT_BOOLS) MatrixDataStore.putBoolean(k, true)
                                for (i in HudPrefs.LAYOUT_INTS.indices) {
                                    MatrixDataStore.putInt(HudPrefs.LAYOUT_INTS[i], HudPrefs.LAYOUT_INT_DEFAULTS[i])
                                }
                                MatrixDataStore.putString(HudPrefs.keyOf("title"), HudPrefs.TITLE_DEFAULT)
                                MatrixDataStore.putBoolean(HudPrefs.keyOf("hudDynamic"), HudPrefs.HUD_DYNAMIC_DEFAULT)
                                showReset = false
                                onLayoutChange(null)
                                onChanged()
                                scope.launch {
                                    if (snacks.showSnackbar(
                                            resetDoneText,
                                            undoText
                                    ) == SnackbarResult.ActionPerformed) {
                                        restoreHud(prev)
                                        onLayoutChange(prev.layoutName)
                                        onChanged()
                                    }
                                }
                            }
                    ) { Text(stringResource(R.string.action_reset)) }
                },
                dismissButton = {
                    TextButton(onClick = { showReset = false }) { Text(stringResource(R.string.action_cancel)) }
                }
        )
    }
}

/** Snapshot of the HUD prefs + layout label, for Reset Undo. */
private data class HudSnapshot(
        val bools: Map<String, Boolean>,
        val ints: Map<String, Int>,
        val title: String,
        val dynamic: Boolean,
        val layoutName: String?
)

private fun snapshotHud(currentLayout: String?): HudSnapshot {
    val bools = LinkedHashMap<String, Boolean>()
    for (k in HudPrefs.LAYOUT_BOOLS) bools[k] = MatrixDataStore.getBoolean(k, true)
    val ints = LinkedHashMap<String, Int>()
    for (i in HudPrefs.LAYOUT_INTS.indices) {
        ints[HudPrefs.LAYOUT_INTS[i]] = MatrixDataStore.getInt(HudPrefs.LAYOUT_INTS[i], HudPrefs.LAYOUT_INT_DEFAULTS[i])
    }
    val title = MatrixDataStore.getString(HudPrefs.keyOf("title"), HudPrefs.TITLE_DEFAULT) ?: HudPrefs.TITLE_DEFAULT
    val dynamic = MatrixDataStore.getBoolean(HudPrefs.keyOf("hudDynamic"), HudPrefs.HUD_DYNAMIC_DEFAULT)
    return HudSnapshot(bools, ints, title, dynamic, currentLayout)
}

private fun restoreHud(snap: HudSnapshot) {
    for ((k, v) in snap.bools) MatrixDataStore.putBoolean(k, v)
    for ((k, v) in snap.ints) MatrixDataStore.putInt(k, v)
    MatrixDataStore.putString(HudPrefs.keyOf("title"), snap.title)
    MatrixDataStore.putBoolean(HudPrefs.keyOf("hudDynamic"), snap.dynamic)
}

/** Display label for an HUD element key (mirrors the legacy element rows). */
@StringRes
private fun labelRes(key: String): Int {
    // Canonical keys only: HudPrefs.orderKeys never emits anything else.
    return when (key) {
        "title" -> R.string.hud_el_title
        "ram" -> R.string.hud_el_ram
        "disk" -> R.string.hud_el_disk
        "bat" -> R.string.hud_el_bat
        "cpu" -> R.string.hud_el_cpu
        "net" -> R.string.hud_el_net
        "up" -> R.string.hud_el_up
        else -> R.string.hud_el_title
    }
}

/**
 * Persist a reorder of the displayed element list. The stored `order` value is
 * merged through [HudPrefs.mergeOrderOnSave] so unknown tokens survive the save.
 */
private fun moveOrder(
        order: List<String>,
        idx: Int,
        dir: Int,
        onChanged: () -> Unit
) {
    val j = idx + dir
    if (j < 0 || j >= order.size) return
    val swapped = order.toMutableList()
    val tmp = swapped[idx]
    swapped[idx] = swapped[j]
    swapped[j] = tmp
    MatrixDataStore.putString(
            HudPrefs.keyOf("order"),
            HudPrefs.mergeOrderOnSave(swapped, MatrixDataStore.getString(HudPrefs.keyOf("order"), HudPrefs.DEFAULT_ORDER))
    )
    onChanged()
}
