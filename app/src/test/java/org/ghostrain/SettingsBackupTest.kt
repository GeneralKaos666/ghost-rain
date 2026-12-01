// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SettingsBackupTest {

    @Test fun roundTripKeepsTypedValuesAndUnknownKeys() {
        val values = linkedMapOf<String, Any?>(
                "hud" to true,
                "rainSpeed" to 140,
                "title" to "A\"B",
                "layouts" to "[]",
                "unknownKey" to 7
        )
        val expected = linkedMapOf<String, Any>(
                "hud" to true,
                "rainSpeed" to 140,
                "title" to "A\"B",
                "layouts" to "[]",
                "unknownKey" to 7
        )
        assertEquals(expected, SettingsBackup.parse(SettingsBackup.serialize(values)))
    }

    @Test fun trackingKeysAreNotExported() {
        val json = SettingsBackup.serialize(mapOf(
                "hud" to true,
                "lastAppliedVersion" to "4.3.0",
                "updatePromptDismissed" to "4.3.0"
        ))
        assertFalse(json.contains("lastAppliedVersion"))
        assertFalse(json.contains("updatePromptDismissed"))
    }

    @Test fun malformedJsonThrows() {
        try {
            SettingsBackup.parse("{")
            throw AssertionError("expected IllegalArgumentException")
        } catch (e: IllegalArgumentException) {
            // expected
        }
    }

    @Test fun wrongFormatThrows() {
        try {
            SettingsBackup.parse("""{"format":"other","version":1,"values":{}}""")
            throw AssertionError("expected IllegalArgumentException")
        } catch (e: IllegalArgumentException) {
            // expected
        }
    }

    @Test fun unsupportedVersionThrows() {
        try {
            SettingsBackup.parse("""{"format":"ghost-rain-settings","version":2,"values":{}}""")
            throw AssertionError("expected IllegalArgumentException")
        } catch (e: IllegalArgumentException) {
            // expected
        }
    }

    @Test fun fractionalVersionThrows() {
        try {
            SettingsBackup.parse("""{"format":"ghost-rain-settings","version":1.5,"values":{}}""")
            throw AssertionError("expected IllegalArgumentException")
        } catch (e: IllegalArgumentException) {
            // expected
        }
    }

    @Test fun outOfRangeIntegersStayLong() {
        val big = Long.MAX_VALUE
        val parsed = SettingsBackup.parse(SettingsBackup.serialize(mapOf("big" to big)))
        assertEquals(big, parsed["big"])
    }

    @Test fun numbersRetainTheirKind() {
        val parsed = SettingsBackup.parse(
                """{"format":"ghost-rain-settings","version":1,"values":{"i":7,"f":2.5}}""")
        assertEquals(7, parsed["i"])
        assertEquals(2.5f, parsed["f"])
    }

    @Test fun unsupportedValueTypesAreSkipped() {
        val parsed = SettingsBackup.parse(
                """{"format":"ghost-rain-settings","version":1,"values":{"ok":true,"obj":{"x":1},"arr":[1]}}""")
        assertEquals(mapOf<String, Any>("ok" to true), parsed)
    }

    @Test fun `XMB keys round-trip through backup`() {
        val input = mapOf<String, Any>(
            XmbPrefs.KEY_PRESET to "09_night",
            XmbPrefs.KEY_SPEED to 150,
            XmbPrefs.KEY_SUPPORTED to true
        )
        val parsed = SettingsBackup.parse(SettingsBackup.serialize(input))
        assertEquals("09_night", parsed[XmbPrefs.KEY_PRESET])
        assertEquals(150, parsed[XmbPrefs.KEY_SPEED])
        assertEquals(true, parsed[XmbPrefs.KEY_SUPPORTED])
    }

    @Test fun `every XMB parameter round-trips through backup`() {
        val values = LinkedHashMap<String, Any?>()
        for (param in XmbPrefs.params) {
            values[XmbPrefs.prefKey(param)] = param.default
        }
        val parsed = SettingsBackup.parse(SettingsBackup.serialize(values))
        for ((key, value) in values) {
            assertEquals(value, parsed[key])
        }
    }
}
