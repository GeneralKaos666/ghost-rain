// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HudLayoutTest {

    @Test fun centersAtHalfByDefault() {
        val p = HudLayout.place(1000f, 2000f, 600f, 7, 30f, 0.5f, 0.5f)
        assertEquals(500f, p.centerX, 0.01f)
        assertEquals(1000f, p.panelTop + p.panelHeight / 2, 0.01f)
    }

    @Test fun panelWiderThanSurfaceStaysOnScreen() {
        val p = HudLayout.place(320f, 640f, 900f, 4, 40f, 0.5f, 0.5f)
        assertTrue(p.panelLeft >= 0f)
        assertTrue(p.panelLeft + p.panelWidth <= 320f + 0.01f)
    }

    @Test fun panelTallerThanSurfaceIsPinnedToTop() {
        val p = HudLayout.place(1000f, 200f, 400f, 20, 40f, 0.5f, 0.5f)
        assertTrue(p.panelTop >= 0f)
    }

    @Test fun extremePositionFractionsStayInsideSurface() {
        for (u in listOf(0f, 1f)) {
            val p = HudLayout.place(1000f, 2000f, 600f, 7, 30f, u, u)
            assertTrue(p.centerX - p.panelWidth / 2 >= -0.01f)
            assertTrue(p.centerX + p.panelWidth / 2 <= 1000f + 0.01f)
        }
    }

    @Test fun firstBaselineKeepsTheEngineLineBoxOffset() {
        val p = HudLayout.place(1000f, 2000f, 600f, 7, 30f, 0.5f, 0.5f)
        // Old engine: blockTop + lineHeight * 0.8, where blockTop = panelTop + padY.
        assertEquals(p.panelTop + 30f * 0.6f + 30f * 1.35f * 0.8f, p.firstBaseline, 0.01f)
    }

    @Test fun hudTextSizeScalesWithFontSize() {
        val normal = HudLayout.hudTextSize(2f, 1f, 1f)
        assertEquals(normal * 2f, HudLayout.hudTextSize(2f, 2f, 1f), 0.001f)
    }

    @Test fun hudTextSizeMatchesDensityAndScale() {
        assertEquals(2f * 13f * 1.5f * 1.05f * 1.2f, HudLayout.hudTextSize(2f, 1.5f, 1.2f), 0.001f)
    }

    @Test fun emptyHudProducesZeroSizedPanel() {
        val p = HudLayout.place(1000f, 2000f, 0f, 0, 30f, 0.5f, 0.5f)
        assertEquals(0f, p.panelHeight, 0.01f)
    }
}
