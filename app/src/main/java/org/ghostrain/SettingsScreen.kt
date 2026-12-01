// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

internal const val SCREEN_MAIN = "main"
internal const val SCREEN_HUD = "hud"
internal const val SCREEN_RAIN = "rain"
internal const val SCREEN_XMB = "xmb"

/**
 * Compose settings host: single config (no HOME/LOCK split), one screen at a
 * time — a main menu plus HUD / Rain / XMB detail screens.
 *
 * The main menu hosts the live [PreviewBridge]; HUD and Rain detail screens
 * each repeat the preview at the top so tweaks give instant feedback. The HUD
 * screen also hosts [LayoutsRow] (layouts snapshot HUD prefs). Only one
 * screen composes at a time, so only one [RainPreview] frame loop runs.
 *
 * Restoration notes (legacy `SettingsActivity` behavior, kept verbatim):
 * - The SET button writes `lastAppliedVersion` optimistically before launching
 *   the picker (the system gives no completion signal; a cancelled picker
 *   behaves like tapping "Later").
 * - The status card shows setup instructions until Ghost Rain is the active
 *   wallpaper, then a one-tap update prompt after a version bump (dismissable
 *   per version via `updatePromptDismissed`), then nothing.
 * - Layouts round-trip the same `layouts` JSON via [LayoutsRepo].
 *
 * The rain preview loop runs while its host screen is open and the
 * activity is resumed.
 *
 * Refresh notes: [prefsTick] is read in this body (passed as
 * `snapshotVersion` below), so any pref write recomposes the whole screen —
 * slider thumbs/labels follow drags instantly. Detail screens are plain
 * scrollable Columns (no lazy item scopes), so there is no stale-scope class
 * of bug here.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen() {
    var screen by rememberSaveable { mutableStateOf(SCREEN_MAIN) }
    // Which named layout the layouts row shows as loaded. Hoisted here (not in
    // LayoutsRow) so the HUD Reset — a different screen — can clear the label,
    // exactly like legacy resetHud cleared currentLayout.
    var currentLayout by rememberSaveable { mutableStateOf<String?>(null) }
    // Bumped on any pref write (controls, layout ops) and on lifecycle resume
    // (returning from the system wallpaper picker may have changed
    // wallpaper-active state), so the whole screen recomputes.
    var prefsTick by remember { mutableIntStateOf(0) }
    var resumed by remember { mutableStateOf(true) }
    // LocalLifecycleOwner moved to the lifecycle-runtime-compose artifact; the
    // platform import still works, so suppress instead of adding a dependency.
    @Suppress("DEPRECATION")
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        // Repo change listener: any write recomposes (same role the
        // SharedPreferences listener had — DataStore is now the store).
        val repoListener: (String?) -> Unit = { prefsTick++ }
        MatrixDataStore.addOnChangeListener(repoListener)
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    resumed = true
                    prefsTick++
                }
                Lifecycle.Event.ON_PAUSE -> resumed = false
                else -> Unit
            }
        }
        lifecycle.addObserver(lifecycleObserver)
        onDispose {
            MatrixDataStore.removeOnChangeListener(repoListener)
            lifecycle.removeObserver(lifecycleObserver)
        }
    }
    val snacks = remember { SnackbarHostState() }
    // Legacy saves may still hold "display" (removed screen): fall back to main.
    val effectiveScreen = when (screen) {
        SCREEN_HUD, SCREEN_RAIN, SCREEN_XMB -> screen
        else -> SCREEN_MAIN
    }

    BackHandler(enabled = effectiveScreen != SCREEN_MAIN) { screen = SCREEN_MAIN }

    Scaffold(
            topBar = {
                TopAppBar(
                        title = {
                            Text(stringResource(
                                    when (effectiveScreen) {
                                        SCREEN_HUD -> R.string.title_hud
                                        SCREEN_RAIN -> R.string.title_rain
                                        SCREEN_XMB -> R.string.title_xmb
                                        else -> R.string.title_main
                                    }
                            ))
                        },
                        navigationIcon = {
                            if (effectiveScreen != SCREEN_MAIN) {
                                TextButton(onClick = { screen = SCREEN_MAIN }) {
                                    Text(stringResource(R.string.action_back))
                                }
                            }
                        }
                )
            },
            snackbarHost = { SnackbarHost(snacks) }
    ) { padding ->
        Column(
                modifier = Modifier.fillMaxSize().padding(padding)
        ) {
            when (effectiveScreen) {
                SCREEN_HUD -> DetailScreen {
                    HudSection(
                            animating = resumed,
                            snapshotVersion = prefsTick,
                            snacks = snacks,
                            currentLayout = currentLayout,
                            onLayoutChange = { currentLayout = it }
                    )
                }
                SCREEN_RAIN -> DetailScreen {
                    RainSection(
                            animating = resumed,
                            snapshotVersion = prefsTick,
                            snacks = snacks
                    )
                }
                SCREEN_XMB -> DetailScreen {
                    XmbSection(animating = resumed, snapshotVersion = prefsTick)
                }
                else -> MainScreen(
                        prefsTick = prefsTick,
                        resumed = resumed,
                        snacks = snacks,
                        onOpen = { screen = it }
                )
            }
        }
    }
}

/** Plain scrollable detail column: one composition scope, no lazy staleness. */
@Composable
private fun DetailScreen(content: @Composable ColumnScope.() -> Unit) {
    Column(
            modifier = Modifier.fillMaxSize()
                    .verticalScroll(rememberScrollState())
    ) {
        content()
    }
}

/** Main menu: status/setup, live preview, plus HUD/Rain/XMB entries. */
