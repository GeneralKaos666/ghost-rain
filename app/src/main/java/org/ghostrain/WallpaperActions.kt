// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast

private const val XMB_SERVICE_CLASS = "org.ghostrain.XmbWallpaperService"

private fun rainComponent(context: Context): ComponentName =
    ComponentName(context, MatrixWallpaperService::class.java)

private fun xmbComponent(context: Context): ComponentName =
    ComponentName(context.packageName, XMB_SERVICE_CLASS)

/** Launch the system live-wallpaper picker for Ghost Rain, with fallbacks. */
internal fun setWallpaper(context: Context) = setRainWallpaper(context)

/** Launch the picker for the rain engine. */
internal fun setRainWallpaper(context: Context) = setWallpaper(context, rainComponent(context))

/** Launch the picker for the XMB engine. */
internal fun setXmbWallpaper(context: Context) = setWallpaper(context, xmbComponent(context))

/** Launch the system live-wallpaper picker for one Ghost Rain component, with fallbacks. */
internal fun setWallpaper(context: Context, component: ComponentName) {
    try {
        val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
            putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, component)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        try {
            context.startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
        } catch (_: Exception) {
            toast(context, context.getString(R.string.set_wallpaper_fallback))
        }
    }
}

/**
 * Whether [component] is active on [which].
 * Returns null when the platform cannot report that screen below API 34.
 */
internal fun isWallpaperActive(context: Context, which: Int, component: ComponentName): Boolean? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        return try {
            WallpaperManager.getInstance(context).getWallpaperInfo(which)?.component == component
        } catch (_: Exception) {
            false
        }
    }
    if (which != WallpaperManager.FLAG_SYSTEM) return null
    return try {
        WallpaperManager.getInstance(context).wallpaperInfo?.component == component
    } catch (_: Exception) {
        false
    }
}

/** True when Ghost Rain is the live wallpaper currently set on the home screen. */
internal fun isOurWallpaperActive(context: Context): Boolean =
    isWallpaperActive(context, WallpaperManager.FLAG_SYSTEM, rainComponent(context)) == true

/** Installed versionCode; works on API 26-27 without the longVersionCode field. */
@Suppress("DEPRECATION") // versionCode branch is the pre-28 path by design.
internal fun currentVersionCode(context: Context): Int {
    return try {
        val pi = context.packageManager.getPackageInfo(context.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode.toInt()
        else pi.versionCode
    } catch (_: PackageManager.NameNotFoundException) {
        0
    } catch (_: Exception) {
        0
    }
}

internal fun toast(context: Context, text: String) {
    Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
}
