// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * HUD screen: single overlay config (no HOME/LOCK split) plus named
 * [LayoutsRow] snapshots. Every key is the base pref key — see
 * [HudPrefs.keyOf]. [PreviewSection] leads the screen with the live HUD
 * preview; element rows use the shared [SwitchRow] and reorder mode exposes
 * explicit labeled up/down controls.
 */
@Composable
internal fun HudSection(
        animating: Boolean,
        // Changed on every pref write (caller passes prefsTick): a changed arg
        // defeats strong skipping, so slider thumbs/labels re-read fresh values
        // mid-drag instead of only on scroll.
        snapshotVersion: Int,
        snacks: SnackbarHostState,
        currentLayout: String?,
        onLayoutChange: (String?) -> Unit,
        resetRequested: Boolean,
        onResetRequestHandled: () -> Unit
) {
    var showReset by remember { mutableStateOf(false) }
    var showRedactConfirm by remember { mutableStateOf(false) }
    var reordering by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // Hoisted: showSnackbar runs in a click lambda, outside composition.
    val resetDoneText = stringResource(R.string.hud_reset_done)
    val undoText = stringResource(R.string.action_undo)

    // The top bar owns Reset; the route asks this screen to open its confirm.
    LaunchedEffect(resetRequested) {
        if (resetRequested) {
            showReset = true
            onResetRequestHandled()
        }
    }

    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        PreviewSection {
            PreviewBridge(
                    animating = animating,
                    snapshotVersion = snapshotVersion,
                    modifier = Modifier.fillMaxSize()
            )
        }
        Column(modifier = Modifier.padding(horizontal = 8.dp)) {
            LayoutsRow(
                    currentLayout = currentLayout,
                    onLayoutChange = onLayoutChange,
                    snacks = snacks
            )
            Text(
                    stringResource(R.string.hud_layouts_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))
            SectionHeading(stringResource(R.string.hud_overlay_heading))

            SwitchRow(
                    label = stringResource(R.string.hud_show_overlay),
                    checked = MatrixDataStore.getBoolean(HudPrefs.keyOf("hud"), true),
                    onCheckedChange = {
                        MatrixDataStore.putBoolean(HudPrefs.keyOf("hud"), it)
                    }
            )

            Spacer(modifier = Modifier.height(4.dp))
            OutlinedTextField(
                    value = MatrixDataStore.getString(HudPrefs.keyOf("title"), HudPrefs.TITLE_DEFAULT)
                            ?: HudPrefs.TITLE_DEFAULT,
                    onValueChange = {
                        MatrixDataStore.putString(HudPrefs.keyOf("title"), it)
                    },
                    label = { Text(stringResource(R.string.hud_title_label)) },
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
                    }
            )

            Spacer(modifier = Modifier.height(16.dp))
            Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    SectionHeading(stringResource(R.string.hud_elements_heading))
                }
                TextButton(onClick = { reordering = !reordering }) {
                    Text(
                            stringResource(
                                    if (reordering) R.string.action_done
                                    else R.string.action_reorder
                            )
                    )
                }
            }
            Text(
                    stringResource(
                            if (reordering) R.string.hud_reorder_hint
                            else R.string.hud_elements_hint
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            val order = HudPrefs.orderKeys(
                    MatrixDataStore.getString(HudPrefs.keyOf("order"), HudPrefs.DEFAULT_ORDER)
            )
            for ((idx, key) in order.withIndex()) {
                val elementLabel = stringResource(labelRes(key))
                if (reordering) {
                    HudReorderRow(
                            label = elementLabel,
                            canMoveUp = idx > 0,
                            canMoveDown = idx < order.size - 1,
                            moveUpDescription = stringResource(R.string.move_up, elementLabel),
                            moveDownDescription = stringResource(R.string.move_down, elementLabel),
                            onMoveUp = { moveOrder(order, idx, -1) },
                            onMoveDown = { moveOrder(order, idx, 1) }
                    )
                } else {
                    val elKey = HudPrefs.keyOf("el_$key")
                    SwitchRow(
                            label = elementLabel,
                            checked = MatrixDataStore.getBoolean(elKey, true),
                            onCheckedChange = {
                                MatrixDataStore.putBoolean(elKey, it)
                            }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            SectionHeading(stringResource(R.string.hud_privacy_heading))

            SwitchRow(
                    label = stringResource(R.string.hud_redact_lock),
                    checked = MatrixDataStore.getBoolean(HudPrefs.keyOf("redactIp"), true),
                    onCheckedChange = { checked ->
                        if (checked) {
                            MatrixDataStore.putBoolean(HudPrefs.keyOf("redactIp"), true)
                        } else {
                            showRedactConfirm = true
                        }
                    }
            )

            SwitchRow(
                    label = stringResource(R.string.hud_dynamic),
                    supporting = stringResource(R.string.hud_dynamic_hint),
                    checked = MatrixDataStore.getBoolean(
                            HudPrefs.keyOf("hudDynamic"),
                            HudPrefs.HUD_DYNAMIC_DEFAULT
                    ),
                    onCheckedChange = {
                        MatrixDataStore.putBoolean(HudPrefs.keyOf("hudDynamic"), it)
                    }
            )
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
                            },
                            colors = ButtonDefaults.textButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                            )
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
                                val defaults = LinkedHashMap<String, Any>()
                                for (k in HudPrefs.LAYOUT_BOOLS) defaults[k] = true
                                for (i in HudPrefs.LAYOUT_INTS.indices) {
                                    defaults[HudPrefs.LAYOUT_INTS[i]] = HudPrefs.LAYOUT_INT_DEFAULTS[i]
                                }
                                defaults[HudPrefs.keyOf("title")] = HudPrefs.TITLE_DEFAULT
                                defaults[HudPrefs.keyOf("hudDynamic")] = HudPrefs.HUD_DYNAMIC_DEFAULT
                                MatrixDataStore.putAll(defaults)
                                showReset = false
                                onLayoutChange(null)
                                scope.launch {
                                    if (snacks.showSnackbar(
                                            resetDoneText,
                                            undoText
                                    ) == SnackbarResult.ActionPerformed) {
                                        restoreHud(prev)
                                        onLayoutChange(prev.layoutName)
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

/** One element row in reorder mode: label plus labeled up/down icon buttons. */
@Composable
private fun HudReorderRow(
        label: String,
        canMoveUp: Boolean,
        canMoveDown: Boolean,
        moveUpDescription: String,
        moveDownDescription: String,
        onMoveUp: () -> Unit,
        onMoveDown: () -> Unit
) {
    Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f)
        )
        IconButton(
                onClick = onMoveUp,
                enabled = canMoveUp,
                modifier = Modifier.semantics { contentDescription = moveUpDescription }
        ) {
            Icon(
                    painter = painterResource(R.drawable.ic_arrow_up),
                    contentDescription = null
            )
        }
        IconButton(
                onClick = onMoveDown,
                enabled = canMoveDown,
                modifier = Modifier.semantics { contentDescription = moveDownDescription }
        ) {
            Icon(
                    painter = painterResource(R.drawable.ic_arrow_down),
                    contentDescription = null
            )
        }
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
    val entries = LinkedHashMap<String, Any>()
    entries.putAll(snap.bools)
    entries.putAll(snap.ints)
    entries[HudPrefs.keyOf("title")] = snap.title
    entries[HudPrefs.keyOf("hudDynamic")] = snap.dynamic
    MatrixDataStore.putAll(entries)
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
        dir: Int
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
}
