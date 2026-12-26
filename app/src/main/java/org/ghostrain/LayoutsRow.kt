// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Saved-layouts row: explicit load picker, New, Save as, Delete with confirm.
 * Blank names cannot save; replacing an existing name offers Undo. Reads and
 * writes the same `layouts` JSON via [LayoutsRepo].
 */
@Composable
internal fun LayoutsRow(
        currentLayout: String?,
        onLayoutChange: (String?) -> Unit,
        snacks: SnackbarHostState
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showPicker by remember { mutableStateOf(false) }
    var showSave by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var showNewConfirm by remember { mutableStateOf(false) }

    fun notify(message: String) {
        scope.launch { snacks.showSnackbar(message) }
    }

    fun loadLayouts(): List<LayoutSnapshot> =
            LayoutsRepo.load(MatrixDataStore.getString("layouts", "[]"))

    fun applySnapshot(s: LayoutSnapshot) {
        for (k in HudPrefs.LAYOUT_BOOLS) MatrixDataStore.putBoolean(k, s.bools[k] ?: true)
        for (i in HudPrefs.LAYOUT_INTS.indices) {
            MatrixDataStore.putInt(HudPrefs.LAYOUT_INTS[i], s.ints[HudPrefs.LAYOUT_INTS[i]] ?: HudPrefs.LAYOUT_INT_DEFAULTS[i])
        }
        MatrixDataStore.putString(HudPrefs.keyOf("title"), s.title.ifEmpty { HudPrefs.TITLE_DEFAULT })
        MatrixDataStore.putBoolean(HudPrefs.keyOf("hudDynamic"), s.bools["hudDynamic"] ?: HudPrefs.HUD_DYNAMIC_DEFAULT)
    }

    fun saveLayout(name: String) {
        try {
            val previousRaw = MatrixDataStore.getString("layouts", "[]") ?: "[]"
            val previousLayout = currentLayout
            val existing = loadLayouts().any { it.name == name }
            val bools = LinkedHashMap<String, Boolean>()
            for (k in HudPrefs.LAYOUT_BOOLS) bools[k] = MatrixDataStore.getBoolean(k, true)
            bools["hudDynamic"] = MatrixDataStore.getBoolean(HudPrefs.keyOf("hudDynamic"), HudPrefs.HUD_DYNAMIC_DEFAULT)
            val ints = LinkedHashMap<String, Int>()
            for (i in HudPrefs.LAYOUT_INTS.indices) {
                ints[HudPrefs.LAYOUT_INTS[i]] = MatrixDataStore.getInt(HudPrefs.LAYOUT_INTS[i], HudPrefs.LAYOUT_INT_DEFAULTS[i])
            }
            val snapshot = LayoutSnapshot(
                    name = name,
                    bools = bools,
                    ints = ints,
                    title = MatrixDataStore.getString(HudPrefs.keyOf("title"), HudPrefs.TITLE_DEFAULT)
                            ?: HudPrefs.TITLE_DEFAULT
            )
            val out = loadLayouts().filter { it.name != name } + snapshot
            MatrixDataStore.putString("layouts", LayoutsRepo.serialize(out))
            onLayoutChange(name)
            if (existing) {
                scope.launch {
                    val result = snacks.showSnackbar(
                            context.getString(R.string.layout_replaced, name),
                            context.getString(R.string.action_undo)
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        MatrixDataStore.putString("layouts", previousRaw)
                        onLayoutChange(previousLayout)
                    }
                }
            } else {
                notify(context.getString(R.string.layout_saved, name))
            }
        } catch (_: Exception) {
            notify(context.getString(R.string.layout_save_failed))
        }
    }

    fun deleteLayout(name: String) {
        try {
            val out = loadLayouts().filter { it.name != name }
            MatrixDataStore.putString("layouts", LayoutsRepo.serialize(out))
            if (name == currentLayout) onLayoutChange(null)
        } catch (_: Exception) {
            notify(context.getString(R.string.layout_delete_failed))
        }
    }

    fun newLayout() {
        for (k in HudPrefs.LAYOUT_BOOLS) MatrixDataStore.putBoolean(k, true)
        for (i in HudPrefs.LAYOUT_INTS.indices) MatrixDataStore.putInt(HudPrefs.LAYOUT_INTS[i], HudPrefs.LAYOUT_INT_DEFAULTS[i])
        MatrixDataStore.putString(HudPrefs.keyOf("title"), HudPrefs.TITLE_DEFAULT)
        MatrixDataStore.putBoolean(HudPrefs.keyOf("hudDynamic"), HudPrefs.HUD_DYNAMIC_DEFAULT)
        onLayoutChange(null)
        notify(context.getString(R.string.layout_new_config))
    }

    val savedLayouts = loadLayouts()
    SectionHeading(stringResource(R.string.layout_heading))
    Text(
            if (currentLayout != null) stringResource(R.string.layout_current, currentLayout)
            else stringResource(R.string.layout_unsaved),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(modifier = Modifier.height(4.dp))
    Button(
            onClick = { showPicker = true },
            enabled = savedLayouts.isNotEmpty(),
            modifier = Modifier.fillMaxWidth()
    ) {
        Text(stringResource(R.string.layout_load_action))
    }
    if (savedLayouts.isEmpty()) {
        Text(
                stringResource(R.string.layout_none),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
        )
    }
    val newLabel = stringResource(R.string.action_new)
    val saveAsLabel = stringResource(R.string.action_save_as)
    val deleteLabel = stringResource(R.string.action_delete)
    ActionGroup {
        clickableItem(
                onClick = { showNewConfirm = true },
                label = newLabel,
                weight = 1f
        )
        clickableItem(
                onClick = { showSave = true },
                label = saveAsLabel,
                weight = 1f
        )
        clickableItem(
                onClick = { showDelete = true },
                label = deleteLabel,
                weight = 1f,
                enabled = currentLayout != null
        )
    }

    if (showPicker) {
        val layouts = loadLayouts()
        AlertDialog(
                onDismissRequest = { showPicker = false },
                title = { Text(stringResource(R.string.layout_load_title)) },
                text = {
                    Column(
                            modifier = Modifier
                                    .heightIn(max = 400.dp)
                                    .verticalScroll(rememberScrollState())
                    ) {
                        for (s in layouts) {
                            PickerRow(
                                    label = s.name,
                                    selected = s.name == currentLayout,
                                    onClick = {
                                        applySnapshot(s)
                                        onLayoutChange(s.name)
                                        showPicker = false
                                        notify(context.getString(R.string.layout_loaded, s.name))
                                    }
                            )
                        }
                    }
                },
                confirmButton = { },
                dismissButton = {
                    TextButton(onClick = { showPicker = false }) { Text(stringResource(R.string.action_cancel)) }
                }
        )
    }
    if (showSave) {
        var name by remember { mutableStateOf(currentLayout ?: "") }
        val trimmed = name.trim()
        val blank = trimmed.isEmpty()
        AlertDialog(
                onDismissRequest = { showSave = false },
                title = { Text(stringResource(R.string.layout_save_title)) },
                text = {
                    TextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text(stringResource(R.string.layout_name_label)) },
                            isError = blank,
                            supportingText = if (blank) {
                                { Text(stringResource(R.string.layout_name_required)) }
                            } else null,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    TextButton(
                            onClick = {
                                showSave = false
                                saveLayout(trimmed)
                            },
                            enabled = !blank
                    ) { Text(stringResource(R.string.action_save)) }
                },
                dismissButton = {
                    TextButton(onClick = { showSave = false }) { Text(stringResource(R.string.action_cancel)) }
                }
        )
    }
    if (showNewConfirm) {
        AlertDialog(
                onDismissRequest = { showNewConfirm = false },
                title = { Text(stringResource(R.string.layout_new_confirm_title)) },
                text = { Text(stringResource(R.string.layout_new_confirm_text)) },
                confirmButton = {
                    TextButton(
                            onClick = {
                                showNewConfirm = false
                                newLayout()
                            }
                    ) { Text(stringResource(R.string.action_new)) }
                },
                dismissButton = {
                    TextButton(onClick = { showNewConfirm = false }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
        )
    }
    if (showDelete) {
        currentLayout?.let { name ->
            AlertDialog(
                    onDismissRequest = { showDelete = false },
                    text = { Text(stringResource(R.string.layout_delete_title, name)) },
                    confirmButton = {
                        TextButton(
                                onClick = {
                                    deleteLayout(name)
                                    showDelete = false
                                },
                                colors = ButtonDefaults.textButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error
                                )
                        ) { Text(stringResource(R.string.action_delete)) }
                    },
                    dismissButton = {
                        TextButton(onClick = { showDelete = false }) { Text(stringResource(R.string.action_cancel)) }
                    }
            )
        }
    }
}
