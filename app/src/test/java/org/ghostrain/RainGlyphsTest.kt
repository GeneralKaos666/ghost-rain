// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import org.junit.Assert.assertEquals
import org.junit.Test

class RainGlyphsTest {

    @Test fun noFlagsProducesEmptyPool() {
        assertEquals(0, RainGlyphs.pool(false, false, false, false).size)
    }

    @Test fun digitsKeepTheirCategoryWeight() {
        val pool = RainGlyphs.pool(false, true, false, false)
        assertEquals(25_000, pool.size)
        assertEquals(2_500, pool.count { it == '0' })
    }

    @Test fun katakanaKeepTheirCategoryWeight() {
        val pool = RainGlyphs.pool(true, false, false, false)
        assertEquals(40_006, pool.size)
        assertEquals(482, pool.count { it == 0x30A1.toChar() })
    }

    @Test fun latinOnlyPoolKeepsEveryGlyph() {
        val pool = RainGlyphs.pool(false, false, true, false)
        assertEquals(22_992, pool.size)
        assertEquals(958, pool.count { it == 'A' })
    }

    @Test fun allFlagsProduceFullWeightedPool() {
        assertEquals(99_998, RainGlyphs.pool(true, true, true, true).size)
    }
}
