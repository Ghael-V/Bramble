// SPDX-FileCopyrightText: 2026 Bramble Project
// SPDX-License-Identifier: LicenseRef-PolyForm-Shield-1.0.0

package dev.bramble.frontend.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Where an emulator publishes its APKs: Forgejo / GitHub release lists (same JSON shape), tried in
 * order, and how to recognise its releases and its APK among them.
 */
data class ReleaseSource(
    val apis: List<String>,
    val tag: Regex,
    val apk: Regex,
    /** The package the release APK installs: the only one its updates apply to. */
    val packageName: String,
    /** Iron Lemon ships as prereleases so Lemon's "latest" stays Lemon's. */
    val prereleases: Boolean = false,
)

/** [notes] is the release's description, shown when Bramble offers its own update. */
data class ReleaseApk(val tag: String, val name: String, val url: String, val size: Long, val notes: String = "")

sealed interface DownloadState {
    data object Checking : DownloadState
    data class Downloading(val tag: String, val done: Long, val total: Long) : DownloadState {
        val fraction: Float? get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else null
    }
    /** Downloaded and checked; waiting for Android's installer (or for permission to use it). */
    data class Ready(val tag: String, val file: File, val needsPermission: Boolean) : DownloadState
    data class Failed(val message: String) : DownloadState
}

/** Finds the newest release APK of an emulator, downloads it and hands it to Android's installer. */
class EmulatorDownloader(private val context: Context) {

    fun newest(source: ReleaseSource): ReleaseApk {
        var lastError: Exception? = null
        for (api in source.apis) {
            try {
                val list = JSONArray(get(api))
                val found = (0 until list.length()).mapNotNull { pick(list.getJSONObject(it), source) }
                return found.maxWithOrNull { a, b -> compareVersions(a.tag, b.tag) }
                    ?: throw IllegalStateException(Txt.get(dev.bramble.frontend.R.string.download_no_release))
            } catch (e: IllegalStateException) {
                throw e
            } catch (e: Exception) {
                lastError = e // try the mirror
            }
        }
        throw IllegalStateException(Txt.get(dev.bramble.frontend.R.string.download_no_releases_list) + (lastError?.message?.let { ": $it" } ?: ""))
    }

    private fun pick(release: JSONObject, source: ReleaseSource): ReleaseApk? {
        val tag = release.optString("tag_name")
        if (release.optBoolean("draft") || !source.tag.matches(tag)) return null
        if (release.optBoolean("prerelease") && !source.prereleases) return null
        val assets = release.optJSONArray("assets") ?: return null
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            val name = a.optString("name")
            if (source.apk.matches(name)) {
                return ReleaseApk(tag, name, a.optString("browser_download_url"), a.optLong("size"), release.optString("body").trim())
            }
        }
        return null
    }

    /** Downloads into the cache, one folder per emulator; [progress] gets (done, total). */
    fun download(emulatorId: String, apk: ReleaseApk, progress: (Long, Long) -> Unit): File {
        val dir = File(File(context.cacheDir, DIR), emulatorId).apply { mkdirs() }
        // Only the newest download of each emulator is kept: APKs are tens of MB.
        dir.listFiles()?.forEach { if (!it.name.startsWith(apk.name)) it.delete() }
        val file = File(dir, apk.name.replace(Regex("[^A-Za-z0-9._-]"), "_"))
        if (file.isFile && apk.size > 0 && file.length() == apk.size) return file
        val tmp = File(dir, file.name + ".part")
        val conn = open(apk.url)
        try {
            check(conn.responseCode == HttpURLConnection.HTTP_OK) { "HTTP ${conn.responseCode}" }
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: apk.size
            conn.inputStream.use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(256 * 1024)
                    var done = 0L
                    var last = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (done - last > 512 * 1024) { progress(done, total); last = done }
                    }
                    progress(done, total)
                }
            }
        } finally {
            conn.disconnect()
        }
        if (apk.size > 0 && tmp.length() != apk.size) {
            tmp.delete()
            throw IllegalStateException(Txt.get(dev.bramble.frontend.R.string.download_incomplete))
        }
        if (!tmp.renameTo(file)) throw IllegalStateException(Txt.get(dev.bramble.frontend.R.string.download_save_failed))
        return file
    }

    /** The package an APK installs, so Bramble never installs something other than the emulator. */
    fun packageOf(file: File): String? =
        runCatching { context.packageManager.getPackageArchiveInfo(file.path, 0)?.packageName }.getOrNull()

    fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    /** Android's own screen to let Bramble install apps (asked once). */
    fun permissionIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Android's installer always asks the user to confirm. */
    fun installIntent(file: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.downloads", file)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun open(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 30_000
        instanceFollowRedirects = true
        setRequestProperty("Accept", "application/json, application/octet-stream")
        // A generic client name: nothing about the user or the device.
        setRequestProperty("User-Agent", "Bramble-Frontend")
    }

    private fun get(url: String): String {
        val conn = open(url)
        try {
            check(conn.responseCode == HttpURLConnection.HTTP_OK) { "HTTP ${conn.responseCode}" }
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val DIR = "downloads"

        /**
         * Release tags and installed versionNames: "ironlemon-v0.2.1", "v1.6.0", "0.1.0".
         * Number by number; with equal numbers a plain release beats "-rc" / "-nightly.3".
         */
        fun compareVersions(a: String, b: String): Int {
            fun parse(v: String): Pair<List<Int>, Boolean> {
                val clean = v.trim().removePrefix("ironlemon-").removePrefix("v").removePrefix("V")
                val core = clean.substringBefore('-')
                return core.split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 } to clean.contains('-')
            }
            val (x, xs) = parse(a)
            val (y, ys) = parse(b)
            for (i in 0 until maxOf(x.size, y.size)) {
                val c = x.getOrElse(i) { 0 }.compareTo(y.getOrElse(i) { 0 })
                if (c != 0) return c
            }
            return when { xs == ys -> 0; xs -> -1; else -> 1 }
        }
    }
}
