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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private const val XMB_WALLPAPER_CLASS = "org.ghostrain.XmbWallpaperService"

@Composable
internal fun MainScreen(
        prefsTick: Int,
        resumed: Boolean,
        snacks: SnackbarHostState,
        onOpen: (String) -> Unit
) {
    val xmbSupported = rememberXmbWebGl2Supported()
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        SetupCard(resumed = resumed, xmbSupported = xmbSupported)
        Spacer(modifier = Modifier.height(8.dp))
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
        BackupRow(snacks)
        PrivacyRow(snacks)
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
            modifier = Modifier.clickable {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                // resolveActivity lies under Android 11 package visibility; try and report.
                if (runCatching { context.startActivity(intent) }.isFailure) {
                    scope.launch { snacks.showSnackbar(noBrowser) }
                }
            }.heightIn(min = 64.dp)
    ) { Text(stringResource(R.string.nav_privacy)) }
}

/** Export/import the full pref snapshot through the system file picker. */
@Composable
private fun BackupRow(snacks: SnackbarHostState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val savedText = stringResource(R.string.backup_saved)
    val loadedText = stringResource(R.string.backup_loaded)
    val errorText = stringResource(R.string.backup_error)
    val fileName = stringResource(R.string.backup_file_name)
    val undoText = stringResource(R.string.action_undo)
    var showImportConfirm by remember { mutableStateOf(false) }
    val exportLabel = stringResource(R.string.backup_export)
    val importLabel = stringResource(R.string.backup_import)

    val exportLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.runBackup(snacks, savedText, errorText) {
            val json = SettingsBackup.serialize(MatrixDataStore.snapshot()).toByteArray()
            context.contentResolver.openOutputStream(uri)?.use { it.write(json) }
                    ?: error("null output stream")
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val raw = context.contentResolver.openInputStream(uri)?.use {
                    it.bufferedReader().readText()
                } ?: error("null input stream")
                // parse throws before any write, so a bad file cannot apply half a map.
                val incoming = SettingsBackup.parse(raw)
                val previous = MatrixDataStore.snapshot()
                        .mapNotNull { (key, value) -> value?.let { key to it } }
                        .toMap()
                MatrixDataStore.putAll(incoming)
                if (snacks.showSnackbar(loadedText, undoText) == SnackbarResult.ActionPerformed) {
                    MatrixDataStore.putAll(previous)
                }
            } catch (_: Exception) {
                snacks.showSnackbar(errorText)
            }
        }
    }

    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(stringResource(R.string.backup_heading), style = MaterialTheme.typography.titleMedium)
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

/** Show one result snackbar for a backup action, success or failure. */
private fun CoroutineScope.runBackup(
        snacks: SnackbarHostState,
        success: String,
        failure: String,
        action: () -> Unit
) {
    try {
        action()
        launch { snacks.showSnackbar(success) }
    } catch (_: Exception) {
        launch { snacks.showSnackbar(failure) }
    }
}

@Composable
private fun NavRow(title: String, subtitle: String, onClick: () -> Unit) {
    ListItem(
            supportingContent = { Text(subtitle) },
            trailingContent = {
                Text(
                        "\u203A",
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.clearAndSetSemantics {}
                )
            },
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

/**
 * Setup card with one row per engine. Three states, same `lastAppliedVersion` /
 * `updatePromptDismissed` semantics as the legacy banner:
 * - no Ghost Rain wallpaper active -> setup instructions;
 * - active + version changed (and not dismissed for this version) -> update
 *   prompt with a Later-dismiss;
 * - active + versions match -> no global card (both engine rows still shown).
 */
@Composable
private fun SetupCard(resumed: Boolean, xmbSupported: Boolean) {
    val context = LocalContext.current
    // The installed version cannot change while this process lives, and the
    // wallpaper state only changes when the activity resumes (the system
    // picker is a separate task). Neither may be keyed on `prefsTick`: that
    // would put PackageManager/WallpaperManager IPC inside every pref write,
    // i.e. once per slider frame.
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
    // First launch with the wallpaper already set (upgrade from a build that
    // predates this tracking, or set via the system picker): assume the running
    // build is current instead of nagging once for no reason.
    LaunchedEffect(active, current) {
        if (active && MatrixDataStore.getInt(AppPrefs.LAST_APPLIED_VERSION, -1) == -1) {
            MatrixDataStore.putInt(AppPrefs.LAST_APPLIED_VERSION, current)
        }
    }
    val rawStored = MatrixDataStore.getInt(AppPrefs.LAST_APPLIED_VERSION, -1)
    val stored = if (active && rawStored == -1) current else rawStored
    val dismissed = MatrixDataStore.getInt(AppPrefs.UPDATE_PROMPT_DISMISSED, -1)

    Column(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
        Text(stringResource(R.string.setup_heading), style = MaterialTheme.typography.titleMedium)
        when {
            !active -> StatusCard(
                    text = stringResource(R.string.setup_instructions)
            )
            stored != current && dismissed != current -> StatusCard(
                    text = stringResource(R.string.setup_update_prompt, current),
                    dismissLabel = stringResource(R.string.action_later),
                    onDismiss = {
                        MatrixDataStore.putInt(AppPrefs.UPDATE_PROMPT_DISMISSED, current)
                    }
            )
        }
        EngineRow(
                title = stringResource(R.string.title_rain),
                status = if (rainActive) stringResource(R.string.setup_rain_active) else null,
                buttonLabel = stringResource(R.string.action_set_rain_wallpaper),
                // Button only opens the picker; no silent apply is claimed.
                onClick = {
                    notePickerLaunch(context)
                    setRainWallpaper(context)
                }
        )
        if (xmbSupported) {
            EngineRow(
                    title = stringResource(R.string.title_xmb),
                    status = if (xmbActive) stringResource(R.string.setup_xmb_active) else null,
                    buttonLabel = stringResource(R.string.action_set_xmb_wallpaper),
                    onClick = {
                        notePickerLaunch(context)
                        setXmbWallpaper(context)
                    }
            )
        } else {
            StatusCard(text = stringResource(R.string.xmb_unsupported))
        }
        if (state.rainLock == null || (xmbSupported && state.xmbLock == null)) {
            StatusCard(text = stringResource(R.string.setup_screen_unknown))
        }
    }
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

/** Record the version before the picker opens, for the update prompt. */
private fun notePickerLaunch(context: Context) {
    // Optimistically record the version being applied: the
    // system picker gives no completion signal, so a cancelled
    // picker behaves like tapping "Later" (prompt suppressed
    // until the next version bump).
    MatrixDataStore.putInt(AppPrefs.LAST_APPLIED_VERSION, currentVersionCode(context))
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
