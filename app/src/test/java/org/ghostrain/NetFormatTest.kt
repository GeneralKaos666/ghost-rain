// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class NetFormatTest {

    @Test fun prettyV6KeepsFirstAndLastTwoGroups() {
        assertEquals(
            "2607:fb90:..:5678:9abc",
            NetFormat.prettyV6("2607:fb90:0000:0000:0000:0000:5678:9abc")
        )
    }

    @Test fun prettyV6HandlesCompressedForm() {
        assertEquals("fe80:1:..:6:7", NetFormat.prettyV6("fe80:1::6:7"))
    }

    @Test fun prettyV6LeavesUnparsableInput() {
        assertEquals("bogus", NetFormat.prettyV6("bogus"))
    }

    @Test fun expandV6StripsZoneAndLeadingZeros() {
        assertArrayEquals(
            arrayOf("fe80", "0", "0", "0", "0", "0", "0", "1"),
            NetFormat.expandV6("fe80::1%wlan0")
        )
    }

    @Test fun prefersWifiV4OverCellV4() {
        val picked = NetFormat.pickAddress(
            listOf(
                NetFormat.AddrCandidate(NetFormat.TransportKind.CELL, "10.0.0.2", false),
                NetFormat.AddrCandidate(NetFormat.TransportKind.WIFI, "192.168.1.5", false)
            )
        ) { null }
        assertEquals("192.168.1.5", picked)
    }

    @Test fun v4WinsOverV6AcrossTransports() {
        val picked = NetFormat.pickAddress(
            listOf(
                NetFormat.AddrCandidate(NetFormat.TransportKind.WIFI, "fe80::1", true),
                NetFormat.AddrCandidate(NetFormat.TransportKind.CELL, "10.0.0.2", false)
            )
        ) { null }
        assertEquals("10.0.0.2", picked)
    }

    @Test fun fallsBackWhenNoCandidate() {
        assertEquals("9.9.9.9", NetFormat.pickAddress(emptyList()) { "9.9.9.9" })
    }
}
