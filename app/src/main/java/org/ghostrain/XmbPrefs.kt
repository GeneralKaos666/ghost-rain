// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import androidx.annotation.StringRes
import java.util.Locale

/**
 * Typed registry entries for the expanded XMB controls. Every parameter is
 * stored under `xmb.<target>.<key>` and clamped to [min]..[max].
 */
enum class XmbTarget(val wire: String) {
    SPLINE("spline"),
    PARTICLE("particle")
}

enum class XmbGroup { TINT, WAVE, PARTICLES, ADVANCED }

enum class XmbAdvancedGroup {
    WAVE_MODEL,
    REVERSE_PIPELINE,
    DISTORTION_FFD,
    PARTICLE_EXTRAS
}

data class XmbParam(
        val key: String,
        val target: XmbTarget,
        val default: Float,
        val min: Float,
        val max: Float,
        val step: Float,
        val decimals: Int,
        val group: XmbGroup,
        val advancedGroup: XmbAdvancedGroup? = null,
        @param:StringRes val labelRes: Int
)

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

    /** RGB-slider preset, the only one that is not image-backed. */
    const val ORIGINAL_PRESET = "default"

    /** Percent of nominal animation speed. */
    const val DEFAULT_SPEED = 100
    const val MIN_SPEED = 25
    const val MAX_SPEED = 200

    /**
     * Upstream preset id for a month and day/night flag. ASCII digits are
     * required: the JS bridge only accepts upstream ids, so a locale with
     * non-ASCII digits would make every month preset fall back.
     */
    fun presetId(month: Int, night: Boolean): String =
            String.format(Locale.ROOT, "%02d_%s", month, if (night) "night" else "day")

    /** Supported XMB backgrounds; anything else falls back to [DEFAULT_PRESET]. */
    val PRESET_IDS: List<String> = buildList {
        add(ORIGINAL_PRESET)
        for (m in 1..12) add(presetId(m, night = false))
        for (m in 1..12) add(presetId(m, night = true))
    }

    /**
     * Accent (0xRRGGBB) the renderer draws for each image-backed preset: the
     * more chromatic of the two upstream gradient stops, so the published
     * wallpaper colors match the visible wallpaper. `default` has no entry —
     * it follows the RGB sliders. `XmbPrefsTest` verifies every entry against
     * the bundled `background-gradients-*.js` assets.
     */
    private val PRESET_ACCENTS: Map<String, Int> = mapOf(
            "01_day" to 0xC5C5C5, "02_day" to 0xCB9E0D, "03_day" to 0x8EBE28,
            "04_day" to 0xE74275, "05_day" to 0x189C18, "06_day" to 0xC678EE,
            "07_day" to 0x0AF0EF, "08_day" to 0x21D9FF, "09_day" to 0xD962EC,
            "10_day" to 0xE0BB02, "11_day" to 0x9A762F, "12_day" to 0xEC442D,
            "01_night" to 0xB5B5B5, "02_night" to 0xC6BC80, "03_night" to 0x98AA71,
            "04_night" to 0xD4AEB6, "05_night" to 0x307630, "06_night" to 0xD1A3E1,
            "07_night" to 0x10817C, "08_night" to 0x149FB0, "09_night" to 0x740099,
            "10_night" to 0xD88E00, "11_night" to 0x835620, "12_night" to 0x9D3B2C
    )

    /** Accent (0xRRGGBB) for [id], or `null` when the RGB sliders own it. */
    fun presetAccent(id: String): Int? = PRESET_ACCENTS[preset(id)]

    /**
     * Accent the renderer actually draws for [preset]: the preset color, or
     * the [red]/[green]/[blue] slider tint for [ORIGINAL_PRESET].
     */
    fun accentRgb(preset: String, red: Int, green: Int, blue: Int): Triple<Int, Int, Int> {
        val accent = presetAccent(preset) ?: return Triple(red, green, blue)
        return Triple((accent shr 16) and 0xFF, (accent shr 8) and 0xFF, accent and 0xFF)
    }

    val params: List<XmbParam> = listOf(
            // TINT
            XmbParam("colorR", XmbTarget.SPLINE, 37f, 0f, 255f, 1f, 0, XmbGroup.TINT, labelRes = R.string.xmb_param_color_r),
            XmbParam("colorG", XmbTarget.SPLINE, 89f, 0f, 255f, 1f, 0, XmbGroup.TINT, labelRes = R.string.xmb_param_color_g),
            XmbParam("colorB", XmbTarget.SPLINE, 179f, 0f, 255f, 1f, 0, XmbGroup.TINT, labelRes = R.string.xmb_param_color_b),
            // CURATED WAVE
            XmbParam("brightness", XmbTarget.SPLINE, 0.98f, 0f, 2f, 0.01f, 2, XmbGroup.WAVE, labelRes = R.string.xmb_param_brightness),
            XmbParam("opacity", XmbTarget.SPLINE, 0.7f, 0f, 1f, 0.005f, 3, XmbGroup.WAVE, labelRes = R.string.xmb_param_opacity),
            XmbParam("bandAmplitude", XmbTarget.SPLINE, 0.200f, 0f, 0.6f, 0.002f, 3, XmbGroup.WAVE, labelRes = R.string.xmb_param_wave_height),
            XmbParam("spacing", XmbTarget.SPLINE, 407.658f, 10f, 800f, 1f, 0, XmbGroup.WAVE, labelRes = R.string.xmb_param_wave_spacing),
            XmbParam("perturbation", XmbTarget.SPLINE, 0.0998587f, 0f, 0.3f, 0.001f, 3, XmbGroup.WAVE, labelRes = R.string.xmb_param_wave_detail),
            // CURATED PARTICLES
            XmbParam("count", XmbTarget.PARTICLE, 2000f, 10f, 4000f, 1f, 0, XmbGroup.PARTICLES, labelRes = R.string.xmb_param_particle_count),
            XmbParam("opacity", XmbTarget.PARTICLE, 0.75f, 0f, 1f, 0.01f, 2, XmbGroup.PARTICLES, labelRes = R.string.xmb_param_particle_opacity),
            XmbParam("sizeBase", XmbTarget.PARTICLE, 2.6f, 1f, 40f, 0.1f, 1, XmbGroup.PARTICLES, labelRes = R.string.xmb_param_particle_size),
            // ADVANCED WAVE MODEL
            XmbParam("gradientTopMul", XmbTarget.SPLINE, 0.09f, 0f, 0.3f, 0.005f, 3, XmbGroup.ADVANCED, XmbAdvancedGroup.WAVE_MODEL, R.string.xmb_param_gradient_top),
            XmbParam("gradientBotMul", XmbTarget.SPLINE, 0.62f, 0.2f, 1.2f, 0.005f, 3, XmbGroup.ADVANCED, XmbAdvancedGroup.WAVE_MODEL, R.string.xmb_param_gradient_bottom),
            XmbParam("tension", XmbTarget.SPLINE, 0.12f, 0f, 0.5f, 0.005f, 3, XmbGroup.ADVANCED, XmbAdvancedGroup.WAVE_MODEL, R.string.xmb_param_tension),
            XmbParam("damping", XmbTarget.SPLINE, 0.0001f, 0f, 0.002f, 0.00001f, 5, XmbGroup.ADVANCED, XmbAdvancedGroup.WAVE_MODEL, R.string.xmb_param_damping),
            XmbParam("length", XmbTarget.SPLINE, 0.306001f, 0.05f, 1.2f, 0.001f, 3, XmbGroup.ADVANCED, XmbAdvancedGroup.WAVE_MODEL, R.string.xmb_param_wave_length),
            XmbParam("timeStep", XmbTarget.SPLINE, 1.0f, 0.1f, 4f, 0.05f, 2, XmbGroup.ADVANCED, XmbAdvancedGroup.WAVE_MODEL, R.string.xmb_param_time_step),
            XmbParam("bandSecondaryFreq", XmbTarget.SPLINE, 7.0f, 0.5f, 16f, 0.1f, 1, XmbGroup.ADVANCED, XmbAdvancedGroup.WAVE_MODEL, R.string.xmb_param_secondary_frequency),
            XmbParam("bandSecondaryAmp", XmbTarget.SPLINE, 0.025f, 0f, 0.12f, 0.002f, 3, XmbGroup.ADVANCED, XmbAdvancedGroup.WAVE_MODEL, R.string.xmb_param_secondary_amplitude),
            XmbParam("travelSpeed1", XmbTarget.SPLINE, 0.25f, 0f, 1.5f, 0.01f, 2, XmbGroup.ADVANCED, XmbAdvancedGroup.WAVE_MODEL, R.string.xmb_param_travel_speed_1),
            XmbParam("travelAmp1", XmbTarget.SPLINE, 0.014f, 0f, 0.08f, 0.001f, 3, XmbGroup.ADVANCED, XmbAdvancedGroup.WAVE_MODEL, R.string.xmb_param_travel_amplitude_1),
            XmbParam("travelSpeed2", XmbTarget.SPLINE, 0.15f, 0f, 1.5f, 0.01f, 2, XmbGroup.ADVANCED, XmbAdvancedGroup.WAVE_MODEL, R.string.xmb_param_travel_speed_2),
            XmbParam("travelAmp2", XmbTarget.SPLINE, 0.008f, 0f, 0.08f, 0.001f, 3, XmbGroup.ADVANCED, XmbAdvancedGroup.WAVE_MODEL, R.string.xmb_param_travel_amplitude_2),
            // ADVANCED REVERSE PIPELINE
            XmbParam("rePipelineBlend", XmbTarget.SPLINE, 0.45f, 0f, 1f, 0.01f, 2, XmbGroup.ADVANCED, XmbAdvancedGroup.REVERSE_PIPELINE, R.string.xmb_param_pipeline_blend),
            XmbParam("reDescriptorStrength", XmbTarget.SPLINE, 0.7f, 0f, 2f, 0.01f, 2, XmbGroup.ADVANCED, XmbAdvancedGroup.REVERSE_PIPELINE, R.string.xmb_param_descriptor_strength),
            XmbParam("reSyntheticDescriptorSeed", XmbTarget.SPLINE, 1337f, 0f, 100000f, 1f, 0, XmbGroup.ADVANCED, XmbAdvancedGroup.REVERSE_PIPELINE, R.string.xmb_param_descriptor_seed),
            XmbParam("reSyntheticDescriptorMotion", XmbTarget.SPLINE, 0.65f, 0f, 5f, 0.05f, 2, XmbGroup.ADVANCED, XmbAdvancedGroup.REVERSE_PIPELINE, R.string.xmb_param_descriptor_motion),
            XmbParam("reKernelGain", XmbTarget.SPLINE, 0.04f, 0f, 1f, 0.005f, 3, XmbGroup.ADVANCED, XmbAdvancedGroup.REVERSE_PIPELINE, R.string.xmb_param_kernel_gain),
            XmbParam("reNormalizeGain", XmbTarget.SPLINE, 0.08f, 0f, 2f, 0.01f, 2, XmbGroup.ADVANCED, XmbAdvancedGroup.REVERSE_PIPELINE, R.string.xmb_param_normalize_gain),
            XmbParam("reKernelPhaseStep", XmbTarget.SPLINE, 0.45f, 0f, 8f, 0.05f, 2, XmbGroup.ADVANCED, XmbAdvancedGroup.REVERSE_PIPELINE, R.string.xmb_param_kernel_phase_step),
            XmbParam("reIndexJitter", XmbTarget.SPLINE, 0.006f, 0f, 0.5f, 0.001f, 3, XmbGroup.ADVANCED, XmbAdvancedGroup.REVERSE_PIPELINE, R.string.xmb_param_index_jitter),
            XmbParam("reTemporalSmooth", XmbTarget.SPLINE, 0.84f, 0f, 0.98f, 0.01f, 2, XmbGroup.ADVANCED, XmbAdvancedGroup.REVERSE_PIPELINE, R.string.xmb_param_temporal_smooth),
            // ADVANCED DISTORTION / FFD
            XmbParam("perturbationScale", XmbTarget.SPLINE, 0.07f, 0f, 0.3f, 0.001f, 3, XmbGroup.ADVANCED, XmbAdvancedGroup.DISTORTION_FFD, R.string.xmb_param_perturbation_scale),
            XmbParam("waveCosAmp", XmbTarget.SPLINE, 0.09f, 0f, 0.3f, 0.001f, 3, XmbGroup.ADVANCED, XmbAdvancedGroup.DISTORTION_FFD, R.string.xmb_param_cosine_amplitude),
            XmbParam("waveBias", XmbTarget.SPLINE, -0.1f, -0.3f, 0.3f, 0.001f, 3, XmbGroup.ADVANCED, XmbAdvancedGroup.DISTORTION_FFD, R.string.xmb_param_wave_bias),
            XmbParam("waveHeightScale", XmbTarget.SPLINE, 0.5f, 0f, 1f, 0.005f, 3, XmbGroup.ADVANCED, XmbAdvancedGroup.DISTORTION_FFD, R.string.xmb_param_height_scale),
            XmbParam("waveSoftClip", XmbTarget.SPLINE, 0.22f, 0.05f, 0.5f, 0.005f, 3, XmbGroup.ADVANCED, XmbAdvancedGroup.DISTORTION_FFD, R.string.xmb_param_soft_clip),
            XmbParam("fresnelPower", XmbTarget.SPLINE, 4.0f, 0.2f, 8f, 0.05f, 2, XmbGroup.ADVANCED, XmbAdvancedGroup.DISTORTION_FFD, R.string.xmb_param_fresnel_power),
            XmbParam("fresnelScale", XmbTarget.SPLINE, 0.5f, 0f, 2f, 0.01f, 2, XmbGroup.ADVANCED, XmbAdvancedGroup.DISTORTION_FFD, R.string.xmb_param_fresnel_scale),
            XmbParam("zDetailScale", XmbTarget.SPLINE, 0.08f, 0f, 0.25f, 0.001f, 3, XmbGroup.ADVANCED, XmbAdvancedGroup.DISTORTION_FFD, R.string.xmb_param_z_detail),
            XmbParam("ffdScale1X", XmbTarget.SPLINE, 5.67726f, 0f, 8f, 0.01f, 2, XmbGroup.ADVANCED, XmbAdvancedGroup.DISTORTION_FFD, R.string.xmb_param_ffd_scale_1_x),
            XmbParam("ffdScale1Y", XmbTarget.SPLINE, 1.00077f, 0f, 3f, 0.01f, 2, XmbGroup.ADVANCED, XmbAdvancedGroup.DISTORTION_FFD, R.string.xmb_param_ffd_scale_1_y),
            XmbParam("ffdScale1Z", XmbTarget.SPLINE, 1.0f, 0f, 3f, 0.01f, 2, XmbGroup.ADVANCED, XmbAdvancedGroup.DISTORTION_FFD, R.string.xmb_param_ffd_scale_1_z),
            XmbParam("ffdScale2X", XmbTarget.SPLINE, 2.82755f, 0f, 8f, 0.01f, 2, XmbGroup.ADVANCED, XmbAdvancedGroup.DISTORTION_FFD, R.string.xmb_param_ffd_scale_2_x),
            XmbParam("ffdScale2Y", XmbTarget.SPLINE, 1.27579f, 0f, 3f, 0.01f, 2, XmbGroup.ADVANCED, XmbAdvancedGroup.DISTORTION_FFD, R.string.xmb_param_ffd_scale_2_y),
            XmbParam("ffdScale2Z", XmbTarget.SPLINE, 2.88782f, 0f, 6f, 0.01f, 2, XmbGroup.ADVANCED, XmbAdvancedGroup.DISTORTION_FFD, R.string.xmb_param_ffd_scale_2_z),
            XmbParam("ffdOffsetX", XmbTarget.SPLINE, 0.0f, -2f, 2f, 0.01f, 2, XmbGroup.ADVANCED, XmbAdvancedGroup.DISTORTION_FFD, R.string.xmb_param_ffd_offset_x),
            XmbParam("ffdOffsetY", XmbTarget.SPLINE, -0.469999f, -2f, 2f, 0.01f, 2, XmbGroup.ADVANCED, XmbAdvancedGroup.DISTORTION_FFD, R.string.xmb_param_ffd_offset_y),
            XmbParam("ffdOffsetZ", XmbTarget.SPLINE, 0.0f, -2f, 2f, 0.01f, 2, XmbGroup.ADVANCED, XmbAdvancedGroup.DISTORTION_FFD, R.string.xmb_param_ffd_offset_z),
            XmbParam("ffdYAmp", XmbTarget.SPLINE, 0.05f, 0f, 0.3f, 0.001f, 3, XmbGroup.ADVANCED, XmbAdvancedGroup.DISTORTION_FFD, R.string.xmb_param_ffd_y_amplitude),
            XmbParam("ffdZAmp", XmbTarget.SPLINE, 0.06f, 0f, 0.3f, 0.001f, 3, XmbGroup.ADVANCED, XmbAdvancedGroup.DISTORTION_FFD, R.string.xmb_param_ffd_z_amplitude),
            // ADVANCED PARTICLE EXTRAS
            XmbParam("sizeVar", XmbTarget.PARTICLE, 1.5f, 0f, 50f, 0.1f, 1, XmbGroup.ADVANCED, XmbAdvancedGroup.PARTICLE_EXTRAS, R.string.xmb_param_particle_size_variance)
    )

    val curatedParams: List<XmbParam> = params.filter { it.group != XmbGroup.ADVANCED }

    fun prefKey(param: XmbParam): String = "xmb.${param.target.wire}.${param.key}"

    fun paramForPrefKey(key: String): XmbParam? = params.firstOrNull { prefKey(it) == key }

    fun clampParam(param: XmbParam, value: Float): Float =
            if (value.isFinite()) value.coerceIn(param.min, param.max) else param.default

    fun readParam(param: XmbParam): Float =
            clampParam(param, MatrixDataStore.getFloat(prefKey(param), param.default))

    fun writeParam(param: XmbParam, value: Float) =
            MatrixDataStore.putFloat(prefKey(param), clampParam(param, value))

    /**
     * Tint write of all three channels as one batched prefs transaction, so the
     * live tint pad never renders a partial color between channel writes.
     */
    fun writeColor(red: Int, green: Int, blue: Int) {
        val r = params.first { it.key == "colorR" }
        val g = params.first { it.key == "colorG" }
        val b = params.first { it.key == "colorB" }
        MatrixDataStore.putAll(
                linkedMapOf(
                        prefKey(r) to clampParam(r, red.toFloat()),
                        prefKey(g) to clampParam(g, green.toFloat()),
                        prefKey(b) to clampParam(b, blue.toFloat())
                )
        )
    }

    /** Current RGB tint channels, matching [writeColor] (whole bytes). */
    fun readColor(): Triple<Int, Int, Int> {
        fun channel(key: String): Int = readParam(params.first { it.key == key }).toInt()
        return Triple(channel("colorR"), channel("colorG"), channel("colorB"))
    }

    fun allParamValues(): Map<XmbParam, Float> = params.associateWith { readParam(it) }

    /** Every value reset restores: preset, speed, and each registry param. */
    fun resetEntries(): Map<String, Any> {
        val entries = LinkedHashMap<String, Any>()
        entries[KEY_PRESET] = DEFAULT_PRESET
        entries[KEY_SPEED] = DEFAULT_SPEED
        for (param in params) entries[prefKey(param)] = param.default
        return entries
    }

    fun resetAll() = MatrixDataStore.putAll(resetEntries())

    /** Snapshot of every value [resetAll] overwrites, for Reset Undo. */
    fun snapshotEntries(): Map<String, Any> {
        val entries = LinkedHashMap<String, Any>()
        entries[KEY_PRESET] = readPreset()
        entries[KEY_SPEED] = readSpeed()
        for (param in params) entries[prefKey(param)] = readParam(param)
        return entries
    }

    /** Whitelisted preset id, or [DEFAULT_PRESET] for `null`/unknown input. */
    fun preset(id: String?): String = PRESET_IDS.firstOrNull { it == id } ?: DEFAULT_PRESET

    /**
     * Preset usable by the gradient-backed renderer: every whitelisted preset
     * maps to its own upstream gradient. Only `default` is the RGB fallback.
     */
    fun gradientPreset(id: String): String = preset(id)

    /** RGB tint for the `default` preset; the other presets are image-backed. */
    fun presetRgb(id: String): Triple<Int, Int, Int>? =
            if (id == ORIGINAL_PRESET) Triple(37, 89, 179) else null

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
