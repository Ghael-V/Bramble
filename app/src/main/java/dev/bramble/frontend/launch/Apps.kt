// SPDX-FileCopyrightText: 2026 Bramble Project
// SPDX-License-Identifier: LicenseRef-PolyForm-Shield-1.0.0

package dev.bramble.frontend.launch

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.bramble.frontend.data.Emulator

data class InstalledApp(val packageName: String, val label: String, val versionName: String?)

/** What the package manager knows about the emulators. */
class Apps(private val context: Context) {
    private val pm = context.packageManager
    private val iconCache = mutableMapOf<String, ImageBitmap?>()

    fun isInstalled(pkg: String): Boolean = runCatching { pm.getPackageInfo(pkg, 0); true }.getOrDefault(false)

    /** The package an emulator runs from: the user's pick if installed, else the first installed candidate. */
    fun resolvePackage(emu: Emulator): String? =
        emu.packageName?.takeIf { isInstalled(it) } ?: emu.packageCandidates.firstOrNull { isInstalled(it) }

    fun installedVariants(emu: Emulator): List<String> = emu.packageCandidates.filter { isInstalled(it) }

    fun versionName(pkg: String): String? = runCatching { pm.getPackageInfo(pkg, 0).versionName }.getOrNull()

    fun label(pkg: String): String? =
        runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrNull()

    fun icon(pkg: String): ImageBitmap? = iconCache.getOrPut(pkg) {
        runCatching { pm.getApplicationIcon(pkg).toBitmap(144).asImageBitmap() }.getOrNull()
    }

    /** Apps with a launcher entry, for "add emulator". */
    fun launcherApps(): List<InstalledApp> {
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(main, 0)
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != context.packageName }
            .map { InstalledApp(it, label(it) ?: it, versionName(it)) }
            .sortedBy { it.label.lowercase() }
    }

    /** Activities other apps may start, for picking the launch activity of a custom emulator. */
    fun exportedActivities(pkg: String): List<String> = runCatching {
        pm.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES).activities
            ?.filter { it.exported }
            ?.map { it.name }
            ?.sorted()
            ?: emptyList()
    }.getOrDefault(emptyList())

    fun isExported(pkg: String, activity: String): Boolean =
        runCatching { pm.getActivityInfo(ComponentName(pkg, activity), 0).exported }.getOrDefault(false)

    fun launchIntent(pkg: String): Intent? = pm.getLaunchIntentForPackage(pkg)

    /** Whether an implicit intent (action + package) reaches an activity, as startActivity would match it. */
    fun resolves(intent: Intent): Boolean =
        runCatching { pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) != null }.getOrDefault(false)
}

private fun Drawable.toBitmap(size: Int): Bitmap {
    if (this is BitmapDrawable && bitmap != null) return bitmap
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    setBounds(0, 0, size, size)
    draw(canvas)
    return bmp
}
