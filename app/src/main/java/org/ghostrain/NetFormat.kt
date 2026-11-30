// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

/**
 * Pure address formatting and selection for the HUD's NET line: compact
 * IPv6 rendering and the IPv4-before-IPv6, Wi-Fi-before-cellular priority.
 */
object NetFormat {

    enum class TransportKind { WIFI, CELL, OTHER }

    /** One candidate address plus the transport class it arrived on. */
    data class AddrCandidate(
            val kind: TransportKind,
            val host: String,
            val ipv6: Boolean
    )

    /**
     * Compact IPv6 for the HUD: first two groups, `..`, then the last two
     * (e.g. `2607:fb90:..:5678:9abc`). Unparsable input is returned as-is.
     */
    fun prettyV6(raw: String): String {
        return try {
            val g = expandV6(raw.split("%")[0])
            if (g != null) "${g[0]}:${g[1]}:..:${g[6]}:${g[7]}"
            else raw
        } catch (_: Exception) {
            raw
        }
    }

    /**
     * Expand an IPv6 (handling `::` and a `%zone`) to eight leading-zero-stripped
     * hex groups, or null when the input is not a full 8-group address.
     */
    fun expandV6(host: String): Array<String>? {
        return try {
            val h = host.substringBefore('%')
            val groups = mutableListOf<String>()
            val dc = h.indexOf("::")
            if (dc >= 0) {
                val left = h.substring(0, dc)
                val right = h.substring(dc + 2)
                val l = if (left.isEmpty()) emptyArray() else left.split(":").toTypedArray()
                val r = if (right.isEmpty()) emptyArray() else right.split(":").toTypedArray()
                groups.addAll(l)
                for (z in 0 until 8 - l.size - r.size) groups.add("0")
                groups.addAll(r)
            } else {
                groups.addAll(h.split(":"))
            }
            if (groups.size != 8) return null
            Array(8) { i -> Integer.toHexString(Integer.parseInt(groups[i], 16) and 0xffff) }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Pick the address to show. Priority: Wi-Fi v4, other v4, cell v4,
     * Wi-Fi v6, other v6, cell v6, then [fallback]. Within one priority the
     * first candidate wins.
     */
    fun pickAddress(candidates: List<AddrCandidate>, fallback: () -> String?): String? {
        val priority: List<Pair<Boolean, TransportKind>> = listOf(
                false to TransportKind.WIFI,
                false to TransportKind.OTHER,
                false to TransportKind.CELL,
                true to TransportKind.WIFI,
                true to TransportKind.OTHER,
                true to TransportKind.CELL
        )
        for ((ipv6, kind) in priority) {
            candidates.firstOrNull { it.ipv6 == ipv6 && it.kind == kind }
                    ?.let { return it.host }
        }
        return fallback()
    }
}
