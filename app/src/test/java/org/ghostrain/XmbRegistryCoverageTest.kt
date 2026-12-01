// SPDX-License-Identifier: GPL-3.0-or-later

package org.ghostrain

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Guards the registry against drift: every numeric upstream setting key must
 * have exactly one [XmbPrefs] entry, and the registry must add none upstream
 * does not define. `flowSpeed` is excluded because it is derived from the speed
 * control instead of stored as a parameter.
 */
class XmbRegistryCoverageTest {

    private fun numericKeys(file: String, objectName: String): Set<String> {
        val text = File("src/main/assets/xmb/$file").readText()
        val start = text.indexOf("window.$objectName = {").also { check(it >= 0) }
        val end = text.indexOf("\n};", start).also { check(it > start) }
        val block = text.substring(start, end)
        return Regex("""(?m)^\s*([A-Za-z_][A-Za-z0-9_]*)\s*:\s*-?\d""")
            .findAll(block)
            .map { it.groupValues[1] }
            .toSet()
    }

    @Test fun `registry covers every upstream numeric key`() {
        val spline = numericKeys("spline-settings.js", "SPLINE_SETTINGS") - setOf("flowSpeed")
        val particle = numericKeys("particles-settings.js", "PARTICLE_SETTINGS") - setOf("flowSpeed")
        val actualSpline = XmbPrefs.params.filter { it.target == XmbTarget.SPLINE }.map { it.key }.toSet()
        val actualParticle = XmbPrefs.params.filter { it.target == XmbTarget.PARTICLE }.map { it.key }.toSet()
        assertEquals(spline, actualSpline)
        assertEquals(particle, actualParticle)
    }
}
