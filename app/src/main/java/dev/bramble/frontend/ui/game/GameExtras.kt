// SPDX-FileCopyrightText: 2026 Bramble Project
// SPDX-License-Identifier: LicenseRef-PolyForm-Shield-1.0.0

package dev.bramble.frontend.ui.game

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.focusable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.bramble.frontend.R
import dev.bramble.frontend.data.Achievement
import dev.bramble.frontend.data.Emulator
import dev.bramble.frontend.data.Game
import dev.bramble.frontend.data.SaveInfo
import dev.bramble.frontend.data.Screenshot
import dev.bramble.frontend.data.Stats
import dev.bramble.frontend.data.Txt
import dev.bramble.frontend.ui.LocalActions
import dev.bramble.frontend.ui.achievements.AchievementRow
import dev.bramble.frontend.ui.achievements.GameAchievementsDialog
import dev.bramble.frontend.ui.achievements.ProgressBar
import dev.bramble.frontend.ui.achievements.achievementsWord
import dev.bramble.frontend.ui.achievements.ordered
import dev.bramble.frontend.ui.achievements.progressText
import dev.bramble.frontend.ui.components.FocusSurface
import dev.bramble.frontend.ui.components.formatSize
import dev.bramble.frontend.ui.components.formatWhen
import dev.bramble.frontend.ui.components.rememberImage
import dev.bramble.frontend.ui.theme.Bramble
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private class Extras(
    val saves: SaveInfo?,
    val settings: Intent?,
    val export: Intent?,
    val canImport: Boolean,
    val screenshots: List<Screenshot>,
    val achievements: List<Achievement>,
)

/**
 * What the emulator keeps about this game (docs/handoff/2026-11-26_bramble_extras.md): its time,
 * its settings screen, the save, achievements and screenshots. Each part shows only when the
 * emulator offers it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GameExtras(game: Game, emu: Emulator?, title: String, accent: Color) {
    val a = LocalActions.current
    val repo = a.repo
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val emuStats by repo.emuStats.collectAsStateWithLifecycle()
    val appsVersion by repo.appsVersion.collectAsStateWithLifecycle()
    var reload by remember { mutableIntStateOf(0) }
    val stats = remember(emuStats, emu, game.id) { emu?.let { repo.statsFor(game, it.id) } }
    val achStats = remember(emuStats, emu, game.id) { repo.achievementStatsFor(game) }
    val key = stats?.key

    val extras by produceState<Extras?>(null, key, achStats?.key, appsVersion, reload) {
        value = withContext(Dispatchers.IO) {
            Extras(
                saves = key?.let { repo.saves(it) },
                settings = key?.let { repo.settingsIntent(it) },
                export = key?.let { repo.exportIntent(it) },
                canImport = key?.let { repo.canImport(it) } ?: false,
                screenshots = key?.let { repo.screenshots(it) }.orEmpty(),
                achievements = achStats?.key?.let { repo.achievements(it) }.orEmpty(),
            )
        }
    }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

    // --- Save copies: the emulator hands a ZIP, Bramble keeps it where the user says. ---
    var staged by remember { mutableStateOf<File?>(null) }
    val saveTo = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { dest: Uri? ->
        val file = staged
        staged = null
        if (dest != null && file != null) scope.launch {
            repo.copySave(Uri.fromFile(file), dest).fold({ toast(Txt.get(R.string.extras_backup_saved)) }, { toast(Txt.get(R.string.extras_backup_failed, it.message ?: "")) })
            file.delete()
        } else file?.delete()
    }
    fun stageAndPick(from: Uri) = scope.launch {
        // Copied at once: the emulator's grant may not outlive this screen.
        val file = File(context.cacheDir, "saves/${System.currentTimeMillis()}.zip").apply { parentFile?.mkdirs() }
        repo.copySave(from, Uri.fromFile(file)).onSuccess {
            staged = file
            val day = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())
            saveTo.launch(Txt.get(R.string.extras_save_file_name, title.replace(Regex("[\\\\/:*?\"<>|]"), "").take(60), day))
        }.onFailure { toast(Txt.get(R.string.extras_read_failed, it.message ?: "")) }
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val uri = r.data?.data
        if (r.resultCode == Activity.RESULT_OK && uri != null) stageAndPick(uri)
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) toast(Txt.get(R.string.extras_restored, emu?.name ?: Txt.get(R.string.extras_emulator_fallback)))
        reload++
    }
    val pickZip = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null && key != null) {
            runCatching { importer.launch(repo.importIntent(key, uri)) }.onFailure { toast(Txt.get(R.string.extras_open_failed, emu?.name ?: Txt.get(R.string.extras_emulator_fallback))) }
        }
    }

    val e = extras
    val saves = e?.saves
    val hasEmuPart = stats != null && emu != null &&
        (stats.playSeconds != null || e?.settings != null || saves != null || e?.canImport == true)

    if (hasEmuPart && emu != null && stats != null) {
        Spacer(Modifier.height(22.dp))
        // Another build of the emulator knows the game (the one Bramble launches has no provider): say which.
        val launched = remember(emu, appsVersion) { repo.apps.resolvePackage(emu) }
        Text(
            stringResource(R.string.extras_section_emu, emu.name.uppercase()) + if (launched != null && launched != stats.key.pkg) " · ${stats.key.pkg}" else "",
            style = MaterialTheme.typography.labelSmall, color = Bramble.TextFaint,
        )
        Spacer(Modifier.height(8.dp))
        Column(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(Bramble.Surface.copy(alpha = 0.8f)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            stats.playSeconds?.let { s ->
                InfoLine(
                    stringResource(R.string.extras_time),
                    Stats.duration(s * 1000) + (stats.sessions?.let { n -> " " + pluralStringResource(R.plurals.extras_in_sessions, n, n) } ?: ""),
                )
            }
            stats.lastPlayed?.let { InfoLine(stringResource(R.string.game_info_last), formatWhen(it)) }
            if (saves != null) {
                InfoLine(
                    stringResource(R.string.extras_save),
                    if (saves.hasSaves) stringResource(R.string.extras_save_info, formatSize(saves.sizeBytes), formatWhen(saves.updatedAt).replaceFirstChar { it.lowercase() })
                    else stringResource(R.string.extras_no_save),
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                e?.settings?.let { intent ->
                    SmallAction(Icons.Outlined.Tune, stringResource(R.string.extras_game_settings)) {
                        runCatching { context.startActivity(intent) }.onFailure { toast(Txt.get(R.string.extras_open_failed, emu.name)) }
                    }
                }
                if (saves?.hasSaves == true) {
                    val export = e.export
                    val zip = saves.zipUri
                    if (export != null || zip != null) {
                        SmallAction(Icons.Outlined.SaveAlt, stringResource(R.string.extras_backup)) {
                            // Lemon, Iron Lemon and CapyPS5 ask the user first and grant the ZIP once;
                            // Kiwi360 still serves it directly through zip_uri.
                            if (export != null) runCatching { exporter.launch(export) }.onFailure { toast(Txt.get(R.string.extras_open_failed, emu.name)) }
                            else stageAndPick(Uri.parse(zip))
                        }
                    }
                }
                if (e?.canImport == true) {
                    SmallAction(Icons.Outlined.Restore, stringResource(R.string.extras_restore)) {
                        pickZip.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
                    }
                }
            }
        }
    }

    // --- Achievements ---
    val list = e?.achievements.orEmpty()
    if (achStats != null && (list.isNotEmpty() || achStats.achievementsTotal != null)) {
        var all by remember { mutableStateOf(false) }
        val unlocked = if (list.isNotEmpty()) list.count { it.unlocked } else achStats.achievementsUnlocked ?: 0
        val total = list.size.takeIf { it > 0 } ?: achStats.achievementsTotal ?: 0
        Spacer(Modifier.height(22.dp))
        Text(achievementsWord(game.platformId).uppercase(), style = MaterialTheme.typography.labelSmall, color = Bramble.TextFaint)
        Spacer(Modifier.height(8.dp))
        Column(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(Bramble.Surface.copy(alpha = 0.8f)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProgressBar(if (total > 0) unlocked / total.toFloat() else 0f, accent, Modifier.weight(1f))
                Spacer(Modifier.width(12.dp))
                Text(progressText(unlocked, total), style = MaterialTheme.typography.bodyMedium, color = Bramble.TextDim)
            }
            list.ordered().take(4).forEach { AchievementRow(it, game.platformId) }
            if (list.size > 4) {
                SmallAction(dev.bramble.frontend.ui.achievements.TrophyIcon, pluralStringResource(R.plurals.extras_view_all, list.size, list.size)) { all = true }
            }
        }
        if (all) GameAchievementsDialog(game, achStats, onDismiss = { all = false })
    }

    // --- Screenshots ---
    val shots = e?.screenshots.orEmpty()
    if (shots.isNotEmpty()) {
        var viewing by remember { mutableStateOf<Int?>(null) }
        Spacer(Modifier.height(22.dp))
        Text(stringResource(R.string.extras_screenshots, shots.size), style = MaterialTheme.typography.labelSmall, color = Bramble.TextFaint)
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(shots, key = { _, s -> s.uri }) { i, s ->
                FocusSurface({ viewing = i }, Modifier.size(width = 176.dp, height = 99.dp)) {
                    val img = rememberImage(s.uri, 360)
                    if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
            }
        }
        viewing?.let { start -> ScreenshotViewer(shots, start, title) { viewing = null } }
    }
}

@Composable
private fun ScreenshotViewer(shots: List<Screenshot>, start: Int, title: String, onDismiss: () -> Unit) {
    var index by remember { mutableIntStateOf(start) }
    val focus = remember { FocusRequester() }
    val shot = shots[index.coerceIn(0, shots.lastIndex)]
    fun move(d: Int) { index = (index + d).coerceIn(0, shots.lastIndex) }
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(
            Modifier.fillMaxSize().background(Color.Black)
                .onPreviewKeyEvent { k ->
                    if (k.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (k.key) {
                        Key.DirectionLeft, Key.ButtonL1 -> { move(-1); true }
                        Key.DirectionRight, Key.ButtonR1 -> { move(1); true }
                        else -> false
                    }
                }
                .focusRequester(focus).focusable(),
        ) {
            val img = rememberImage(shot.uri, 1920)
            if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            Row(
                Modifier.align(Alignment.TopCenter).fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing)
                    .background(Color.Black.copy(alpha = 0.5f)).padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Text(
                        stringResource(R.string.extras_shot_position, index + 1, shots.size) + (if (shot.takenAt > 0) " · " + formatWhen(shot.takenAt) else ""),
                        style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f),
                    )
                }
                ViewerButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.extras_previous), index > 0) { move(-1) }
                Spacer(Modifier.width(8.dp))
                ViewerButton(Icons.AutoMirrored.Outlined.ArrowForward, stringResource(R.string.extras_next), index < shots.lastIndex) { move(1) }
                Spacer(Modifier.width(8.dp))
                ViewerButton(Icons.Outlined.Close, stringResource(R.string.common_close), true, onDismiss)
            }
        }
        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    }
}

@Composable
private fun ViewerButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = if (enabled) 0.18f else 0.06f))
            .then(if (enabled) Modifier.clickableNoFocus(onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = Color.White.copy(alpha = if (enabled) 1f else 0.3f))
    }
}

/** Touch only: the viewer keeps the focus so the D-pad flips pictures. */
private fun Modifier.clickableNoFocus(onClick: () -> Unit) =
    this.pointerInput(onClick) { detectTapGestures { onClick() } }
