// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutsRepoTest {

    @Test fun roundTripPreservesEveryField() {
        val layouts = listOf(
            LayoutSnapshot(
                "Night",
                mapOf("hud" to true, "el_ram" to false),
                mapOf("hudX" to 30, "hudPos" to 70, "hudScale" to 120),
                "N\"1"
            )
        )
        assertEquals(layouts, LayoutsRepo.load(LayoutsRepo.serialize(layouts)))
    }

    @Test fun legacyShapeWithoutDynamicLoads() {
        val raw = """[{"name":"Old","hud":true,"hudX":25,"title":"OLD"}]"""
        val loaded = LayoutsRepo.load(raw)
        assertEquals(1, loaded.size)
        assertEquals(mapOf("hud" to true, "hudX" to 25), loaded[0].bools + loaded[0].ints)
    }

    @Test fun unknownFieldsAreKept() {
        val raw = """[{"name":"A","futureFlag":true,"futureInt":7,"title":"T"}]"""
        val loaded = LayoutsRepo.load(raw).single()
        assertTrue(loaded.bools.containsKey("futureFlag"))
        assertTrue(loaded.ints.containsKey("futureInt"))
        assertEquals(raw, LayoutsRepo.serialize(listOf(loaded)))
    }

    @Test fun malformedShapesLoadAsEmpty() {
        assertEquals(0, LayoutsRepo.load("{}").size)
        assertEquals(0, LayoutsRepo.load("[1,2,3]").size)
        assertEquals(0, LayoutsRepo.load("[{\"name\":\"A\"}] trailing").size)
    }

    @Test fun escapesSurviveRoundTrip() {
        val s = LayoutSnapshot("a\tb\nc", emptyMap(), emptyMap(), "quote \" and backslash \\")
        assertEquals(listOf(s), LayoutsRepo.load(LayoutsRepo.serialize(listOf(s))))
    }
}
