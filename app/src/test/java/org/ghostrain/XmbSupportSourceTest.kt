// SPDX-License-Identifier: GPL-3.0-or-later

package org.ghostrain

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class XmbSupportSourceTest {
    private val src = File("src/main/java/org/ghostrain/XmbSupport.kt").readText()

    @Test fun `probe timeout retries without persisting unsupported`() {
        val start = src.indexOf("val timeout =").also {
            check(it >= 0) { "Missing timeout runnable" }
        }
        val end = src.indexOf("if (canProbe)", start).also {
            check(it > start) { "Missing scheduled timeout" }
        }
        val timeout = src.substring(start, end)
        assertTrue(timeout.contains("retryProbe()"))
        assertFalse(timeout.contains("settle(false)"))
    }

    @Test fun `only an explicit boolean probe result settles support`() {
        assertTrue(src.contains("\"false\" -> settle(false)"))
        assertTrue(src.contains("\"true\" -> settle(true)"))
        assertFalse(src.contains("settle(result == \"true\")"))
    }
}
