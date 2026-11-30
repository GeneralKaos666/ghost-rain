// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

/**
 * Placement of the HUD panel inside a surface, shared by the wallpaper engine
 * and the Compose preview so both clamp the panel identically.
 *
 * The geometry is expressed in the surface's own pixels. The preview computes
 * it in virtual-screen pixels and maps it through its fit-and-scale transform.
 */
object HudLayout {

    /** Resolved panel rectangle plus the baseline of its first text line. */
    data class Placement(
            val centerX: Float,
            val panelLeft: Float,
            val panelTop: Float,
            val panelWidth: Float,
            val panelHeight: Float,
            val firstBaseline: Float,
            val lineHeight: Float
    )

    /**
     * HUD text size in surface pixels. The wallpaper engine and the Settings
     * preview both call this, so the glyph size follows the rain font size in
     * both places (a base 13dp cell scaled by 1.05, the user's font-size
     * multiplier, and the user's HUD scale).
     */
    fun hudTextSize(density: Float, fontSizeMul: Float, hudScale: Float): Float =
            density * 13f * fontSizeMul * 1.05f * hudScale

    /**
     * Place a panel of [textWidth] across [lineCount] lines of [textSize]
     * inside a [surfaceW] x [surfaceH] surface, anchored by the 0..1 fractions
     * [uX] and [uPos].
     *
     * A panel wider or taller than the surface is pinned to the surface edge
     * instead of being centred outside it.
     */
    fun place(
            surfaceW: Float,
            surfaceH: Float,
            textWidth: Float,
            lineCount: Int,
            textSize: Float,
            uX: Float,
            uPos: Float
    ): Placement {
        val padX = textSize
        val padY = textSize * 0.6f
        val lineHeight = textSize * 1.35f
        if (lineCount <= 0) {
            return Placement(
                    centerX = 0f,
                    panelLeft = 0f,
                    panelTop = 0f,
                    panelWidth = 0f,
                    panelHeight = 0f,
                    firstBaseline = 0f,
                    lineHeight = lineHeight
            )
        }

        val panelWidth = minOf(textWidth + 2 * padX, surfaceW)
        val panelHeight = lineCount * lineHeight + 2 * padY
        val halfWidth = panelWidth / 2f
        val maxCenter = surfaceW - halfWidth
        val centerX = (uX * surfaceW).coerceIn(halfWidth, maxOf(halfWidth, maxCenter))

        val panelTop = if (panelHeight + 2 * padY <= surfaceH) {
            val desired = uPos * surfaceH - panelHeight / 2f
            desired.coerceIn(padY, surfaceH - panelHeight - padY)
        } else {
            0f
        }

        return Placement(
                centerX = centerX,
                panelLeft = centerX - halfWidth,
                panelTop = panelTop,
                panelWidth = panelWidth,
                panelHeight = panelHeight,
                // Keeps the engine's long-standing line-box offset (the
                // preview previously used a different one): blockTop + lh*0.8.
                firstBaseline = panelTop + padY + lineHeight * 0.8f,
                lineHeight = lineHeight
        )
    }
}
