// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.io.IOException

private const val XMB_WALLPAPER_CLASS = "org.ghostrain.XmbWallpaperService"

@Composable
internal fun MainScreen(
        prefsTick: Int,
        resumed: Boolean,
        snacks: SnackbarHostState,
        onOpen: (String) -> Unit
) {
    val xmbSupported = rememberXmbWebGl2Supported()
    val status = rememberWallpaperStatus(resumed, xmbSupported)
    val pendingEngine = MatrixDataStore.getString(AppPrefs.PENDING_PICKER_ENGINE, "").orEmpty()
    val updatePending = status.stored != status.current
    val showApplyConfirm = pendingEngine.isNotEmpty() && status.active && updatePending
    val showUpdatePrompt =
            status.active && updatePending && status.dismissed != status.current && !showApplyConfirm

    // A picker launched without a pending version update has nothing to
    // confirm; clear the marker so it cannot linger.
    LaunchedEffect(pendingEngine, updatePending) {
        if (pendingEngine.isNotEmpty() && !updatePending) {
            MatrixDataStore.putString(AppPrefs.PENDING_PICKER_ENGINE, "")
        }
    }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        if (!status.active) {
            FullSetup(
                    status = status,
                    xmbSupported = xmbSupported
            )
            Spacer(modifier = Modifier.height(8.dp))
            NavigationRows(xmbSupported = xmbSupported, onOpen = onOpen)
        } else {
            if (showApplyConfirm) {
                Column(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
                    ApplyConfirmCard(pendingEngine = pendingEngine, current = status.current)
                }
            } else if (showUpdatePrompt) {
                Column(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
                    UpdatePromptCard(status = status, current = status.current)
                }
            }
            NavigationRows(xmbSupported = xmbSupported, onOpen = onOpen)
            CompactSetup(status = status, xmbSupported = xmbSupported)
        }
        BackupRow(snacks)
        PrivacyRow(snacks)
    }
}

@Composable
private fun NavigationRows(xmbSupported: Boolean, onOpen: (String) -> Unit) {
    NavRow(
            title = stringResource(R.string.title_hud),
            subtitle = stringResource(R.string.nav_hud_subtitle),
            onClick = { onOpen(SCREEN_HUD) }
    )
    NavRow(
            title = stringResource(R.string.title_rain),
            subtitle = stringResource(R.string.nav_rain_subtitle),
            onClick = { onOpen(SCREEN_RAIN) }
    )
    if (xmbSupported) {
        NavRow(
                title = stringResource(R.string.title_xmb),
                subtitle = stringResource(R.string.nav_xmb_subtitle),
                onClick = { onOpen(SCREEN_XMB) }
        )
    }
}

/** Play requires the policy to be reachable inside the app, not only in the store. */
@Composable
private fun PrivacyRow(snacks: SnackbarHostState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val url = stringResource(R.string.privacy_policy_url)
    val noBrowser = stringResource(R.string.privacy_no_browser)
    ListItem(
            supportingContent = { Text(stringResource(R.string.nav_privacy_subtitle)) },
            trailingContent = { TrailingChevron() },
            modifier = Modifier.clickable {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                // resolveActivity lies under Android 11 package visibility; try and report.
                if (runCatching { context.startActivity(intent) }.isFailure) {
                    scope.launch { snacks.showSnackbar(noBrowser) }
                }
            }.heightIn(min = 64.dp)
    ) { Text(stringResource(R.string.nav_privacy)) }
}

@Composable
private fun TrailingChevron() {
    Text(
            "\u203A",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.clearAndSetSemantics {}
    )
}

/** Export/import the full pref snapshot through the system file picker. */
@Composable
private fun BackupRow(snacks: SnackbarHostState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val savedText = stringResource(R.string.backup_saved)
    val loadedText = stringResource(R.string.backup_loaded)
    val readErrorText = stringResource(R.string.backup_read_failed)
    val invalidErrorText = stringResource(R.string.backup_invalid)
    val writeErrorText = stringResource(R.string.backup_write_failed)
    val fileName = stringResource(R.string.backup_file_name)
    val undoText = stringResource(R.string.action_undo)
    var showImportConfirm by remember { mutableStateOf(false) }
    val exportLabel = stringResource(R.string.backup_export)
    val importLabel = stringResource(R.string.backup_import)

    val exportLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val json = SettingsBackup.serialize(MatrixDataStore.snapshot()).toByteArray()
                val out = context.contentResolver.openOutputStream(uri)
                        ?: throw IOException("null output stream")
                out.use { it.write(json) }
                snacks.showSnackbar(savedText)
            } catch (_: Exception) {
                snacks.showSnackbar(writeErrorText)
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val raw = try {
                context.contentResolver.openInputStream(uri)?.use {
                    it.bufferedReader().readText()
                } ?: throw IOException("null input stream")
            } catch (_: Exception) {
                snacks.showSnackbar(readErrorText)
                return@launch
            }
            // parse throws before any write, so a bad file cannot apply half a map.
            val incoming = try {
                SettingsBackup.parse(raw)
            } catch (_: Exception) {
                snacks.showSnackbar(invalidErrorText)
                return@launch
            }
            val previous = MatrixDataStore.snapshot()
                    .mapNotNull { (key, value) -> value?.let { key to it } }
                    .toMap()
            MatrixDataStore.putAll(incoming)
            if (snacks.showSnackbar(loadedText, undoText) == SnackbarResult.ActionPerformed) {
                MatrixDataStore.putAll(previous)
            }
        }
    }

    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
        Column(modifier = Modifier.padding(12.dp)) {
            SectionHeading(stringResource(R.string.backup_heading))
            ActionGroup {
                clickableItem(
                        onClick = { exportLauncher.launch(fileName) },
                        label = exportLabel,
                        weight = 1f
                )
                clickableItem(
                        onClick = { showImportConfirm = true },
                        label = importLabel,
                        weight = 1f
                )
            }
        }
    }

    if (showImportConfirm) {
        AlertDialog(
                onDismissRequest = { showImportConfirm = false },
                title = { Text(stringResource(R.string.backup_import_confirm_title)) },
                text = { Text(stringResource(R.string.backup_import_confirm_text)) },
                confirmButton = {
                    TextButton(
                            onClick = {
                                showImportConfirm = false
                                importLauncher.launch(arrayOf("application/json", "text/plain"))
                            }
                    ) { Text(importLabel) }
                },
                dismissButton = {
                    TextButton(onClick = { showImportConfirm = false }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
        )
    }
}

@Composable
private fun NavRow(title: String, subtitle: String, onClick: () -> Unit) {
    ListItem(
            supportingContent = { Text(subtitle) },
            trailingContent = { TrailingChevron() },
            modifier = Modifier.clickable(onClick = onClick).heightIn(min = 64.dp)
    ) { Text(title) }
}

/** Per-screen active state; API < 34 returns null for an unknown lock screen. */
private data class WallpaperState(
        val rainHome: Boolean?,
        val rainLock: Boolean?,
        val xmbHome: Boolean?,
        val xmbLock: Boolean?
)

private data class WallpaperStatus(
        val rainActive: Boolean,
        val xmbActive: Boolean,
        val active: Boolean,
        val current: Int,
        val stored: Int,
        val dismissed: Int,
        val lockUnknown: Boolean
)

/**
 * Wallpaper state is sampled on resume only (the system picker is a separate
 * task). It is not keyed on `prefsTick`: PackageManager/WallpaperManager IPC
 * inside every pref write would run once per slider frame.
 *
 * First launch with an active wallpaper (upgrade from a build predating this
 * tracking, or set via the system picker) adopts the installed version instead
 * of nagging once for no reason.
 */
@Composable
private fun rememberWallpaperStatus(resumed: Boolean, xmbSupported: Boolean): WallpaperStatus {
    val context = LocalContext.current
    val current = remember { currentVersionCode(context) }
    val state = remember(resumed) {
        val rain = ComponentName(context, MatrixWallpaperService::class.java)
        val xmb = ComponentName(context.packageName, XMB_WALLPAPER_CLASS)
        WallpaperState(
                rainHome = isWallpaperActive(context, WallpaperManager.FLAG_SYSTEM, rain),
                rainLock = isWallpaperActive(context, WallpaperManager.FLAG_LOCK, rain),
                xmbHome = isWallpaperActive(context, WallpaperManager.FLAG_SYSTEM, xmb),
                xmbLock = isWallpaperActive(context, WallpaperManager.FLAG_LOCK, xmb)
        )
    }
    val rainActive = state.rainHome == true || state.rainLock == true
    val xmbActive = state.xmbHome == true || state.xmbLock == true
    val active = rainActive || xmbActive
    LaunchedEffect(active, current) {
        if (active && MatrixDataStore.getInt(AppPrefs.LAST_APPLIED_VERSION, -1) == -1) {
            MatrixDataStore.putInt(AppPrefs.LAST_APPLIED_VERSION, current)
        }
    }
    val rawStored = MatrixDataStore.getInt(AppPrefs.LAST_APPLIED_VERSION, -1)
    val stored = if (active && rawStored == -1) current else rawStored
    val dismissed = MatrixDataStore.getInt(AppPrefs.UPDATE_PROMPT_DISMISSED, -1)
    return WallpaperStatus(
            rainActive = rainActive,
            xmbActive = xmbActive,
            active = active,
            current = current,
            stored = stored,
            dismissed = dismissed,
            lockUnknown = state.rainLock == null || (xmbSupported && state.xmbLock == null)
    )
}

@Composable
private fun FullSetup(
        status: WallpaperStatus,
        xmbSupported: Boolean
) {
    Column(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
        SectionHeading(stringResource(R.string.setup_heading))
        StatusCard(
                text = stringResource(
                        if (xmbSupported) R.string.setup_instructions_both
                        else R.string.setup_instructions_rain
                )
        )
        EngineCards(status = status, xmbSupported = xmbSupported)
        if (!xmbSupported) {
            StatusCard(text = stringResource(R.string.xmb_unsupported))
        }
        if (status.lockUnknown) {
            StatusCard(text = stringResource(R.string.setup_screen_unknown))
        }
    }
}

@Composable
private fun CompactSetup(status: WallpaperStatus, xmbSupported: Boolean) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val summary = when {
        status.rainActive && status.xmbActive -> stringResource(R.string.setup_active_both)
        status.xmbActive -> stringResource(R.string.setup_active_xmb)
        else -> stringResource(R.string.setup_active_rain)
    }
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                    summary,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { expanded = !expanded }) {
                Text(
                        stringResource(
                                if (expanded) R.string.action_hide_setup
                                else R.string.action_change_wallpaper
                        )
                )
            }
        }
        if (expanded) {
            EngineCards(status = status, xmbSupported = xmbSupported)
            if (!xmbSupported) {
                StatusCard(text = stringResource(R.string.xmb_unsupported))
            }
            if (status.lockUnknown) {
                StatusCard(text = stringResource(R.string.setup_screen_unknown))
            }
        }
    }
}

@Composable
private fun UpdatePromptCard(status: WallpaperStatus, current: Int) {
    val text = when {
        status.rainActive && status.xmbActive ->
            stringResource(R.string.setup_update_prompt_both, current)
        status.xmbActive ->
            stringResource(R.string.setup_update_prompt_xmb, current)
        else ->
            stringResource(R.string.setup_update_prompt_rain, current)
    }
    StatusCard(
            text = text,
            dismissLabel = stringResource(R.string.action_later),
            onDismiss = { MatrixDataStore.putInt(AppPrefs.UPDATE_PROMPT_DISMISSED, current) }
    )
}

/** Explicit completion check after the system picker; cancelling never marks applied. */
@Composable
private fun ApplyConfirmCard(pendingEngine: String, current: Int) {
    val engineName = stringResource(
            if (pendingEngine == AppPrefs.ENGINE_XMB) R.string.title_xmb else R.string.title_rain
    )
    Card(
            colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
            ),
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                    stringResource(R.string.setup_apply_confirm, engineName, current),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                        onClick = {
                            MatrixDataStore.putString(AppPrefs.PENDING_PICKER_ENGINE, "")
                        }
                ) { Text(stringResource(R.string.action_not_yet)) }
                TextButton(
                        onClick = {
                            MatrixDataStore.putAll(
                                    linkedMapOf(
                                            AppPrefs.LAST_APPLIED_VERSION to current,
                                            AppPrefs.PENDING_PICKER_ENGINE to ""
                                    )
                            )
                        }
                ) { Text(stringResource(R.string.action_yes_applied)) }
            }
        }
    }
}

@Composable
private fun EngineCards(status: WallpaperStatus, xmbSupported: Boolean) {
    val context = LocalContext.current
    EngineRow(
            title = stringResource(R.string.title_rain),
            status = if (status.rainActive) stringResource(R.string.setup_rain_active) else null,
            buttonLabel = stringResource(R.string.action_set_rain_wallpaper),
            onClick = {
                launchPicker(context, AppPrefs.ENGINE_RAIN) { setRainWallpaper(context) }
            }
    )
    if (xmbSupported) {
        EngineRow(
                title = stringResource(R.string.title_xmb),
                status = if (status.xmbActive) stringResource(R.string.setup_xmb_active) else null,
                buttonLabel = stringResource(R.string.action_set_xmb_wallpaper),
                onClick = {
                    launchPicker(context, AppPrefs.ENGINE_XMB) { setXmbWallpaper(context) }
                }
        )
    }
}

/**
 * Mark the picker launch as pending and open the system picker. Completion is
 * recorded only after the user explicitly confirms it in [ApplyConfirmCard];
 * a cancelled picker therefore never suppresses the update prompt.
 */
private fun launchPicker(context: Context, engine: String, launch: () -> Unit) {
    MatrixDataStore.putString(AppPrefs.PENDING_PICKER_ENGINE, engine)
    launch()
}

/** One engine's status and picker button. */
@Composable
private fun EngineRow(
        title: String,
        status: String?,
        buttonLabel: String,
        onClick: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (status != null) {
                Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Button(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
                Text(buttonLabel)
            }
        }
    }
}

@Composable
private fun StatusCard(text: String, dismissLabel: String? = null, onDismiss: () -> Unit = {}) {
    Card(
            colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
            ),
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (dismissLabel != null) {
                Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text(dismissLabel) }
                }
            }
        }
    }
}
