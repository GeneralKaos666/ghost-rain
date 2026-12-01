// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

/**
 * Builds the JS that pushes every registry parameter plus the preset and speed
 * in one evaluateJavascript round trip. Pure so the payload shape is testable.
 */
internal fun xmbApplyScript(values: Map<XmbParam, Float>, preset: String, speed: Int): String {
    val spline = linkedMapOf<String, Float>()
    val particle = linkedMapOf<String, Float>()
    for ((param, value) in values) {
        when (param.target) {
            XmbTarget.SPLINE -> spline[param.key] = value
            XmbTarget.PARTICLE -> particle[param.key] = value
        }
    }
    val splineJson = spline.entries.joinToString(",") { "\"${it.key}\":${it.value}" }
    val particleJson = particle.entries.joinToString(",") { "\"${it.key}\":${it.value}" }
    return "window.setParams({spline:{$splineJson},particle:{$particleJson}});" +
            "window.setPreset(\"$preset\");window.setSpeed($speed);"
}
