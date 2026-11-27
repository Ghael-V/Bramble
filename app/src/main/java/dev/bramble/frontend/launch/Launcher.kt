// SPDX-FileCopyrightText: 2026 Bramble Project
// SPDX-License-Identifier: LicenseRef-PolyForm-Shield-1.0.0

package dev.bramble.frontend.launch

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import dev.bramble.frontend.data.Emulator
import dev.bramble.frontend.data.Game
import dev.bramble.frontend.data.LaunchMode
import dev.bramble.frontend.data.LaunchSpec
import dev.bramble.frontend.data.Txt
import dev.bramble.frontend.R
import java.io.File

sealed interface LaunchResult {
    /** Started. [notice] explains a fallback, for example "opened the app only". */
    data class Started(val notice: String? = null) : LaunchResult
    /** [download] is set when the emulator is missing and has a download page to offer. */
    data class Failed(val message: String, val download: Emulator? = null) : LaunchResult
}

/** Turns a game and an emulator into an intent and starts it. */
class Launcher(private val context: Context, private val apps: Apps) {

    fun launch(game: Game, emu: Emulator): LaunchResult {
        val pkg = apps.resolvePackage(emu) ?: return notInstalled(emu)
        val spec = emu.launchFor(pkg)

        val intent = when (spec.mode) {
            LaunchMode.APP_ONLY -> return openApp(pkg, emu, notice = Txt.get(R.string.launch_app_only, emu.name))
            LaunchMode.CONTENT_URI -> buildIntent(pkg, spec, game) { setDataAndType(Uri.parse(game.uri), spec.mimeType ?: "application/octet-stream") }
            LaunchMode.EXTRAS -> buildIntent(pkg, spec, game) {}
        } ?: return LaunchResult.Failed(Txt.get(R.string.launch_needs_path, emu.name))

        // A build that keeps the activity private, or that predates the action (an older release):
        // still useful to open the app.
        val activity = spec.activity
        val reachable = if (activity != null) apps.isExported(pkg, activity) else apps.resolves(intent)
        if (!reachable) {
            return openApp(pkg, emu, notice = Txt.get(R.string.launch_old_build, emu.name))
        }
        return start(intent)
    }

    fun notInstalled(emu: Emulator) = LaunchResult.Failed(
        Txt.get(R.string.launch_not_installed, emu.name),
        emu.takeIf { dev.bramble.frontend.data.Presets.releaseSource(it.id) != null || !it.downloadUrl.isNullOrBlank() },
    )

    /** Opens the emulator's download page in the browser. */
    fun openDownload(emu: Emulator): LaunchResult {
        val url = emu.downloadUrl?.takeIf { it.isNotBlank() } ?: return LaunchResult.Failed(Txt.get(R.string.launch_no_download_page, emu.name))
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return start(intent).let { if (it is LaunchResult.Failed) LaunchResult.Failed(Txt.get(R.string.launch_no_browser)) else it }
    }

    fun openApp(pkg: String, emu: Emulator, notice: String? = null): LaunchResult {
        val intent = apps.launchIntent(pkg) ?: return LaunchResult.Failed(Txt.get(R.string.launch_no_launcher, emu.name))
        return start(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)).let {
            if (it is LaunchResult.Started) LaunchResult.Started(notice) else it
        }
    }

    private fun buildIntent(pkg: String, spec: LaunchSpec, game: Game, configure: Intent.() -> Unit): Intent? {
        val values = templateValues(game)
        val intent = Intent(spec.action ?: Intent.ACTION_VIEW)
        if (spec.action == null && spec.mode == LaunchMode.EXTRAS) intent.action = Intent.ACTION_MAIN
        intent.configure()
        for (extra in spec.extras) {
            val v = expand(extra.value, values) ?: return null
            intent.putExtra(extra.key, v)
        }
        if (spec.activity != null) intent.component = ComponentName(pkg, spec.activity) else intent.setPackage(pkg)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (spec.clearTask) intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
        if (spec.mode == LaunchMode.CONTENT_URI) {
            // Persistable so emulators that remember the file (recent games) can keep reading it.
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        return intent
    }

    private fun start(intent: Intent): LaunchResult = try {
        context.startActivity(intent)
        LaunchResult.Started()
    } catch (e: ActivityNotFoundException) {
        LaunchResult.Failed(Txt.get(R.string.launch_no_activity))
    } catch (e: SecurityException) {
        LaunchResult.Failed(Txt.get(R.string.launch_not_allowed))
    }

    companion object {
        fun templateValues(game: Game): Map<String, String?> = mapOf(
            "path" to game.path,
            "dir" to game.path?.let { File(it).parent },
            "uri" to game.uri,
            "name" to game.fileName,
            "title" to game.title,
        )

        /** Replaces {key} placeholders; null when a placeholder has no value for this game. */
        fun expand(template: String, values: Map<String, String?>): String? {
            var missing = false
            // Android's ICU regex needs the closing brace escaped too.
            val out = Regex("\\{(\\w+)\\}").replace(template) { m ->
                val key = m.groupValues[1]
                if (key !in values) m.value else values[key] ?: run { missing = true; "" }
            }
            return if (missing) null else out
        }
    }
}
