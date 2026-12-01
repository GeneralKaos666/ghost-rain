// SPDX-License-Identifier: GPL-3.0-or-later

package org.ghostrain

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class XmbAssetsTest {
    private val dir = File("src/main/assets/xmb")

    @Test fun `required upstream files are bundled`() = listOf(
        "index.html", "styles.css", "background-gradients-day.js",
        "background-gradients-night.js", "spline-settings.js",
        "particles-settings.js", "settings-panels.js", "spline-reverse.js",
        "spline.js", "particles.js"
    ).forEach { assertTrue(it, File(dir, it).isFile) }

    @Test fun `control panels are removed`() =
        assertFalse(File(dir, "index.html").readText().contains("createSettingsPanel("))

    @Test fun `bridge exposes pause preset speed and readiness`() {
        val html = File(dir, "index.html").readText()
        listOf("window.xmbWebGL2", "window.xmbReady", "window.setPaused",
               "window.setPreset", "window.setSpeed", "cancelAnimationFrame")
            .forEach { assertTrue(it, html.contains(it)) }
    }

    @Test fun `license and provenance are bundled`() {
        assertTrue(File(dir, "LICENSE-MIT.txt").readText().contains("MIT License"))
        assertTrue(File(dir, "README.txt").readText()
            .contains("1ec453a9dddec5448d615116ff428349f42d454e"))
    }
}
