// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import org.junit.Assert.assertEquals
import org.junit.Test

class RainGeometryTest {

    @Test fun cellSizeFollowsDensityAndFontScale() {
        assertEquals(26f, RainGeometry.cellSize(2f, 1f), 0.001f)
        assertEquals(39f, RainGeometry.cellSize(2f, 1.5f), 0.001f)
    }

    @Test fun columnCountRoundsAndNeverDropsBelowOne() {
        assertEquals(10, RainGeometry.columns(260, 26f))
        assertEquals(1, RainGeometry.columns(1, 100f))
    }

    @Test fun rescaleKeepsPositionAcrossCellChanges() {
        assertEquals(200f, RainGeometry.rescale(100f, 10f, 20f), 0.001f)
        assertEquals(50f, RainGeometry.rescale(100f, 20f, 10f), 0.001f)
    }

    @Test fun rescaleWithNoOldCellIsIdentity() {
        assertEquals(100f, RainGeometry.rescale(100f, 0f, 20f), 0.001f)
    }
}
