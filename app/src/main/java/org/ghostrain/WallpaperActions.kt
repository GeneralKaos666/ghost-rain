// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast

/** Launch the system live-wallpaper picker for Ghost Rain, with fallbacks. */
internal fun setWallpaper(context: Context) {
    try {
        val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
            putExtra(
                    WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                    ComponentName(context, MatrixWallpaperService::class.java)
            )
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

/** True when Ghost Rain is the live wallpaper currently set on the home screen. */
internal fun isOurWallpaperActive(context: Context): Boolean {
    return try {
        val info = WallpaperManager.getInstance(context).wallpaperInfo
        info?.component == ComponentName(context, MatrixWallpaperService::class.java)
    } catch (_: Exception) {
        false
    }
}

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
