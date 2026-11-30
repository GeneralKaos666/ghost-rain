// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

/**
 * A named HUD config snapshot: the layout's [name], the boolean flags
 * ([bools], e.g. `hud`, `el_ram`, `redactIp`), the integer geometry
 * ([ints], e.g. `hudX`, `hudPos`, `hudScale`), and the [title] text.
 * One config serves both the home and the lock screen.
 */
data class LayoutSnapshot(
        val name: String,
        val bools: Map<String, Boolean>,
        val ints: Map<String, Int>,
        val title: String
)

/**
 * Single source of named-layout persistence, shared by every Settings screen.
 * The wire format is a JSON array of objects with string/boolean/number
 * fields — the shape earlier builds wrote via `org.json.JSONArray` — so
 * snapshots stored by older builds load unchanged, and unknown fields round
 * trip verbatim.
 *
 * Pure Kotlin with no Android dependency so it runs on the JVM unit-test
 * source set. [JsonCodec] handles the small JSON subset this needs.
 */
object LayoutsRepo {

    /**
     * Parse the `layouts` pref string. Corrupt input (not JSON, not an array,
     * wrong-typed elements) loads as an empty list rather than throwing, so a
     * damaged pref can never break Settings startup.
     */
    fun load(raw: String?): List<LayoutSnapshot> {
        if (raw.isNullOrBlank()) return emptyList()
        val parsed = try {
            JsonCodec.read(raw.trim())
        } catch (_: Exception) {
            return emptyList()
        }
        if (parsed !is List<*>) return emptyList()
        return parsed.mapNotNull { element ->
            if (element !is Map<*, *>) return@mapNotNull null
            val name = element["name"] as? String ?: ""
            val title = element["title"] as? String ?: ""
            val bools = LinkedHashMap<String, Boolean>()
            val ints = LinkedHashMap<String, Int>()
            for ((k, v) in element) {
                if (k !is String || k == "name" || k == "title") continue
                when (v) {
                    is Boolean -> bools[k] = v
                    is Number -> ints[k] = v.toInt()
                }
            }
            LayoutSnapshot(name, bools, ints, title)
        }
    }

    /** Serialize snapshots back to the `layouts` pref string. */
    fun serialize(list: List<LayoutSnapshot>): String {
        val sb = StringBuilder("[")
        list.forEachIndexed { index, s ->
            if (index > 0) sb.append(',')
            sb.append('{')
            var first = true
            fun rawField(key: String, valueJson: String) {
                if (!first) sb.append(',')
                first = false
                JsonCodec.writeStringInto(key, sb)
                sb.append(':')
                sb.append(valueJson)
            }
            fun strField(key: String, value: String) =
                    rawField(key, buildString { JsonCodec.writeStringInto(value, this) })
            // Field order mirrors the legacy save order: name, flags, geometry, title.
            strField("name", s.name)
            for ((k, v) in s.bools) rawField(k, if (v) "true" else "false")
            for ((k, v) in s.ints) rawField(k, v.toString())
            strField("title", s.title)
            sb.append('}')
        }
        return sb.append(']').toString()
    }
}
