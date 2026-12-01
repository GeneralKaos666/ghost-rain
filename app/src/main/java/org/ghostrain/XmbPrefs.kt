// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

/**
 * Single source of the XMB wallpaper pref keys, defaults, preset whitelist,
 * and pure derivations (gradient accent, RGB tint, speed scaling).
 *
 * The XMB engine, the Settings screen, and the backup/restore path all read
 * these values, so a default or mapping change is made here only. The pure
 * helpers carry no Android imports so they stay JVM-testable.
 */
object XmbPrefs {

    const val KEY_PRESET = "xmbPreset"
    const val KEY_SPEED = "xmbSpeed"
    const val KEY_SUPPORTED = "xmbSupported"

    /** Ocean-night preset used until the user picks another. */
    const val DEFAULT_PRESET = "08_night"

    /** Percent of nominal animation speed. */
    const val DEFAULT_SPEED = 100
    const val MIN_SPEED = 25
    const val MAX_SPEED = 200

    /** Supported XMB backgrounds; anything else falls back to [DEFAULT_PRESET]. */
    val PRESET_IDS: List<String> = listOf("default", "08_night", "09_night", "12_day")

    /** Whitelisted preset id, or [DEFAULT_PRESET] for `null`/unknown input. */
    fun preset(id: String?): String = PRESET_IDS.firstOrNull { it == id } ?: DEFAULT_PRESET

    /**
     * Preset usable by the gradient-backed renderer: the day preset keeps its
     * gradient, every other preset uses the `default` gradient.
     */
    fun gradientPreset(id: String): String =
            if (preset(id) == "12_day") "12_day" else "default"

    /** RGB tint for the `default` preset; the other presets are image-backed. */
    fun presetRgb(id: String): Triple<Int, Int, Int>? =
            if (id == "default") Triple(37, 89, 179) else null

    /** Speed percent clamped to the Settings slider range. */
    fun clampSpeed(value: Int): Int = value.coerceIn(MIN_SPEED, MAX_SPEED)

    /** Clamped percent as a multiplier (`100` percent is `1f`). */
    fun speedMultiplier(value: Int): Float = clampSpeed(value) / 100f

    /** A missing supported flag means supported; only an explicit `false` disables. */
    fun supportedFrom(value: Boolean?): Boolean = value ?: true

    fun readPreset(): String =
            preset(MatrixDataStore.getString(KEY_PRESET, DEFAULT_PRESET))

    fun readSpeed(): Int =
            clampSpeed(MatrixDataStore.getInt(KEY_SPEED, DEFAULT_SPEED))

    fun readSupported(): Boolean =
            supportedFrom(MatrixDataStore.getBoolean(KEY_SUPPORTED, true))

    fun writePreset(id: String) =
            MatrixDataStore.putString(KEY_PRESET, preset(id))

    fun writeSpeed(percent: Int) =
            MatrixDataStore.putInt(KEY_SPEED, clampSpeed(percent))

    fun writeSupported(ok: Boolean) =
            MatrixDataStore.putBoolean(KEY_SUPPORTED, ok)
}
