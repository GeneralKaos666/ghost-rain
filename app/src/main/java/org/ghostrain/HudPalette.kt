// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

/**
 * HUD paint colors: the legacy green pair, or the caller-supplied system
 * palette when "Match system color" is on. Toggle OFF always returns the
 * legacy pair, so output stays byte-identical to previous builds.
 */
object HudPalette {

    /** Legacy HUD colors, used whenever the dynamic toggle is OFF. */
    const val LEGACY_TEXT_COLOR = 0xFF00FF66.toInt()
    const val LEGACY_PANEL_COLOR = 0xC8000A00.toInt()

    /** Resolved HUD paint colors. */
    data class HudColors(val text: Int, val panel: Int)

    /**
     * Resolve HUD colors: toggle OFF always returns the legacy pair
     * (byte-identical output), toggle ON returns the Material You palette
     * colors supplied by the caller (engine system-accent lookup, Compose
     * `MaterialTheme.colorScheme` in the preview).
     */
    fun colors(dynamic: Boolean, systemText: Int, systemPanel: Int): HudColors =
            if (dynamic) HudColors(systemText, systemPanel)
            else HudColors(LEGACY_TEXT_COLOR, LEGACY_PANEL_COLOR)
}
