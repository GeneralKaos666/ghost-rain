// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@Composable
internal fun MainScreen(
        prefsTick: Int,
        resumed: Boolean,
        onChanged: () -> Unit,
        onOpen: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        SetupCard(resumed, onChanged = onChanged)
        PreviewBridge(
                animating = resumed,
                snapshotVersion = prefsTick,
                modifier = Modifier
        )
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
    }
}

@Composable
private fun NavRow(title: String, subtitle: String, onClick: () -> Unit) {
    ListItem(
            headlineContent = { Text(title) },
            supportingContent = { Text(subtitle) },
            trailingContent = { Text("\u203A", style = MaterialTheme.typography.headlineSmall) },
            modifier = Modifier.clickable(onClick = onClick).heightIn(min = 64.dp)
    )
}

/**
 * Status card + wallpaper button. Three states, same `lastAppliedVersion` /
 * `updatePromptDismissed` semantics as the legacy banner:
 * - wallpaper not active -> setup instructions;
 * - active + version changed (and not dismissed for this version) -> update
 *   prompt with a Later-dismiss;
 * - active + versions match -> no card (button still shown below).
 */
@Composable
private fun SetupCard(
        resumed: Boolean,
        onChanged: () -> Unit
) {
    val context = LocalContext.current
    // The installed version cannot change while this process lives, and the
    // wallpaper state only changes when the activity resumes (the system
    // picker is a separate task). Neither may be keyed on `prefsTick`: that
    // would put PackageManager/WallpaperManager IPC inside every pref write,
    // i.e. once per slider frame.
    val current = remember { currentVersionCode(context) }
    val active = remember(resumed) { isOurWallpaperActive(context) }
    // First launch with the wallpaper already set (upgrade from a build that
    // predates this tracking, or set via the system picker): assume the running
    // build is current instead of nagging once for no reason.
    LaunchedEffect(active, current) {
        if (active && MatrixDataStore.getInt("lastAppliedVersion", -1) == -1) {
            MatrixDataStore.putInt("lastAppliedVersion", current)
            onChanged()
        }
    }
    val rawStored = MatrixDataStore.getInt("lastAppliedVersion", -1)
    val stored = if (active && rawStored == -1) current else rawStored
    val dismissed = MatrixDataStore.getInt("updatePromptDismissed", -1)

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
                        MatrixDataStore.putInt("updatePromptDismissed", current)
                        onChanged()
                    }
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Button(
                onClick = {
                    // Optimistically record the version being applied: the
                    // system picker gives no completion signal, so a cancelled
                    // picker behaves like tapping "Later" (prompt suppressed
                    // until the next version bump).
                    MatrixDataStore.putInt("lastAppliedVersion", currentVersionCode(context))
                    setWallpaper(context)
                    onChanged()
                },
                modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.action_set_wallpaper))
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
