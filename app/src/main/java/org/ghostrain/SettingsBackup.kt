// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

/**
 * Versioned, pure-Kotlin codec for user settings export/import. It carries
 * every pref value the app understands, including unknown/dormant keys, but
 * excludes the two app-level update-prompt tracking keys. Invalid input is
 * rejected before the caller applies anything.
 */
object SettingsBackup {

    const val FORMAT = "ghost-rain-settings"
    const val VERSION = 1

    private val EXCLUDED = setOf(
            AppPrefs.LAST_APPLIED_VERSION,
            AppPrefs.UPDATE_PROMPT_DISMISSED,
            AppPrefs.PENDING_PICKER_ENGINE
    )

    fun serialize(snapshot: Map<String, Any?>): String {
        val sb = StringBuilder("{\"format\":")
        JsonCodec.writeStringInto(FORMAT, sb)
        sb.append(",\"version\":").append(VERSION).append(",\"values\":{")
        var first = true
        for ((key, value) in snapshot) {
            val json = when (value) {
                is Boolean -> if (value) "true" else "false"
                is Int, is Long, is Float -> value.toString()
                is String -> buildString { JsonCodec.writeStringInto(value, this) }
                else -> continue // null or unsupported: never written
            }
            if (key in EXCLUDED) continue
            if (!first) sb.append(',')
            first = false
            JsonCodec.writeStringInto(key, sb)
            sb.append(':').append(json)
        }
        return sb.append("}}").toString()
    }

    fun parse(raw: String): Map<String, Any> {
        val root = JsonCodec.read(raw) as? Map<*, *>
                ?: throw IllegalArgumentException("Backup is not a JSON object")
        if (root["format"] != FORMAT) throw IllegalArgumentException("Unknown backup format")
        val version = root["version"] as? Number
                ?: throw IllegalArgumentException("Missing backup version")
        if (version !is Int && version !is Long) {
            throw IllegalArgumentException("Backup version must be an integer")
        }
        if (version.toLong() != VERSION.toLong()) {
            throw IllegalArgumentException("Unsupported backup version")
        }
        @Suppress("UNCHECKED_CAST")
        val values = root["values"] as? Map<*, *>
                ?: throw IllegalArgumentException("Missing backup values")
        val out = LinkedHashMap<String, Any>()
        for ((key, value) in values) {
            if (key !is String || key in EXCLUDED) continue
            when (value) {
                is Boolean -> out[key] = value
                is String -> out[key] = value
                is Long, is Int -> {
                    val n = value.toLong()
                    // JSON has no integer width: in-range values normalize to
                    // Int (the app's common case); larger ones stay Long.
                    out[key] = if (n in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()) n.toInt() else n
                }
                is Number -> out[key] = value.toFloat()
                else -> Unit // null or nested value: skip, never fail the whole import
            }
        }
        return out
    }
}
