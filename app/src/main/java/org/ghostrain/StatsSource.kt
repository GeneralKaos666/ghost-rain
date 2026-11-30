// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.StatFs
import android.os.SystemClock
import android.util.Log
import java.io.RandomAccessFile
import java.net.NetworkInterface
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Collects the HUD's stat lines away from the wallpaper's frame thread.
 *
 * One request at a time runs on a single background thread; the result is
 * posted back to the caller's handler. Binder calls (`allNetworks`,
 * `linkProperties`, battery broadcast) therefore never stall a frame.
 */
private const val TAG = "GhostRain"

internal class StatsSource(private val context: Context) {

    /** One gather result: the visible lines plus the resolved paint colors. */
    data class HudFrame(
            val lines: Array<String>,
            val textColor: Int,
            val panelColor: Int
    )

    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "ghost-rain-stats").apply { isDaemon = true }
    }
    private val busy = AtomicBoolean(false)
    private var dynText = HudPalette.LEGACY_TEXT_COLOR
    private var dynPanel = HudPalette.LEGACY_PANEL_COLOR
    private var cpuPrev: ProcStats.CpuSample? = null
    private var cpuPercent = -1

    /**
     * Gather once and deliver [HudFrame] on [onMain]'s thread. A request
     * arriving while one is in flight is dropped: the caller polls at most
     * once per second.
     */
    fun request(locked: Boolean, onMain: Handler, onResult: (HudFrame) -> Unit) {
        if (!busy.compareAndSet(false, true)) return
        executor.execute {
            val frame = try {
                buildFrame(locked)
            } catch (e: Exception) {
                Log.w(TAG, "HUD stat gather failed", e)
                HudFrame(emptyArray(), HudPalette.LEGACY_TEXT_COLOR, HudPalette.LEGACY_PANEL_COLOR)
            }
            onMain.post {
                busy.set(false)
                onResult(frame)
            }
        }
    }

    fun shutdown() {
        executor.shutdownNow()
    }

    private fun buildFrame(locked: Boolean): HudFrame {
        val lines = gatherStats(locked)
        val dynamic = MatrixDataStore.getBoolean(
                HudPrefs.keyOf("hudDynamic"), HudPrefs.HUD_DYNAMIC_DEFAULT)
        if (dynamic) refreshDynamicColors()
        // Opt-in Material You HUD: toggle OFF keeps the legacy paint values
        // byte-identical; toggle ON derives text/panel from the system palette.
        val colors = if (dynamic) HudPalette.colors(true, dynText, dynPanel)
                else HudPalette.colors(false, 0, 0)
        return HudFrame(lines, colors.text, colors.panel)
    }

    private fun gatherStats(locked: Boolean): Array<String> {
        val out = mutableListOf<String>()
        val order = HudPrefs.orderKeys(
                MatrixDataStore.getString(HudPrefs.keyOf("order"), HudPrefs.DEFAULT_ORDER))
        for (key in order) {
            if (!elOn(key)) continue
            val line = lineFor(key, locked)
            if (line != null) out.add(line)
        }
        return out.toTypedArray()
    }

    private fun lineFor(key: String, locked: Boolean): String? {
        return when (key) {
            "title" -> HudLines.titleOrNull(
                MatrixDataStore.getString(HudPrefs.keyOf("title"), HudPrefs.TITLE_DEFAULT)
            )
            "ram" -> {
                try {
                    val total: Long
                    val used: Long
                    val m = memInfo()   // {MemTotal, AnonPages} kB - matches Settings' used
                    if (m != null) {
                        total = m[0]
                        used = m[1]
                    } else {
                        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                        val mi = ActivityManager.MemoryInfo()
                        am.getMemoryInfo(mi)
                        total = mi.totalMem
                        used = mi.totalMem - mi.availMem
                    }
                    val pct = (used * 100 / maxOf(1L, total)).toInt()
                    "RAM  ${ProcStats.bar(pct)} $pct%"
                } catch (_: Exception) { null }
            }
            "disk" -> {
                try {
                    val fs = StatFs(Environment.getDataDirectory().path)
                    val total = fs.totalBytes
                    val free = fs.availableBytes
                    val pct = ((total - free) * 100 / maxOf(1L, total)).toInt()
                    "DISK ${ProcStats.bar(pct)} ${ProcStats.gib(total - free)}/${ProcStats.gib(total)}G"
                } catch (_: Exception) { null }
            }
            "bat" -> {
                try {
                    val b = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                    if (b != null) {
                        val lvl = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                        val scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                        val status = b.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                        val chg = status == BatteryManager.BATTERY_STATUS_CHARGING
                                || status == BatteryManager.BATTERY_STATUS_FULL
                        val pct = (lvl * 100 / maxOf(1, scale)).toInt()
                        "BAT  ${ProcStats.bar(pct)} $pct%" + if (chg) " +" else ""
                    } else null
                } catch (_: Exception) { null }
            }
            "cpu" -> cpu()
            "net" -> {
                val detail = netDetail()
                HudLines.netLine(
                    ip(),
                    locked = locked,
                    redact = MatrixDataStore.getBoolean(HudPrefs.keyOf("redactIp"), true),
                    transport = detail.transport,
                    ssid = detail.ssid,
                    signalLevel = detail.signalLevel
                )
            }
            "up" -> "UP   ${ProcStats.uptime(SystemClock.elapsedRealtime() / 1000)}"
            else -> null
        }
    }

    private fun elOn(name: String): Boolean {
        return MatrixDataStore.getBoolean(HudPrefs.keyOf("el_$name"), true)
    }

    /** Material You palette for the opt-in dynamic HUD, or keeps the last good values. */
    private fun refreshDynamicColors() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        try {
            dynText = context.getColor(android.R.color.system_accent1_200)
            val base = context.getColor(android.R.color.system_neutral1_900)
            dynPanel = (base and 0x00FFFFFF) or 0xC8000000.toInt()
        } catch (_: Exception) {
            // Unresolvable palette (unlikely): keep legacy/last colors.
        }
    }

    /** NET-line detail; all-null when nothing is known. */
    private data class NetDetail(
            val transport: String?,
            val ssid: String?,
            val signalLevel: Int
    )

    /**
     * Transport label plus Wi-Fi SSID/signal using only the existing
     * `ACCESS_NETWORK_STATE` / `ACCESS_WIFI_STATE` permissions. No
     * location permission is requested, so on modern Android the SSID
     * commonly reads `<unknown ssid>` — handled gracefully by falling
     * back to the transport label only (see [HudLines.cleanSsid]).
     */
    private fun netDetail(): NetDetail {
        val none = NetDetail(null, null, -1)
        try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE)
                    as? ConnectivityManager ?: return none
            val active = cm.activeNetwork ?: return none
            val nc = cm.getNetworkCapabilities(active) ?: return none
            val transport = when {
                nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                nc.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cell"
                nc.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "eth"
                else -> return none
            }
            if (transport != "Wi-Fi") return NetDetail(transport, null, -1)
            @Suppress("DEPRECATION")
            val info = try {
                (context.getSystemService(Context.WIFI_SERVICE) as? WifiManager)
                        ?.connectionInfo
            } catch (_: Exception) { null }
            val ssid = HudLines.cleanSsid(info?.ssid) ?: return NetDetail(transport, null, -1)
            // Two-arg overload is deprecated but the only spelling that works
            // back to minSdk 26 with an explicit level count.
            @Suppress("DEPRECATION")
            val level = try {
                WifiManager.calculateSignalLevel(info!!.rssi, 5).coerceIn(0, 4)
            } catch (_: Exception) { -1 }
            return NetDetail(transport, ssid, level)
        } catch (_: Exception) {
            return none
        }
    }

    /**
     * Returns {MemTotal, AnonPages} from /proc/meminfo. "Used" = AnonPages
     * (anonymous app memory), which matches the figure Android/GrapheneOS
     * Settings reports as used (cache + reclaimable count as free).
     */
    private fun memInfo(): LongArray? {
        try {
            RandomAccessFile("/proc/meminfo", "r").use { r ->
                return ProcStats.parseMeminfo(generateSequence { r.readLine() })
            }
        } catch (_: Exception) { }
        return null
    }

    // allNetworks is deprecated with no enumeration replacement; the priority
    // scan needs the full list, so keep + suppress.
    @Suppress("DEPRECATION")
    private fun ip(): String? {
        // Examine ALL networks and prefer Wi-Fi by transport (cellular often stays
        // up after a Wi-Fi switch, and getActiveNetwork() can lag on cellular).
        val candidates = mutableListOf<NetFormat.AddrCandidate>()
        try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            if (cm != null) {
                for (n in cm.allNetworks) {
                    val nc = cm.getNetworkCapabilities(n) ?: continue
                    val lp = cm.getLinkProperties(n) ?: continue
                    // Skip VPNs (Tailscale etc.) - their network reports the underlying
                    // transport, so its tunnel IP was masquerading as the Wi-Fi IP.
                    if (nc.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
                    val kind = when {
                        nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                                || nc.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ->
                            NetFormat.TransportKind.WIFI
                        nc.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ->
                            NetFormat.TransportKind.CELL
                        else -> NetFormat.TransportKind.OTHER
                    }
                    for (la in lp.linkAddresses) {
                        val a = la.address ?: continue
                        if (a.isLoopbackAddress || a.isLinkLocalAddress) continue
                        val host = a.hostAddress ?: continue
                        val v6 = host.indexOf(':') >= 0
                        candidates.add(NetFormat.AddrCandidate(
                                kind = kind,
                                host = if (v6) NetFormat.prettyV6(host) else host,
                                ipv6 = v6
                        ))
                    }
                }
            }
        } catch (_: Exception) { }
        return NetFormat.pickAddress(candidates) { fallbackIp() }
    }

    /** Fallback IP detection: enumerate interfaces directly, then try WifiManager. */
    // connectionInfo/ipAddress are deprecated but remain the only fallback
    // path that works back to minSdk 26.
    @Suppress("DEPRECATION")
    private fun fallbackIp(): String? {
        var wifi: String? = null
        var other: String? = null
        var v6: String? = null
        try {
            val ifs = NetworkInterface.getNetworkInterfaces()
            while (ifs != null && ifs.hasMoreElements()) {
                val ni = ifs.nextElement()
                try { if (ni.isLoopback || !ni.isUp) continue } catch (_: Exception) { continue }
                val addrs = ni.inetAddresses
                while (addrs.hasMoreElements()) {
                    val a = addrs.nextElement()
                    if (a.isLoopbackAddress || a.isLinkLocalAddress) continue
                    val host = a.hostAddress ?: continue
                    if (host.indexOf(':') >= 0) {           // IPv6 (globally routable off Wi-Fi)
                        if (v6 == null) v6 = NetFormat.prettyV6(host)
                        continue
                    }
                    val nm = ni.name
                    if (nm != null && nm.startsWith("wlan")) wifi = host   // prefer Wi-Fi LAN
                    else if (other == null) other = host
                }
            }
        } catch (_: Exception) { }
        if (wifi != null) return wifi
        if (other != null) return other
        try {
            val wm = context.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            if (wm != null) {
                val v = wm.connectionInfo.ipAddress
                if (v != 0) return "${v and 0xff}.${(v shr 8) and 0xff}.${(v shr 16) and 0xff}.${(v shr 24) and 0xff}"
            }
        } catch (_: Exception) { }
        return v6   // IPv6 fallback (e.g. IPv6-only cellular)
    }

    private fun cpu(): String {
        try {
            RandomAccessFile("/proc/stat", "r").use { r ->
                val sample = ProcStats.parseCpuLine(r.readLine() ?: return@use) ?: return@use
                cpuPercent = ProcStats.cpuPercent(cpuPrev, sample)
                cpuPrev = sample
                if (cpuPercent >= 0) return "CPU  ${ProcStats.bar(cpuPercent)} $cpuPercent%"
            }
        } catch (_: Exception) { }
        return "CPU  ${Runtime.getRuntime().availableProcessors()} cores"
    }
}
