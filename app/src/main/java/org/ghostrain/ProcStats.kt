// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import java.util.Locale

/**
 * Pure parsing and formatting for the HUD's system stats: `/proc` readers,
 * the 8-cell progress bar, and the uptime string. No Android dependency, so
 * the engine and the unit tests share one implementation.
 */
object ProcStats {

    /** One `/proc/stat` CPU sample: idle jiffies and total jiffies. */
    data class CpuSample(val idle: Long, val total: Long)

    /**
     * Returns `[MemTotal, AnonPages]` in kB from `/proc/meminfo` lines, or
     * null when either field is missing. `AnonPages` is what Android reports
     * as "used" (cache and reclaimable memory count as free).
     */
    fun parseMeminfo(lines: Sequence<String>): LongArray? {
        var total = -1L
        var anon = -1L
        for (line in lines) {
            when {
                line.startsWith("MemTotal:") -> total = digits(line)
                line.startsWith("AnonPages:") -> anon = digits(line)
            }
            if (total > 0 && anon >= 0) return longArrayOf(total, anon)
        }
        return null
    }

    /** Parses the aggregate `cpu` line of `/proc/stat`; null for any other line. */
    fun parseCpuLine(line: String): CpuSample? {
        val tokens = line.trim().split(' ').filter { it.isNotEmpty() }
        if (tokens.size < 5 || tokens[0] != "cpu") return null
        val values = tokens.drop(1).map { it.toLongOrNull() ?: return null }
        return CpuSample(idle = values[3], total = values.sum())
    }

    /** Busy percentage between two samples; -1 when not computable. */
    fun cpuPercent(prev: CpuSample?, cur: CpuSample): Int {
        if (prev == null) return -1
        val dt = cur.total - prev.total
        val di = cur.idle - prev.idle
        if (dt <= 0) return -1
        return ((dt - di) * 100 / dt).toInt().coerceIn(0, 100)
    }

    /** 8-cell bar: `#` for filled cells, middle dot for empty. */
    fun bar(pct: Int): String {
        val n = 8
        val filled = maxOf(0, minOf(n, (pct * n + 50) / 100))
        val sb = StringBuilder("[")
        for (i in 0 until n) sb.append(if (i < filled) '#' else '\u00B7')
        return sb.append(']').toString()
    }

    fun gib(bytes: Long): Long = bytes / (1024L * 1024L * 1024L)

    /** `3d 04:12` for a day or more, `04:12` below that. */
    fun uptime(seconds: Long): String {
        val d = seconds / 86400
        var rem = seconds % 86400
        val hh = rem / 3600
        rem %= 3600
        val mm = rem / 60
        val clock = String.format(Locale.US, "%02d:%02d", hh, mm)
        return if (d > 0) "${d}d $clock" else clock
    }

    private fun digits(line: String): Long {
        var value = 0L
        var found = false
        for (c in line) {
            if (c in '0'..'9') {
                value = value * 10 + (c - '0')
                found = true
            }
        }
        return if (found) value else -1L
    }
}
