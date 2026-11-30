// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProcStatsTest {

    private val meminfo = sequenceOf(
        "MemTotal:        7812345 kB",
        "MemFree:          123456 kB",
        "AnonPages:        987654 kB",
        "Buffers:           12345 kB"
    )

    @Test fun parsesMemTotalAndAnonPages() {
        assertArrayEquals(longArrayOf(7812345L, 987654L), ProcStats.parseMeminfo(meminfo))
    }

    @Test fun missingAnonPagesIsNull() {
        assertNull(ProcStats.parseMeminfo(sequenceOf("MemTotal: 10 kB")))
    }

    @Test fun parsesCpuLine() {
        assertEquals(ProcStats.CpuSample(idle = 40, total = 150), ProcStats.parseCpuLine("cpu  10 20 30 40 50"))
    }

    @Test fun rejectsNonCpuLine() {
        assertNull(ProcStats.parseCpuLine("intr 1 2 3"))
    }

    @Test fun cpuPercentFromDelta() {
        val prev = ProcStats.CpuSample(idle = 100, total = 200)
        val cur = ProcStats.CpuSample(idle = 120, total = 300)
        assertEquals(80, ProcStats.cpuPercent(prev, cur))
    }

    @Test fun cpuPercentWithoutPreviousSampleIsMinusOne() {
        assertEquals(-1, ProcStats.cpuPercent(null, ProcStats.CpuSample(1, 2)))
    }

    @Test fun barRendersEightCells() {
        assertEquals("[\u00B7\u00B7\u00B7\u00B7\u00B7\u00B7\u00B7\u00B7]", ProcStats.bar(0))
        assertEquals("[########]", ProcStats.bar(100))
        assertEquals(10, ProcStats.bar(50).length)
    }

    @Test fun uptimeFormatsDaysAndHours() {
        assertEquals("3d 04:12", ProcStats.uptime(3L * 86400 + 4 * 3600 + 12 * 60))
        assertEquals("00:05", ProcStats.uptime(5 * 60))
    }

    @Test fun gibTruncates() {
        assertEquals(1L, ProcStats.gib(1024L * 1024L * 1024L + 5))
    }
}
