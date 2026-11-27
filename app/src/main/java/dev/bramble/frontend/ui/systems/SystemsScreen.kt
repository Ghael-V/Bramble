// SPDX-FileCopyrightText: 2026 Bramble Project
// SPDX-License-Identifier: LicenseRef-PolyForm-Shield-1.0.0

package dev.bramble.frontend.ui.systems

import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.bramble.frontend.R
import dev.bramble.frontend.data.Platform
import dev.bramble.frontend.data.Txt
import dev.bramble.frontend.ui.LocalActions
import dev.bramble.frontend.ui.components.FocusSurface
import dev.bramble.frontend.ui.components.argb
import dev.bramble.frontend.ui.components.lighten
import dev.bramble.frontend.ui.emulators.ChoiceChip
import dev.bramble.frontend.ui.emulators.Label
import dev.bramble.frontend.ui.emulators.Swatches
import dev.bramble.frontend.ui.theme.Bramble

/** "primary:ROMs/switch" -> "Interna › ROMs/switch". */
fun folderLabel(tree: String): String {
    val id = runCatching { DocumentsContract.getTreeDocumentId(Uri.parse(tree)) }.getOrNull() ?: return tree
    val volume = id.substringBefore(':')
    val rel = id.substringAfter(':', "")
    val vol = when {
        volume == "primary" -> Txt.get(R.string.systems_volume_internal)
        volume.matches(Regex("[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}")) -> Txt.get(R.string.systems_volume_sd, volume)
        else -> volume
    }
    return if (rel.isEmpty()) vol else "$vol › $rel"
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
fun SystemsScreen() {
    val a = LocalActions.current
    val platforms by a.repo.platforms.collectAsStateWithLifecycle()
    val games by a.repo.games.collectAsStateWithLifecycle()
    val emulators by a.repo.emulators.collectAsStateWithLifecycle()

    LazyVerticalGrid(
        GridCells.Adaptive(340.dp),
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 8.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.systems_title), style = MaterialTheme.typography.headlineMedium)
                    Text(stringResource(R.string.systems_intro), style = MaterialTheme.typography.bodyMedium, color = Bramble.TextDim)
                }
                FocusSurface({ a.repo.rescanAll() }, shape = RoundedCornerShape(50), color = Bramble.SurfaceHigh) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Refresh, null, Modifier.size(18.dp), tint = Bramble.TextDim)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.systems_scan_all),style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        items(platforms, key = { it.id }) { p ->
            val color = p.color.argb()
            val count = games.count { it.platformId == p.id }
            val emus = emulators.filter { p.id in it.platformIds }
            Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(Bramble.Surface).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                        Text(p.shortName.take(3).uppercase(), style = MaterialTheme.typography.labelMedium, color = color.lighten())
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            pluralStringResource(R.plurals.systems_game_count, count, count) + " · " +(p.extensions.map { ".$it" } + p.markerFiles).joinToString(" "),
                            style = MaterialTheme.typography.bodySmall, color = Bramble.TextFaint, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton({ a.editPlatform(p) }) { Icon(Icons.Outlined.Edit, stringResource(R.string.common_edit),tint = Bramble.TextDim) }
                }
                Spacer(Modifier.height(12.dp))
                Label(stringResource(R.string.systems_folders))
                if (p.folders.isEmpty()) {
                    Text(stringResource(R.string.systems_no_folders),style = MaterialTheme.typography.bodyMedium, color = Bramble.TextDim)
                    Spacer(Modifier.height(6.dp))
                }
                p.folders.forEach { f ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(10.dp)).background(Bramble.SurfaceHigh).padding(start = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Folder, null, Modifier.size(18.dp), tint = color)
                        Spacer(Modifier.width(8.dp))
                        Text(folderLabel(f), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        IconButton({ a.repo.removeFolder(p.id, f) }) { Icon(Icons.Outlined.Close, stringResource(R.string.systems_remove_folder),Modifier.size(18.dp), tint = Bramble.TextFaint) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallButton(Icons.Outlined.CreateNewFolder, stringResource(R.string.systems_add_folder), color) { a.pickFolder(p.id) }
                    if (p.folders.isNotEmpty()) SmallButton(Icons.Outlined.Refresh, stringResource(R.string.systems_scan), Bramble.TextDim) { a.repo.rescan(p.id) }
                }
                Spacer(Modifier.height(14.dp))
                Label(stringResource(R.string.systems_default_emulator))
                if (emus.isEmpty()) {
                    Text(stringResource(R.string.systems_no_emulator),style = MaterialTheme.typography.bodyMedium, color = Bramble.TextDim)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val current = p.defaultEmulatorId?.takeIf { id -> emus.any { it.id == id } } ?: emus.firstOrNull()?.id
                    emus.forEach { e ->
                        ChoiceChip(e.name, e.id == current, e.color.argb()) { a.repo.upsertPlatform(p.copy(defaultEmulatorId = e.id)) }
                    }
                }
            }
        }
        item {
            FocusSurface({ a.editPlatform(null) }, Modifier.fillMaxWidth().heightIn(min = 150.dp), color = Color.Transparent) {
                Column(Modifier.align(Alignment.Center).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(48.dp).border(2.dp, Bramble.Outline, RoundedCornerShape(50)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Add, null, tint = Bramble.Berry)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.systems_add), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.systems_add_hint),style = MaterialTheme.typography.bodySmall, color = Bramble.TextFaint)
                }
            }
        }
    }
}

@Composable
private fun SmallButton(icon: ImageVector, label: String, color: Color, onClick: () -> Unit) {
    FocusSurface(onClick, shape = RoundedCornerShape(50), color = color.copy(alpha = 0.15f), glow = color) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(17.dp), tint = color.lighten())
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

private fun splitList(s: String) = s.split(',', ' ', ';').map { it.trim().trimStart('.').lowercase() }.filter { it.isNotEmpty() }.toSet()

@Composable
fun PlatformEditor(existing: Platform?, onDismiss: () -> Unit) {
    val repo = LocalActions.current.repo
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var short by remember { mutableStateOf(existing?.shortName ?: "") }
    var exts by remember { mutableStateOf(existing?.extensions?.joinToString(", ") ?: "") }
    var markers by remember { mutableStateOf(existing?.markerFiles?.joinToString(", ") ?: "") }
    var color by remember { mutableStateOf(existing?.color ?: Swatches[4]) }
    var confirmDelete by remember { mutableStateOf(false) }

    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(16.dp).clip(MaterialTheme.shapes.large).background(Bramble.Surface)
                    .verticalScroll(rememberScrollState()).padding(20.dp),
            ) {
                Text(if (existing == null) stringResource(R.string.systems_editor_new) else stringResource(R.string.systems_editor_edit, existing.name),style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(name, { name = it }, Modifier.weight(1.6f), label = { Text(stringResource(R.string.systems_name)) }, placeholder = { Text("Nintendo GameCube") }, singleLine = true)
                    OutlinedTextField(short, { short = it }, Modifier.weight(1f), label = { Text(stringResource(R.string.systems_short)) }, placeholder = { Text("GC") }, singleLine = true)
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(exts, { exts = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.systems_extensions)) }, placeholder = { Text("iso, rvz, gcz") }, singleLine = true)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    markers, { markers = it }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(stringResource(R.string.systems_markers)) }, placeholder = { Text("eboot.bin") },
                )
                Spacer(Modifier.height(14.dp))
                Label(stringResource(R.string.systems_color))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Swatches.forEach { c ->
                        Box(
                            Modifier.size(28.dp).clip(CircleShape).background(c.argb())
                                .border(if (c == color) 3.dp else 0.dp, Color.White, CircleShape).clickable { color = c },
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        {
                            val p = (existing ?: Platform(repo.newPlatformId(), "", "", color, emptySet()))
                                .copy(
                                    name = name.trim(),
                                    shortName = short.trim().ifEmpty { name.trim().take(6) },
                                    extensions = splitList(exts),
                                    markerFiles = splitList(markers),
                                    color = color,
                                )
                            repo.upsertPlatform(p)
                            if (existing != null && (existing.extensions != p.extensions || existing.markerFiles != p.markerFiles)) repo.rescan(p.id)
                            onDismiss()
                        },
                        enabled = name.isNotBlank() && (exts.isNotBlank() || markers.isNotBlank()),
                        colors = ButtonDefaults.buttonColors(containerColor = Bramble.Berry),
                    ) { Text(stringResource(R.string.common_save)) }
                    TextButton(onDismiss) { Text(stringResource(R.string.common_cancel)) }
                    Spacer(Modifier.weight(1f))
                    if (existing != null && !existing.builtIn) TextButton({ confirmDelete = true }) { Text(stringResource(R.string.systems_delete), color = Bramble.Danger) }
                }
            }
        }
    }

    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.systems_delete_title, existing.name)) },
            text = { Text(stringResource(R.string.systems_delete_text)) },
            confirmButton = { TextButton({ repo.deletePlatform(existing.id); confirmDelete = false; onDismiss() }) { Text(stringResource(R.string.systems_delete), color = Bramble.Danger) } },
            dismissButton = { TextButton({ confirmDelete = false }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }
}
