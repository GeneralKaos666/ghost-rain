// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import android.app.Activity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController

internal const val SCREEN_MAIN = "main"
internal const val SCREEN_HUD = "hud"
internal const val SCREEN_RAIN = "rain"
internal const val SCREEN_XMB = "xmb"

/** Max content width on larger windows, so rows never stretch edge to edge. */
private val MEDIUM_MAX_WIDTH = 600.dp
private val EXPANDED_MAX_WIDTH = 720.dp

/**
 * Compose settings host: single config (no HOME/LOCK split), one screen at a
 * time on a [NavHost] — a main menu plus HUD / Rain / XMB detail screens.
 *
 * Navigation is the single source of truth for "which screen": the back
 * button, the system back gesture (with predictive back) and the top bar
 * back action all pop the same back stack. Every route is top-level, so
 * navigating between detail screens never stacks duplicates.
 *
 * The Rain and HUD detail screens each host the live [PreviewBridge] at the
 * top so tweaks give instant feedback. The HUD screen also hosts [LayoutsRow]
 * (layouts snapshot HUD prefs). Only one screen composes at a time, so only one
 * [RainPreview] frame loop runs.
 *
 * Adaptive: content is capped at [MEDIUM_MAX_WIDTH] / [EXPANDED_MAX_WIDTH] and
 * centered once the window leaves the compact width class.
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
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3WindowSizeClassApi::class)
@Composable
fun SettingsScreen() {
    val nav = rememberNavController()
    val backStackEntry by nav.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route ?: SCREEN_MAIN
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
    val activity = LocalContext.current as? Activity
    val maxContentWidth: Dp? = if (activity == null) {
        null
    } else {
        when (calculateWindowSizeClass(activity).widthSizeClass) {
            WindowWidthSizeClass.Compact -> null
            WindowWidthSizeClass.Medium -> MEDIUM_MAX_WIDTH
            else -> EXPANDED_MAX_WIDTH
        }
    }

    Scaffold(
            topBar = {
                TopAppBar(
                        title = {
                            Text(stringResource(
                                    when (route) {
                                        SCREEN_HUD -> R.string.title_hud
                                        SCREEN_RAIN -> R.string.title_rain
                                        SCREEN_XMB -> R.string.title_xmb
                                        else -> R.string.title_main
                                    }
                            ))
                        },
                        navigationIcon = {
                            if (route != SCREEN_MAIN) {
                                IconButton(onClick = { nav.navigateUp() }) {
                                    Icon(
                                            painter = painterResource(R.drawable.ic_arrow_back),
                                            contentDescription = stringResource(R.string.action_back)
                                    )
                                }
                            }
                        }
                )
            },
            snackbarHost = { SnackbarHost(snacks) }
    ) { padding ->
        Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.TopCenter
        ) {
            NavHost(
                    navController = nav,
                    startDestination = SCREEN_MAIN,
                    modifier = if (maxContentWidth == null) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier.fillMaxHeight().width(maxContentWidth)
                    }
            ) {
                composable(SCREEN_MAIN) {
                    MainScreen(
                            prefsTick = prefsTick,
                            resumed = resumed,
                            snacks = snacks,
                            onOpen = { destination ->
                                // Every route is top-level: no duplicate entries.
                                nav.navigate(destination) { launchSingleTop = true }
                            }
                    )
                }
                composable(SCREEN_HUD) {
                    DetailScreen {
                        HudSection(
                                animating = resumed,
                                snapshotVersion = prefsTick,
                                snacks = snacks,
                                currentLayout = currentLayout,
                                onLayoutChange = { currentLayout = it }
                        )
                    }
                }
                composable(SCREEN_RAIN) {
                    DetailScreen {
                        RainSection(
                                animating = resumed,
                                snapshotVersion = prefsTick,
                                snacks = snacks
                        )
                    }
                }
                composable(SCREEN_XMB) {
                    DetailScreen {
                        XmbSection(animating = resumed, snapshotVersion = prefsTick)
                    }
                }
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
