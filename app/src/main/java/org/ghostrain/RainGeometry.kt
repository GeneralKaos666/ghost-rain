// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import kotlin.math.roundToInt

/** Pure geometry for the rain renderer, shared by engine and preview. */
object RainGeometry {

    /** Height and horizontal spacing of one glyph cell, in pixels. */
    fun cellSize(density: Float, fontSizeMul: Float): Float = density * 13f * fontSizeMul

    /** Number of columns that fit [width] at [cell] spacing; never zero. */
    fun columns(width: Int, cell: Float): Int = maxOf(1, (width / cell).roundToInt())

    /**
     * Convert a pixel position/speed from one cell size to another. With no
     * prior cell size there is nothing to convert, so the value is returned
     * unchanged.
     */
    fun rescale(value: Float, oldCell: Float, newCell: Float): Float =
            if (oldCell <= 0f) value else value * newCell / oldCell
}
