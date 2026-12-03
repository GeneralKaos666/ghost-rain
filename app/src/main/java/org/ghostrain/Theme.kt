// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/**
 * Ghost Rain theme: Material You dynamic colors taken from the system
 * wallpaper (minSdk 31, so no baseline fallback is reachable), wrapped in the
 * expressive theme so shapes and motion follow Material 3 Expressive.
 */
@Composable
fun GhostRainTheme(
        darkTheme: Boolean = isSystemInDarkTheme(),
        content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val scheme =
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    MaterialExpressiveTheme(
            colorScheme = scheme,
            motionScheme = MotionScheme.expressive(),
            content = content
    )
}
