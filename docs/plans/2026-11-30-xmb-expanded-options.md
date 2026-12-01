# XMB Expanded Options Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Expose the full upstream XMB WebGL tuning surface through native Compose Settings and a whitelisted JS bridge.

**Architecture:** A typed `XmbParam` registry in `XmbPrefs` drives DataStore defaults, ranges, reset, Compose controls, and the engine apply path. `index.html` gains target-qualified `setParam`/`setParams`; the wallpaper engine applies one changed key on writes and all keys on ready/reset.

**Tech Stack:** Kotlin, Jetpack Compose Material3, DataStore Preferences, WebView WebGL2, JUnit 4.

**Spec:** `docs/specs/2026-11-30-xmb-expanded-options-design.md`

## Global Constraints

- JDK 17; compileSdk 37, targetSdk 35, minSdk 26.
- Dependencies only via `gradle/libs.versions.toml`; add no runtime dependency.
- No layout XML; no ViewBinding. Values XML is fine.
- All user-facing copy in `res/values/strings.xml`.
- New Kotlin files start with `// SPDX-License-Identifier: GPL-3.0-or-later`.
- Pref keys/defaults/ranges live only in `XmbPrefs.kt`; writes go through `MatrixDataStore`.
- Keep upstream JS/CSS byte-identical except `index.html`.
- All commits GPG-signed; verify with `git verify-commit HEAD`.
- XMB settings stay global, shared by home and lock screen.

## Review Focus

1. Slider extremes at `min`/`max` and step rounding — no value may leave the declared range.
2. Spline `opacity` and particle `opacity` must coexist — target-qualified keys and bridge calls.
3. Preset selection for all 25 ids — unknown stored ids fall back to `08_night`.
4. Reset batch (`null` listener key) — every param applies, including both opacity targets.
5. Malformed or non-finite bridge input — ignored, no settings corruption.

---

### Task 1: Registry, presets, float storage, and strings

**Files:**
- Modify: `app/src/main/java/org/ghostrain/MatrixDataStore.kt:121-129` (readers), `:190-206` (writers)
- Modify: `app/src/main/java/org/ghostrain/XmbPrefs.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Modify: `app/src/test/java/org/ghostrain/XmbPrefsTest.kt`

**Interfaces:**
- Consumes: existing `MatrixDataStore.getString/getInt/getBoolean`, `putString/putInt/putBoolean`, `putAll`.
- Produces:
  - `MatrixDataStore.getFloat(key: String, def: Float): Float`
  - `MatrixDataStore.putFloat(key: String, value: Float)`
  - `enum class XmbTarget { SPLINE, PARTICLE }`
  - `enum class XmbGroup { TINT, WAVE, PARTICLES, ADVANCED }`
  - `enum class XmbAdvancedGroup { WAVE_MODEL, REVERSE_PIPELINE, DISTORTION_FFD, PARTICLE_EXTRAS }`
  - `data class XmbParam(key, target, default, min, max, step, decimals, group, advancedGroup, labelRes)`
  - `XmbPrefs.params: List<XmbParam>`
  - `XmbPrefs.curatedParams: List<XmbParam>`
  - `XmbPrefs.advancedParams: List<XmbParam>`
  - `XmbPrefs.prefKey(param: XmbParam): String`
  - `XmbPrefs.paramForPrefKey(key: String): XmbParam?`
  - `XmbPrefs.readParam(param): Float`
  - `XmbPrefs.writeParam(param, value: Float)`
  - `XmbPrefs.clampParam(param, value: Float): Float`
  - `XmbPrefs.allParamValues(): Map<XmbParam, Float>`
  - `XmbPrefs.resetAll()`
  - `PRESET_IDS` with 25 ids.

- [ ] **Step 1: Write failing registry and preset tests**

Append to `app/src/test/java/org/ghostrain/XmbPrefsTest.kt`:

```kotlin
@Test fun `registry keys are unique per target`() {
    val ids = XmbPrefs.params.map { "${it.target.name}.${it.key}" }
    assertEquals(ids.size, ids.toSet().size)
}

@Test fun `registry defaults stay inside ranges`() {
    for (p in XmbPrefs.params) {
        assertTrue("${p.key} default < min", p.default >= p.min)
        assertTrue("${p.key} default > max", p.default <= p.max)
        assertTrue("${p.key} step <= 0", p.step > 0f)
        assertTrue("${p.key} decimals < 0", p.decimals >= 0)
    }
}

@Test fun `spline and particle opacity coexist`() {
    val spline = XmbPrefs.params.first { it.target == XmbTarget.SPLINE && it.key == "opacity" }
    val particle = XmbPrefs.params.first { it.target == XmbTarget.PARTICLE && it.key == "opacity" }
    assertEquals("xmb.spline.opacity", XmbPrefs.prefKey(spline))
    assertEquals("xmb.particle.opacity", XmbPrefs.prefKey(particle))
    assertEquals(spline, XmbPrefs.paramForPrefKey("xmb.spline.opacity"))
    assertEquals(particle, XmbPrefs.paramForPrefKey("xmb.particle.opacity"))
}

@Test fun `preset list has every month day and night`() {
    assertEquals(25, XmbPrefs.PRESET_IDS.size)
    assertEquals("default", XmbPrefs.PRESET_IDS.first())
    for (m in 1..12) {
        assertTrue(XmbPrefs.PRESET_IDS.contains("%02d_day".format(m)))
        assertTrue(XmbPrefs.PRESET_IDS.contains("%02d_night".format(m)))
    }
}
```

Replace the existing `preset ids are whitelisted` assertion with:

```kotlin
@Test fun `preset ids are whitelisted`() =
    assertEquals(
        listOf("default") +
            (1..12).map { "%02d_day".format(it) } +
            (1..12).map { "%02d_night".format(it) },
        XmbPrefs.PRESET_IDS
    )
```

Add imports:

```kotlin
import org.junit.Assert.assertTrue
```

- [ ] **Step 2: Run tests to verify failure**

Run: `./gradlew :app:testDebugUnitTest --tests org.ghostrain.XmbPrefsTest --console=plain`

Expected: FAIL with unresolved `XmbPrefs.params`, `XmbTarget`, and `PRESET_IDS.size == 25`.

- [ ] **Step 3: Add float storage to `MatrixDataStore.kt`**

Add next to `getInt`:

```kotlin
fun getFloat(key: String, def: Float): Float =
        synchronized(lock) { snapshot[key] as? Float ?: def }
```

Add next to `putInt`:

```kotlin
fun putFloat(key: String, value: Float) {
    synchronized(lock) { snapshot[key] = value }
    notifyChanged(key)
    writes.submit(WriteOp.Put(key, value))
}
```

- [ ] **Step 4: Add the registry and param API to `XmbPrefs.kt`**

Add imports:

```kotlin
import androidx.annotation.StringRes
```

Add above `object XmbPrefs`:

```kotlin
internal enum class XmbTarget(val wire: String) {
    SPLINE("spline"),
    PARTICLE("particle")
}

internal enum class XmbGroup { TINT, WAVE, PARTICLES, ADVANCED }

internal enum class XmbAdvancedGroup {
    WAVE_MODEL,
    REVERSE_PIPELINE,
    DISTORTION_FFD,
    PARTICLE_EXTRAS
}

internal data class XmbParam(
        val key: String,
        val target: XmbTarget,
        val default: Float,
        val min: Float,
        val max: Float,
        val step: Float,
        val decimals: Int,
        val group: XmbGroup,
        val advancedGroup: XmbAdvancedGroup? = null,
        @StringRes val labelRes: Int
)
```

Add these members inside `object XmbPrefs`:

```kotlin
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
val advancedParams: List<XmbParam> = params.filter { it.group == XmbGroup.ADVANCED }

fun prefKey(param: XmbParam): String = "xmb.${param.target.wire}.${param.key}"

fun paramForPrefKey(key: String): XmbParam? = params.firstOrNull { prefKey(it) == key }

fun clampParam(param: XmbParam, value: Float): Float =
        if (value.isFinite()) value.coerceIn(param.min, param.max) else param.default

fun readParam(param: XmbParam): Float =
        clampParam(param, MatrixDataStore.getFloat(prefKey(param), param.default))

fun writeParam(param: XmbParam, value: Float) =
        MatrixDataStore.putFloat(prefKey(param), clampParam(param, value))

fun allParamValues(): Map<XmbParam, Float> = params.associateWith { readParam(it) }

fun resetAll() {
    val defaults = LinkedHashMap<String, Any>()
    for (param in params) defaults[prefKey(param)] = param.default
    MatrixDataStore.putAll(defaults)
}
```

Replace `PRESET_IDS` with:

```kotlin
val PRESET_IDS: List<String> = buildList {
    add("default")
    for (m in 1..12) add("%02d_day".format(m))
    for (m in 1..12) add("%02d_night".format(m))
}
```

- [ ] **Step 5: Add strings**

Append these entries inside `<resources>` in `app/src/main/res/values/strings.xml`:

```xml
<string name="xmb_group_background">Background</string>
<string name="xmb_group_wave">Wave</string>
<string name="xmb_group_particles">Particles</string>
<string name="xmb_group_day">Day</string>
<string name="xmb_group_night">Night</string>
<string name="xmb_preset_day">%1$s (Day)</string>
<string name="xmb_preset_night">%1$s (Night)</string>
<string name="xmb_advanced_toggle">Advanced</string>
<string name="xmb_advanced_hide">Hide advanced</string>
<string name="xmb_advanced_wave_model">Wave model</string>
<string name="xmb_advanced_reverse_pipeline">Reverse pipeline</string>
<string name="xmb_advanced_distortion_ffd">Distortion / FFD</string>
<string name="xmb_advanced_particle_extras">Particle extras</string>
<string name="xmb_reset_description">Reset XMB settings</string>
<string name="xmb_reset_dialog_title">Reset XMB settings?</string>
<string name="xmb_reset_dialog_text">Restores every XMB control to its default value.</string>
<string name="xmb_param_color_r">Tint red</string>
<string name="xmb_param_color_g">Tint green</string>
<string name="xmb_param_color_b">Tint blue</string>
<string name="xmb_param_brightness">Brightness</string>
<string name="xmb_param_opacity">Opacity</string>
<string name="xmb_param_wave_height">Wave height</string>
<string name="xmb_param_wave_spacing">Wave spacing</string>
<string name="xmb_param_wave_detail">Wave detail</string>
<string name="xmb_param_particle_count">Particle count</string>
<string name="xmb_param_particle_opacity">Particle opacity</string>
<string name="xmb_param_particle_size">Particle size</string>
<string name="xmb_param_gradient_top">Gradient top</string>
<string name="xmb_param_gradient_bottom">Gradient bottom</string>
<string name="xmb_param_tension">Tension</string>
<string name="xmb_param_damping">Damping</string>
<string name="xmb_param_wave_length">Wave length</string>
<string name="xmb_param_time_step">Time step</string>
<string name="xmb_param_secondary_frequency">Secondary frequency</string>
<string name="xmb_param_secondary_amplitude">Secondary amplitude</string>
<string name="xmb_param_travel_speed_1">Travel speed 1</string>
<string name="xmb_param_travel_amplitude_1">Travel amplitude 1</string>
<string name="xmb_param_travel_speed_2">Travel speed 2</string>
<string name="xmb_param_travel_amplitude_2">Travel amplitude 2</string>
<string name="xmb_param_pipeline_blend">Pipeline blend</string>
<string name="xmb_param_descriptor_strength">Descriptor strength</string>
<string name="xmb_param_descriptor_seed">Descriptor seed</string>
<string name="xmb_param_descriptor_motion">Descriptor motion</string>
<string name="xmb_param_kernel_gain">Kernel gain</string>
<string name="xmb_param_normalize_gain">Normalize gain</string>
<string name="xmb_param_kernel_phase_step">Kernel phase step</string>
<string name="xmb_param_index_jitter">Index jitter</string>
<string name="xmb_param_temporal_smooth">Temporal smooth</string>
<string name="xmb_param_perturbation_scale">Perturbation scale</string>
<string name="xmb_param_cosine_amplitude">Cosine amplitude</string>
<string name="xmb_param_wave_bias">Wave bias</string>
<string name="xmb_param_height_scale">Height scale</string>
<string name="xmb_param_soft_clip">Soft clip</string>
<string name="xmb_param_fresnel_power">Fresnel power</string>
<string name="xmb_param_fresnel_scale">Fresnel scale</string>
<string name="xmb_param_z_detail">Z detail</string>
<string name="xmb_param_ffd_scale_1_x">FFD scale 1 X</string>
<string name="xmb_param_ffd_scale_1_y">FFD scale 1 Y</string>
<string name="xmb_param_ffd_scale_1_z">FFD scale 1 Z</string>
<string name="xmb_param_ffd_scale_2_x">FFD scale 2 X</string>
<string name="xmb_param_ffd_scale_2_y">FFD scale 2 Y</string>
<string name="xmb_param_ffd_scale_2_z">FFD scale 2 Z</string>
<string name="xmb_param_ffd_offset_x">FFD offset X</string>
<string name="xmb_param_ffd_offset_y">FFD offset Y</string>
<string name="xmb_param_ffd_offset_z">FFD offset Z</string>
<string name="xmb_param_ffd_y_amplitude">FFD Y amplitude</string>
<string name="xmb_param_ffd_z_amplitude">FFD Z amplitude</string>
<string name="xmb_param_particle_size_variance">Particle size variance</string>
```

- [ ] **Step 6: Run tests to verify pass**

Run: `./gradlew :app:testDebugUnitTest --tests org.ghostrain.XmbPrefsTest --console=plain`

Expected: PASS, 12 tests.

- [ ] **Step 7: Commit**

```bash
git add app/src/main/java/org/ghostrain/MatrixDataStore.kt app/src/main/java/org/ghostrain/XmbPrefs.kt app/src/main/res/values/strings.xml app/src/test/java/org/ghostrain/XmbPrefsTest.kt
git commit -S -m "feat: add XMB parameter registry and float storage"
git verify-commit HEAD
```

---

### Task 2: Target-qualified JS bridge

**Files:**
- Modify: `app/src/main/assets/xmb/index.html:84-112`
- Modify: `app/src/test/java/org/ghostrain/XmbAssetsTest.kt`

**Interfaces:**
- Consumes: upstream `SPLINE_SETTINGS`, `PARTICLE_SETTINGS`, `BG_GRADIENT_PRESET_OPTIONS`.
- Produces:
  - `window.setParam(target, name, value)`
  - `window.setParams({spline:{...}, particle:{...}})`
  - `window.setPreset(id)` accepts all 25 ids.

- [ ] **Step 1: Write failing bridge assertions**

Append to `XmbAssetsTest`:

```kotlin
@Test fun `bridge exposes target-qualified parameter setters`() {
    val html = File("src/main/assets/xmb/index.html").readText()
    assertTrue(html.contains("window.setParam = function setParam(target, name, value)"))
    assertTrue(html.contains("window.setParams = function setParams(values)"))
    assertTrue(html.contains("function xmbTarget(target)"))
    assertTrue(html.contains("if (target === 'spline') return SPLINE_SETTINGS;"))
    assertTrue(html.contains("if (name === 'gradientPreset' || name === 'flowSpeed') return;"))
    assertTrue(html.contains("Number.isFinite"))
    assertTrue(html.contains("if (!values || typeof values !== 'object') return;"))
}

@Test fun `preset bridge uses every upstream gradient option`() {
    val html = File("src/main/assets/xmb/index.html").readText()
    assertTrue(html.contains("BG_GRADIENT_PRESET_OPTIONS"))
    assertTrue(html.contains("XMB_FALLBACK_PRESET = '08_night'"))
    assertFalse(html.contains("const XMB_PRESETS = ['default', '08_night', '09_night', '12_day']"))
    assertFalse(html.contains("SPLINE_SETTINGS.colorR = 37"))
}
```

Add imports if missing:

```kotlin
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
```

- [ ] **Step 2: Run test to verify failure**

Run: `./gradlew :app:testDebugUnitTest --tests org.ghostrain.XmbAssetsTest --console=plain`

Expected: FAIL on missing `window.setParam = function setParam(target, name, value)`.

- [ ] **Step 3: Replace the bridge in `index.html`**

Replace the `XMB_PRESETS`, `setPreset`, and `setSpeed` block with:

```js
const XMB_FALLBACK_PRESET = '08_night';
const XMB_PRESET_VALUES = (window.BG_GRADIENT_PRESET_OPTIONS || [])
  .map(function (opt) { return opt && opt.value; })
  .filter(function (v) { return typeof v === 'string'; });

function xmbTarget(target) {
  if (target === 'spline') return SPLINE_SETTINGS;
  if (target === 'particle') return PARTICLE_SETTINGS;
  return null;
}

window.setParam = function setParam(target, name, value) {
  const settings = xmbTarget(target);
  const numeric = Number(value);
  if (!settings || !Number.isFinite(numeric)) return;
  if (name === 'gradientPreset' || name === 'flowSpeed') return;
  if (typeof settings[name] !== 'number') return;
  settings[name] = numeric;
};

window.setParams = function setParams(values) {
  if (!values || typeof values !== 'object') return;
  ['spline', 'particle'].forEach(function (target) {
    const group = values[target];
    if (!group || typeof group !== 'object') return;
    Object.keys(group).forEach(function (name) {
      window.setParam(target, name, group[name]);
    });
  });
};

window.setPreset = function setPreset(id) {
  const preset = XMB_PRESET_VALUES.indexOf(id) >= 0 ? id : XMB_FALLBACK_PRESET;
  SPLINE_SETTINGS.gradientPreset = preset;
};

window.setSpeed = function setSpeed(percent) {
  const value = Number(percent);
  const clamped = Math.max(25, Math.min(200, value === value ? value : 100));
  const multiplier = clamped / 100;
  SPLINE_SETTINGS.flowSpeed = multiplier * 0.18;
  PARTICLE_SETTINGS.flowSpeed = multiplier * 0.18;
};
```

- [ ] **Step 4: Run bridge tests to verify pass**

Run: `./gradlew :app:testDebugUnitTest --tests org.ghostrain.XmbAssetsTest --console=plain`

Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/assets/xmb/index.html app/src/test/java/org/ghostrain/XmbAssetsTest.kt
git commit -S -m "feat: add target-qualified XMB parameter bridge"
git verify-commit HEAD
```

---

### Task 3: Engine apply path

**Files:**
- Modify: `app/src/main/java/org/ghostrain/XmbWallpaperService.kt:42-80`
- Modify: `app/src/test/java/org/ghostrain/XmbEngineSourceTest.kt`

**Interfaces:**
- Consumes: `XmbPrefs.KEY_PRESET`, `KEY_SPEED`, `KEY_SUPPORTED`, `readPreset`, `readSpeed`, `readParam`, `allParamValues`, `paramForPrefKey`; `XmbParam.target.wire`.
- Produces:
  - `applyPrefs()` sends `window.setParams({spline:..., particle:...})`, `window.setPreset(...)`, `window.setSpeed(...)`.
  - `applyParam(param)` sends one `window.setParam(...)`.
  - Listener reacts to `null` or `xmb*` keys.

- [ ] **Step 1: Write failing engine source assertions**

Append to `XmbEngineSourceTest`:

```kotlin
@Test fun `pref listener reacts to every xmb key`() {
    val listener = section(src, "private val repoListener", "override fun onCreate(")
    assertTrue(listener.contains("key == null"))
    assertTrue(listener.contains("applyPrefs()"))
    assertTrue(listener.contains("key.startsWith(\"xmb\")"))
    assertTrue(listener.contains("applyParam("))
}

@Test fun `ready apply sends all params and dedicated calls`() {
    val apply = bodyOf("private fun applyPrefs()")
    assertTrue(apply.contains("window.setParams("))
    assertTrue(apply.contains("window.setPreset("))
    assertTrue(apply.contains("window.setSpeed("))
    assertTrue(apply.contains("allParamValues()"))
}

@Test fun `single param apply is target qualified`() {
    val apply = bodyOf("private fun applyParam(")
    assertTrue(apply.contains("window.setParam("))
    assertTrue(apply.contains("param.target.wire"))
}
```

- [ ] **Step 2: Run test to verify failure**

Run: `./gradlew :app:testDebugUnitTest --tests org.ghostrain.XmbEngineSourceTest --console=plain`

Expected: FAIL with missing `applyParam` / `window.setParams`.

- [ ] **Step 3: Rewrite the listener and apply functions**

Replace `repoListener` with:

```kotlin
private val repoListener: (String?) -> Unit = { key ->
    when {
        key == null -> {
            refreshPrefs()
            applyPrefs()
        }
        key.startsWith("xmb") -> {
            when (key) {
                XmbPrefs.KEY_SUPPORTED -> Unit
                XmbPrefs.KEY_PRESET -> {
                    refreshPrefs()
                    applyPreset()
                }
                XmbPrefs.KEY_SPEED -> {
                    refreshPrefs()
                    applySpeed()
                }
                else -> XmbPrefs.paramForPrefKey(key)?.let { param ->
                    applyParam(param, XmbPrefs.readParam(param))
                }
            }
        }
    }
}
```

Replace `applyPrefs()` with:

```kotlin
private fun applyPrefs() {
    if (!jsReady) return
    val webView = this.webView ?: return
    val spline = LinkedHashMap<String, Float>()
    val particle = LinkedHashMap<String, Float>()
    for ((param, value) in XmbPrefs.allParamValues()) {
        when (param.target) {
            XmbTarget.SPLINE -> spline[param.key] = value
            XmbTarget.PARTICLE -> particle[param.key] = value
        }
    }
    val splineJson = spline.entries.joinToString(",") { "\"${it.key}\":${it.value}" }
    val particleJson = particle.entries.joinToString(",") { "\"${it.key}\":${it.value}" }
    val script = "window.setParams({spline:{$splineJson},particle:{$particleJson}});" +
            "window.setPreset(\"$preset\");window.setSpeed($speed);"
    webView.evaluateJavascript(script, null)
}

private fun applyParam(param: XmbParam, value: Float) {
    if (!jsReady) return
    val webView = this.webView ?: return
    webView.evaluateJavascript(
            "window.setParam(\"${param.target.wire}\", \"${param.key}\", $value)",
            null
    )
}

private fun applyPreset() {
    if (!jsReady) return
    webView?.evaluateJavascript("window.setPreset(\"$preset\")", null)
}

private fun applySpeed() {
    if (!jsReady) return
    webView?.evaluateJavascript("window.setSpeed($speed)", null)
}
```

- [ ] **Step 4: Run engine tests to verify pass**

Run: `./gradlew :app:testDebugUnitTest --tests org.ghostrain.XmbEngineSourceTest --console=plain`

Expected: PASS, 9 tests.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/org/ghostrain/XmbWallpaperService.kt app/src/test/java/org/ghostrain/XmbEngineSourceTest.kt
git commit -S -m "feat: apply every XMB parameter from the engine"
git verify-commit HEAD
```

---

### Task 4: Float slider, preset dropdown, curated controls

**Files:**
- Modify: `app/src/main/java/org/ghostrain/SettingsControls.kt`
- Modify: `app/src/main/java/org/ghostrain/XmbScreen.kt`
- Modify: `app/src/test/java/org/ghostrain/XmbPrefsTest.kt` (only if a missing pure assertion is needed)

**Interfaces:**
- Consumes: `XmbPrefs.params`, `curatedParams`, `readParam`, `writeParam`, `readPreset`, `writePreset`, `readSpeed`, `writeSpeed`, `XmbParam`.
- Produces:
  - `XmbFloatSlider(label, value, min, max, step, decimals, onValue)`
  - `PresetPicker(current: String)` private composable.

- [ ] **Step 1: Add a pure formatting/snapping test**

Append to `XmbPrefsTest`:

```kotlin
@Test fun `param values clamp into their range`() {
    val brightness = XmbPrefs.params.first { it.key == "brightness" }
    assertEquals(0f, XmbPrefs.clampParam(brightness, -5f))
    assertEquals(2f, XmbPrefs.clampParam(brightness, 5f))
    assertEquals(1.25f, XmbPrefs.clampParam(brightness, 1.25f))
    assertEquals(brightness.default, XmbPrefs.clampParam(brightness, Float.NaN))
}
```

`XmbPrefs.clampParam` is provided by Task 1; this test only pins its behavior.

- [ ] **Step 2: Run test to verify failure**

Run: `./gradlew :app:testDebugUnitTest --tests org.ghostrain.XmbPrefsTest --console=plain`

Expected: FAIL with unresolved `clampParam`.

- [ ] **Step 3: Implement `XmbFloatSlider` in `SettingsControls.kt`**

Add import (the file already imports `kotlin.math.roundToInt`):

```kotlin
import java.util.Locale
```

Add below `HudSlider`:

```kotlin
@Composable
internal fun XmbFloatSlider(
        label: String,
        value: Float,
        min: Float,
        max: Float,
        step: Float,
        decimals: Int,
        onValue: (Float) -> Unit
) {
    val shown = value.coerceIn(min, max)
    Column(modifier = Modifier.fillMaxWidth()) {
        Text("$label: ${formatXmbValue(shown, decimals)}")
        Slider(
                value = shown,
                onValueChange = { raw ->
                    val snapped = ((raw - min) / step).roundToInt() * step + min
                    onValue(snapped.coerceIn(min, max))
                },
                valueRange = min..max,
                modifier = Modifier.fillMaxWidth()
        )
    }
}

private fun formatXmbValue(value: Float, decimals: Int): String =
        String.format(Locale.US, "%.${decimals}f", value)
```

- [ ] **Step 4: Replace `XmbScreen.kt` with the dropdown and curated sections**

Add imports:

```kotlin
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
```

Use this private helper and section body:

```kotlin
private fun presetMonth(id: String): String = id.substringBefore('_')
```

`PresetPicker`:

```kotlin
@Composable
private fun PresetPicker(current: String) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Button(
                onClick = { expanded = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        ) {
            Text(
                    when {
                        current == "default" -> stringResource(R.string.xmb_preset_original)
                        current.endsWith("_day") ->
                            stringResource(R.string.xmb_preset_day, presetMonth(current))
                        current.endsWith("_night") ->
                            stringResource(R.string.xmb_preset_night, presetMonth(current))
                        else -> stringResource(R.string.xmb_preset_original)
                    }
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                    text = { Text(stringResource(R.string.xmb_preset_original)) },
                    onClick = { XmbPrefs.writePreset("default"); expanded = false }
            )
            Text(stringResource(R.string.xmb_group_day), modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            for (m in 1..12) {
                val id = "%02d_day".format(m)
                DropdownMenuItem(
                        text = { Text(stringResource(R.string.xmb_preset_day, presetMonth(id))) },
                        onClick = { XmbPrefs.writePreset(id); expanded = false }
                )
            }
            Text(stringResource(R.string.xmb_group_night), modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            for (m in 1..12) {
                val id = "%02d_night".format(m)
                DropdownMenuItem(
                        text = { Text(stringResource(R.string.xmb_preset_night, presetMonth(id))) },
                        onClick = { XmbPrefs.writePreset(id); expanded = false }
                )
            }
        }
    }
}
```

Section body:

```kotlin
val preset = remember(snapshotVersion) { XmbPrefs.readPreset() }
val speed = remember(snapshotVersion) { XmbPrefs.readSpeed() }

Column(...) {
    DetailHeader(title = stringResource(R.string.title_xmb))
    if (!supported) Text(stringResource(R.string.xmb_unsupported))
    Text(stringResource(R.string.xmb_group_background))
    PresetPicker(preset)
    Spacer(Modifier.height(8.dp))
    if (preset == "default") {
        for (param in XmbPrefs.curatedParams.filter { it.group == XmbGroup.TINT }) {
            XmbParamRow(param, snapshotVersion)
        }
    }
    HudSlider(
            label = stringResource(R.string.xmb_speed),
            value = speed,
            min = XmbPrefs.MIN_SPEED,
            max = XmbPrefs.MAX_SPEED,
            suffix = "%",
            onValue = { XmbPrefs.writeSpeed(it) }
    )
    Text(stringResource(R.string.xmb_group_wave))
    for (param in XmbPrefs.curatedParams.filter { it.group == XmbGroup.WAVE }) {
        XmbParamRow(param, snapshotVersion)
    }
    Text(stringResource(R.string.xmb_group_particles))
    for (param in XmbPrefs.curatedParams.filter { it.group == XmbGroup.PARTICLES }) {
        XmbParamRow(param, snapshotVersion)
    }
}
```

`XmbParamRow`:

```kotlin
@Composable
private fun XmbParamRow(param: XmbParam, snapshotVersion: Int) {
    val value = remember(snapshotVersion) { XmbPrefs.readParam(param) }
    XmbFloatSlider(
            label = stringResource(param.labelRes),
            value = value,
            min = param.min,
            max = param.max,
            step = param.step,
            decimals = param.decimals,
            onValue = { XmbPrefs.writeParam(param, it) }
    )
}
```

- [ ] **Step 5: Run tests and compile**

Run: `./gradlew :app:testDebugUnitTest --tests org.ghostrain.XmbPrefsTest :app:compileDebugKotlin --console=plain`

Expected: PASS / BUILD SUCCESSFUL.

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/org/ghostrain/SettingsControls.kt app/src/main/java/org/ghostrain/XmbScreen.kt app/src/main/java/org/ghostrain/XmbPrefs.kt app/src/test/java/org/ghostrain/XmbPrefsTest.kt
git commit -S -m "feat: add XMB preset picker and curated controls"
git verify-commit HEAD
```

---

### Task 5: Advanced section and reset

**Files:**
- Modify: `app/src/main/java/org/ghostrain/XmbScreen.kt`
- Modify: `app/src/main/res/values/strings.xml` only if a missing reset string is found

**Interfaces:**
- Consumes: `XmbPrefs.advancedParams`, `XmbAdvancedGroup`, `XmbPrefs.resetAll`.
- Produces: collapsible Advanced UI and reset confirmation.

- [ ] **Step 1: Add advanced and reset UI**

Add to `XmbSection` state:

```kotlin
var advancedOpen by remember { mutableStateOf(false) }
var showReset by remember { mutableStateOf(false) }
```

Pass reset to the header:

```kotlin
DetailHeader(
        title = stringResource(R.string.title_xmb),
        resetDescription = stringResource(R.string.xmb_reset_description),
        onReset = { showReset = true }
)
```

After the particles group, add:

```kotlin
Spacer(Modifier.height(8.dp))
TextButton(
        onClick = { advancedOpen = !advancedOpen },
        modifier = Modifier.fillMaxWidth()
) {
    Text(stringResource(if (advancedOpen) R.string.xmb_advanced_hide else R.string.xmb_advanced_toggle))
}
if (advancedOpen) {
    val groups = listOf(
            R.string.xmb_advanced_wave_model to XmbAdvancedGroup.WAVE_MODEL,
            R.string.xmb_advanced_reverse_pipeline to XmbAdvancedGroup.REVERSE_PIPELINE,
            R.string.xmb_advanced_distortion_ffd to XmbAdvancedGroup.DISTORTION_FFD,
            R.string.xmb_advanced_particle_extras to XmbAdvancedGroup.PARTICLE_EXTRAS
    )
    for ((titleRes, group) in groups) {
        Text(stringResource(titleRes))
        for (param in XmbPrefs.advancedParams.filter { it.advancedGroup == group }) {
            XmbParamRow(param, snapshotVersion)
        }
    }
}
```

Add the reset dialog at the end of the composable:

```kotlin
if (showReset) {
    AlertDialog(
            onDismissRequest = { showReset = false },
            title = { Text(stringResource(R.string.xmb_reset_dialog_title)) },
            text = { Text(stringResource(R.string.xmb_reset_dialog_text)) },
            confirmButton = {
                TextButton(
                        onClick = {
                            XmbPrefs.resetAll()
                            showReset = false
                        }
                ) { Text(stringResource(R.string.action_reset)) }
            },
            dismissButton = {
                TextButton(onClick = { showReset = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
    )
}
```

Add imports:

```kotlin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
```

- [ ] **Step 2: Compile and run tests**

Run: `./gradlew :app:testDebugUnitTest :app:compileDebugKotlin --console=plain`

Expected: PASS / BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/org/ghostrain/XmbScreen.kt app/src/main/res/values/strings.xml
git commit -S -m "feat: add XMB advanced controls and reset"
git verify-commit HEAD
```

---

### Task 6: Backup coverage and full verification

**Files:**
- Modify: `app/src/test/java/org/ghostrain/SettingsBackupTest.kt`

**Interfaces:**
- Consumes: `XmbPrefs.params`, `XmbPrefs.prefKey`, `SettingsBackup.serialize/parse`.
- Produces: no production change; verification only.

- [ ] **Step 1: Add round-trip coverage for every XMB param**

Append:

```kotlin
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
```

- [ ] **Step 2: Run backup tests**

Run: `./gradlew :app:testDebugUnitTest --tests org.ghostrain.SettingsBackupTest --console=plain`

Expected: PASS.

- [ ] **Step 3: Run full tests and both builds**

Run: `./gradlew :app:testDebugUnitTest assembleDebug assembleRelease --console=plain`

Expected: BUILD SUCCESSFUL, 0 failures/errors; both APKs produced.

- [ ] **Step 4: Commit**

```bash
git add app/src/test/java/org/ghostrain/SettingsBackupTest.kt
git commit -S -m "test: cover XMB parameters in settings backup"
git verify-commit HEAD
```

---

### Task 7: Device verification

**Files:** none.

- [ ] **Step 1: Install the debug APK on a real device**

Run: `adb -s <device-serial> install -r app/build/outputs/apk/debug/app-debug.apk`

- [ ] **Step 2: Exercise the XMB controls**

Check:

- Every preset renders and switches live.
- Tint changes only affect Original.
- Every curated and advanced slider applies live.
- Reset restores defaults.
- Particle count/opacity/size respond.
- No upstream control panels appear.
- Hidden surface pauses animation; resume does not jump.
- Rotation resizes without recreating the WebView.

If any check fails, fix the owning task and commit that fix separately.

- [ ] **Step 3: No commit**

Verification produces no source change.
