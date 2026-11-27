// SPDX-FileCopyrightText: 2026 Bramble Project
// SPDX-License-Identifier: LicenseRef-PolyForm-Shield-1.0.0

package dev.bramble.frontend.ui.game

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AddToHomeScreen
import androidx.compose.material.icons.outlined.Close
import dev.bramble.frontend.data.GameStatus
import dev.bramble.frontend.launch.Shortcuts
import dev.bramble.frontend.ui.emulators.ChoiceChip
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.HideImage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.bramble.frontend.R
import dev.bramble.frontend.data.Game
import dev.bramble.frontend.ui.LocalActions
import dev.bramble.frontend.ui.components.Cover
import dev.bramble.frontend.ui.components.EmulatorIcon
import dev.bramble.frontend.ui.components.FocusSurface
import dev.bramble.frontend.ui.components.Pill
import dev.bramble.frontend.ui.components.argb
import dev.bramble.frontend.ui.components.formatSize
import dev.bramble.frontend.ui.components.formatWhen
import dev.bramble.frontend.ui.components.rememberImage
import dev.bramble.frontend.ui.theme.Bramble

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GameDetail(game: Game, onDismiss: () -> Unit) {
    val a = LocalActions.current
    val repo = a.repo
    val context = LocalContext.current
    val metaMap by repo.meta.collectAsStateWithLifecycle()
    val playTime by repo.playTime.collectAsStateWithLifecycle()
    val emuStats by repo.emuStats.collectAsStateWithLifecycle()
    val platforms by repo.platforms.collectAsStateWithLifecycle()
    val emulatorsAll by repo.emulators.collectAsStateWithLifecycle()
    val appsVersion by repo.appsVersion.collectAsStateWithLifecycle()
    val meta = metaMap[game.id] ?: dev.bramble.frontend.data.GameMeta()
    val platform = platforms.firstOrNull { it.id == game.platformId }
    val emulators = emulatorsAll.filter { game.platformId in it.platformIds }
    val chosen = remember(metaMap, platforms, emulatorsAll, appsVersion) { repo.emulatorFor(game) }
    val title = meta.customTitle ?: game.title
    val color = platform?.color?.argb() ?: Bramble.Berry
    var renaming by remember { mutableStateOf(false) }
    var newList by remember { mutableStateOf(false) }
    val playFocus = remember { FocusRequester() }
    val lists by repo.lists.collectAsStateWithLifecycle()
    val allGames by repo.games.collectAsStateWithLifecycle()
    // Games on several discs: pick the disc; the last one played comes selected.
    val discs = remember(game, allGames) { repo.discsOf(game) }
    var disc by remember(game.id) { mutableStateOf(meta.lastDisc ?: discs.first().disc) }
    val current = discs.firstOrNull { it.disc == disc } ?: game

    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            repo.updateMeta(game.id) { it.copy(customCover = uri.toString()) }
        }
    }

    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val img = rememberImage(meta.customCover ?: game.iconUri)
        Box(
            Modifier.fillMaxSize().background(Bramble.Bg).onPreviewKeyEvent { e ->
                // Y toggles favourite, like most console frontends.
                if (e.type == KeyEventType.KeyDown && e.key == Key.ButtonY) {
                    repo.updateMeta(game.id) { it.copy(favorite = !it.favorite) }; true
                } else false
            },
        ) {
            if (img != null) Image(img, null, Modifier.fillMaxSize().blur(60.dp).alpha(0.35f), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(color.copy(alpha = 0.25f), Bramble.Bg.copy(alpha = 0.92f)))))

            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(24.dp)) {
                // Side by side on a handheld in landscape, stacked on a phone in portrait.
                val wide = maxWidth >= 600.dp
                val coverSize = if (wide) 230.dp else 150.dp
                val cover: @Composable () -> Unit = {
                Column(if (wide) Modifier.width(230.dp) else Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Cover(game, platform, meta, title, Modifier.size(coverSize).clip(MaterialTheme.shapes.large))
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SmallAction(Icons.Outlined.Image, stringResource(R.string.game_cover)) { coverPicker.launch(arrayOf("image/*")) }
                        if (meta.customCover != null) SmallAction(Icons.Outlined.HideImage, stringResource(R.string.game_remove_cover)) {
                            repo.updateMeta(game.id) { it.copy(customCover = null) }
                        }
                    }
                }
                }
                val info: @Composable (Modifier) -> Unit = { mod ->
                Column(mod) {
                    Row(verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                platform?.let { Pill(it.name, color) }
                                game.tag?.let { Pill(it, Bramble.TextDim) }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(title, style = MaterialTheme.typography.headlineMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                        FocusSurface(onDismiss, Modifier.size(44.dp), shape = RoundedCornerShape(50), color = Bramble.SurfaceHigh) {
                            Icon(Icons.Outlined.Close, stringResource(R.string.common_close), Modifier.align(Alignment.Center), tint = Bramble.TextDim)
                        }
                    }
                    Spacer(Modifier.height(18.dp))

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        FocusSurface(
                            { a.play(current, chosen?.id); onDismiss() },
                            Modifier.focusRequester(playFocus), shape = RoundedCornerShape(50), color = Bramble.Berry, glow = Color.White,
                        ) {
                            Row(Modifier.padding(horizontal = 26.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.PlayArrow, null, tint = Color.White)
                                Spacer(Modifier.width(8.dp))
                                Text(chosen?.let { stringResource(R.string.game_play_with, it.name) } ?: stringResource(R.string.game_play), style = MaterialTheme.typography.titleMedium, color = Color.White)
                            }
                        }
                        SmallAction(if (meta.favorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder, stringResource(if (meta.favorite) R.string.game_favorite else R.string.game_favorite_y), tint = Bramble.Berry) {
                            repo.updateMeta(game.id) { it.copy(favorite = !it.favorite) }
                        }
                        SmallAction(Icons.Outlined.Edit, stringResource(R.string.common_rename)) { renaming = true }
                        SmallAction(Icons.Outlined.AddToHomeScreen, stringResource(R.string.game_shortcut)) {
                            a.message(Shortcuts.pin(context, repo, game))
                        }
                    }

                    if (discs.size > 1) {
                        Spacer(Modifier.height(20.dp))
                        Text(stringResource(R.string.game_section_disc), style = MaterialTheme.typography.labelSmall, color = Bramble.TextFaint)
                        Spacer(Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            discs.forEach { d ->
                                ChoiceChip(stringResource(R.string.tag_disc, d.disc), d.disc == disc, color) { disc = d.disc }
                            }
                        }
                    }

                    Spacer(Modifier.height(20.dp))
                    Text(stringResource(R.string.game_section_status), style = MaterialTheme.typography.labelSmall, color = Bramble.TextFaint)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GameStatus.entries.forEach { s ->
                            ChoiceChip(s.label, meta.status == s, Bramble.Leaf) {
                                repo.updateMeta(game.id) { it.copy(status = if (it.status == s) null else s) }
                            }
                        }
                    }

                    Spacer(Modifier.height(20.dp))
                    Text(stringResource(R.string.game_section_lists), style = MaterialTheme.typography.labelSmall, color = Bramble.TextFaint)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        lists.forEach { l ->
                            ChoiceChip(l.name, game.id in l.gameIds) { repo.toggleInList(l.id, game.id) }
                        }
                        ChoiceChip(stringResource(R.string.game_new_list_chip), false) { newList = true }
                    }

                    if (emulators.size > 1 || emulators.isEmpty()) {
                        Spacer(Modifier.height(22.dp))
                        Text(stringResource(R.string.game_section_emulator), style = MaterialTheme.typography.labelSmall, color = Bramble.TextFaint)
                        Spacer(Modifier.height(8.dp))
                        if (emulators.isEmpty()) {
                            Text(stringResource(R.string.game_no_emulator_assigned), color = Bramble.TextDim)
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            emulators.forEach { emu ->
                                val pkg = remember(emu, appsVersion) { repo.apps.resolvePackage(emu) }
                                val selected = chosen?.id == emu.id
                                FocusSurface(
                                    { repo.updateMeta(game.id) { it.copy(emulatorOverride = emu.id) } },
                                    color = if (selected) emu.color.argb().copy(alpha = 0.2f) else Bramble.Surface,
                                    glow = emu.color.argb(),
                                ) {
                                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        EmulatorIcon(emu, repo.apps, pkg, size = 34.dp)
                                        Spacer(Modifier.width(10.dp))
                                        Column {
                                            Text(emu.name, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                stringResource(
                                                    when {
                                                        pkg == null -> R.string.game_emu_not_installed
                                                        selected && meta.emulatorOverride == emu.id -> R.string.game_emu_chosen
                                                        selected -> R.string.game_emu_default
                                                        else -> R.string.game_emu_use
                                                    },
                                                ),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (pkg == null) Bramble.TextFaint else Bramble.TextDim,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (meta.emulatorOverride != null) {
                            TextButton({ repo.updateMeta(game.id) { it.copy(emulatorOverride = null) } }) {
                                Text(stringResource(R.string.game_emu_back_default))
                            }
                        }
                    }

                    GameExtras(current, chosen, title, color)

                    Spacer(Modifier.height(22.dp))
                    Text(stringResource(R.string.game_section_info), style = MaterialTheme.typography.labelSmall, color = Bramble.TextFaint)
                    Spacer(Modifier.height(8.dp))
                    Column(
                        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(Bramble.Surface.copy(alpha = 0.8f)).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        InfoLine(stringResource(R.string.game_info_played), dev.bramble.frontend.data.Stats.duration(playTime[game.id] ?: 0L))
                        InfoLine(stringResource(R.string.game_info_in_bramble), pluralStringResource(R.plurals.game_sessions, meta.playCount, meta.playCount))
                        // Played from the emulator itself counts too.
                        val emuLast = emuStats[current.id]?.values?.maxOfOrNull { it.lastPlayed ?: 0L } ?: 0L
                        InfoLine(stringResource(R.string.game_info_last), formatWhen(maxOf(meta.lastPlayed, emuLast)))
                        InfoLine(stringResource(R.string.game_info_size), formatSize(current.sizeBytes))
                        current.titleId?.let { InfoLine("Title ID", it) }
                        InfoLine(stringResource(R.string.game_info_file), current.fileName)
                        InfoLine(stringResource(R.string.game_info_path), current.path ?: stringResource(R.string.game_info_path_none))
                    }
                }
                }
                if (wide) {
                    Row(Modifier.fillMaxSize()) {
                        cover()
                        Spacer(Modifier.width(28.dp))
                        info(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()))
                    }
                } else {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        cover()
                        Spacer(Modifier.height(16.dp))
                        info(Modifier.fillMaxWidth())
                    }
                }
            }
        }
        LaunchedEffect(Unit) { runCatching { playFocus.requestFocus() } }
    }

    if (newList) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { newList = false },
            title = { Text(stringResource(R.string.game_new_list_title)) },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, placeholder = { Text(stringResource(R.string.game_new_list_hint)) }) },
            confirmButton = {
                TextButton({ if (name.isNotBlank()) repo.createList(name, game.id); newList = false }, enabled = name.isNotBlank()) { Text(stringResource(R.string.common_create)) }
            },
            dismissButton = { TextButton({ newList = false }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }

    if (renaming) {
        var text by remember { mutableStateOf(title) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text(stringResource(R.string.common_rename)) },
            text = { OutlinedTextField(text, { text = it }, singleLine = true) },
            confirmButton = {
                TextButton({
                    repo.updateMeta(game.id) { it.copy(customTitle = text.trim().takeIf { t -> t.isNotEmpty() && t != game.title }) }
                    renaming = false
                }) { Text(stringResource(R.string.common_save)) }
            },
            dismissButton = {
                TextButton({ repo.updateMeta(game.id) { it.copy(customTitle = null) }; renaming = false }) { Text(stringResource(R.string.common_reset)) }
            },
        )
    }
}

@Composable
internal fun SmallAction(icon: ImageVector, label: String, tint: Color = Bramble.TextDim, onClick: () -> Unit) {
    FocusSurface(onClick, shape = RoundedCornerShape(50), color = Bramble.SurfaceHigh) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(18.dp), tint = tint)
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
internal fun InfoLine(label: String, value: String) {
    Row {
        Text(label, Modifier.width(96.dp), style = MaterialTheme.typography.bodyMedium, color = Bramble.TextFaint)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = Bramble.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
