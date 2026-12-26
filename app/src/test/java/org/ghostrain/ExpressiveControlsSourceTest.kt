// SPDX-License-Identifier: GPL-3.0-or-later

package org.ghostrain

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the Material 3 Expressive control wiring. These are source assertions
 * rather than Compose UI tests because the app has no instrumented test setup.
 */
class ExpressiveControlsSourceTest {
    private fun src(name: String) =
            File("src/main/java/org/ghostrain/$name").readText()

    private fun count(haystack: String, needle: String): Int =
            haystack.windowed(needle.length).count { it == needle }

    @Test
    fun themeUsesExpressiveThemeAndMotion() {
        val theme = src("Theme.kt")
        assertTrue(theme.contains("MaterialExpressiveTheme("))
        assertTrue(theme.contains("MotionScheme.expressive()"))
    }

    @Test
    fun switchRowIsSingleSharedImplementation() {
        val controls = src("SettingsControls.kt")
        assertTrue(controls.contains("internal fun SwitchRow("))
        // 48dp minimum touch target on every switch row.
        assertTrue(controls.contains(".heightIn(min = 48.dp)"))
        // Both pref screens consume the shared row instead of hand-built Rows.
        assertTrue(src("HudScreen.kt").contains("SwitchRow("))
        assertTrue(src("RainScreen.kt").contains("SwitchRow("))
    }

    @Test
    fun rainPresetsAreToggleableButtonGroup() {
        val rain = src("RainScreen.kt")
        assertTrue(rain.contains("ActionGroup {"))
        assertTrue(rain.contains("toggleableItem("))
        // Presets keep writing exactly the two real prefs.
        assertTrue(rain.contains("MatrixDataStore.putInt(\"rainHue\", presetHue)"))
        assertTrue(rain.contains("MatrixDataStore.putInt(\"shimmer\", presetShimmer)"))
    }

    @Test
    fun layoutActionsAreOneClickableGroup() {
        val layouts = src("LayoutsRow.kt")
        assertTrue(layouts.contains("ActionGroup {"))
        assertEquals(3, count(layouts, "clickableItem("))
        // Delete stays disabled until a layout is loaded.
        assertTrue(layouts.contains("enabled = currentLayout != null"))
    }

    @Test
    fun backupActionsAreOneClickableGroup() {
        val main = src("MainScreen.kt")
        assertTrue(main.contains("ActionGroup {"))
        assertEquals(2, count(main, "clickableItem("))
    }

    @Test
    fun destructiveDialogsUseErrorColor() {
        for (name in listOf("LayoutsRow.kt", "HudScreen.kt", "RainScreen.kt", "XmbScreen.kt")) {
            val source = src(name)
            assertTrue(
                    "$name must tint destructive confirms with colorScheme.error",
                    source.contains("contentColor = MaterialTheme.colorScheme.error")
            )
        }
    }

    @Test
    fun previewLivesOnDetailScreensOnly() {
        assertFalse(src("MainScreen.kt").contains("PreviewBridge("))
        assertTrue(src("RainScreen.kt").contains("PreviewBridge("))
        assertTrue(src("HudScreen.kt").contains("PreviewBridge("))
    }

    @Test
    fun previewSectionStartsOpenAndIsShared() {
        val preview = src("PreviewBridge.kt")
        assertTrue(preview.contains("internal fun PreviewSection("))
        assertTrue(preview.contains("var previewOpen by rememberSaveable { mutableStateOf(true) }"))
        assertTrue(preview.contains("R.string.preview_show"))
        assertTrue(preview.contains("R.string.preview_hide"))
        for (name in listOf("HudScreen.kt", "RainScreen.kt", "XmbScreen.kt")) {
            assertTrue("$name must use PreviewSection", src(name).contains("PreviewSection {"))
        }
    }

    @Test
    fun xmbPresetChooserShowsSwatchesAndDisclosure() {
        val xmb = src("XmbScreen.kt")
        assertTrue(xmb.contains("swatchColor = presetSwatchColor("))
        assertTrue(xmb.contains("R.string.xmb_preset_show_months"))
        assertTrue(xmb.contains("R.string.xmb_preset_hide_months"))
    }

    @Test
    fun xmbResetOffersUndo() {
        val xmb = src("XmbScreen.kt")
        assertTrue(xmb.contains("XmbPrefs.snapshotEntries()"))
        assertTrue(xmb.contains("MatrixDataStore.putAll(prev)"))
        assertTrue(xmb.contains("R.string.xmb_reset_done"))
    }

    @Test
    fun hudElementsUseSwitchRowAndReorderMode() {
        val hud = src("HudScreen.kt")
        assertTrue(hud.contains("HudReorderRow("))
        assertTrue(hud.contains("R.string.action_reorder"))
        assertTrue(hud.contains("R.string.hud_reorder_hint"))
    }

    @Test
    fun backActionUsesIconNotText() {
        val settings = src("SettingsScreen.kt")
        assertTrue(settings.contains("painterResource(R.drawable.ic_arrow_back)"))
        assertFalse(settings.contains("Text(stringResource(R.string.action_back))"))
    }

    @Test
    fun pickerDialogsShareOneRowImplementation() {
        assertTrue(src("SettingsControls.kt").contains("internal fun PickerRow("))
        assertTrue(src("LayoutsRow.kt").contains("PickerRow("))
        assertTrue(src("XmbScreen.kt").contains("PickerRow("))
        // The XMB preset list no longer uses a dropdown menu.
        assertFalse(src("XmbScreen.kt").contains("DropdownMenu("))
    }
}
