// SPDX-FileCopyrightText: 2026 Bramble Project
// SPDX-License-Identifier: LicenseRef-PolyForm-Shield-1.0.0

package dev.bramble.frontend.ui.emulators

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.res.stringResource
import dev.bramble.frontend.R
import dev.bramble.frontend.data.Txt
import dev.bramble.frontend.data.Emulator
import dev.bramble.frontend.data.ExtraTemplate
import dev.bramble.frontend.data.LaunchMode
import dev.bramble.frontend.data.LaunchSpec
import dev.bramble.frontend.data.Presets
import dev.bramble.frontend.launch.InstalledApp
import dev.bramble.frontend.ui.LocalActions
import dev.bramble.frontend.ui.components.FocusSurface
import dev.bramble.frontend.ui.components.SystemDot
import dev.bramble.frontend.ui.components.argb
import dev.bramble.frontend.ui.theme.Bramble

val Swatches = listOf(
    0xFFD946EF, 0xFFFACC15, 0xFFF97316, 0xFFEF4444, 0xFF60A5FA, 0xFF2563EB,
    0xFF84CC16, 0xFF22C55E, 0xFF14B8A6, 0xFFA78BFA, 0xFFF472B6, 0xFF94A3B8,
)

/** Starting points for well-known Android emulators. The user can tweak every field. */
private data class Template(val label: String, val pkg: String?, val spec: LaunchSpec, val labelRes: Int? = null)

private val templates = listOf(
    Template(
        "", null,
        LaunchSpec(LaunchMode.CONTENT_URI, action = "android.intent.action.VIEW", mimeType = "application/octet-stream"),
        labelRes = R.string.emus_tpl_generic,
    ),
    Template(
        "RetroArch", "com.retroarch",
        LaunchSpec(
            LaunchMode.EXTRAS, activity = "com.retroarch.browser.retroactivity.RetroActivityFuture",
            extras = listOf(
                ExtraTemplate("ROM", "{path}"),
                ExtraTemplate("LIBRETRO", "/data/data/com.retroarch/cores/NUCLEO_libretro_android.so"),
                ExtraTemplate("CONFIGFILE", "/storage/emulated/0/Android/data/com.retroarch/files/retroarch.cfg"),
            ),
            clearTask = true,
        ),
    ),
    Template(
        "Dolphin", "org.dolphinemu.dolphinemu",
        LaunchSpec(LaunchMode.EXTRAS, activity = "org.dolphinemu.dolphinemu.ui.main.MainActivity", extras = listOf(ExtraTemplate("AutoStartFile", "{path}")), clearTask = true),
    ),
    Template(
        "AetherSX2 / NetherSX2", "xyz.aethersx2.android",
        LaunchSpec(LaunchMode.EXTRAS, activity = "xyz.aethersx2.android.EmulationActivity", extras = listOf(ExtraTemplate("bootPath", "{path}")), clearTask = true),
    ),
    Template(
        "PPSSPP", "org.ppsspp.ppsspp",
        LaunchSpec(LaunchMode.CONTENT_URI, activity = "org.ppsspp.ppsspp.PpssppActivity", action = "android.intent.action.VIEW", mimeType = "application/octet-stream", clearTask = true),
    ),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmulatorEditor(existing: Emulator?, onDismiss: () -> Unit) {
    val a = LocalActions.current
    val repo = a.repo
    val apps = repo.apps
    val platforms by repo.platforms.collectAsStateWithLifecycle()
    val builtIn = existing?.builtIn == true

    var name by remember { mutableStateOf(existing?.name ?: "") }
    var description by remember { mutableStateOf(existing?.description ?: "") }
    var downloadUrl by remember { mutableStateOf(existing?.downloadUrl ?: "") }
    var color by remember { mutableStateOf(existing?.color ?: Swatches.first()) }
    val platformIds = remember { mutableStateListOf<String>().apply { existing?.platformIds?.let { addAll(it) } } }
    var candidates by remember { mutableStateOf(existing?.packageCandidates ?: emptyList()) }
    var pkg by remember { mutableStateOf(existing?.let { apps.resolvePackage(it) } ?: existing?.packageCandidates?.firstOrNull()) }

    val startSpec = existing?.let { e -> pkg?.let { e.launchFor(it) } ?: e.launch } ?: templates.first().spec
    var mode by remember { mutableStateOf(startSpec.mode) }
    var activity by remember { mutableStateOf(startSpec.activity ?: "") }
    var action by remember { mutableStateOf(startSpec.action ?: "") }
    var mime by remember { mutableStateOf(startSpec.mimeType ?: "") }
    var clearTask by remember { mutableStateOf(startSpec.clearTask) }
    val extras = remember { mutableStateListOf<Pair<String, String>>().apply { addAll(startSpec.extras.map { it.key to it.value }) } }

    var pickingApp by remember { mutableStateOf(false) }
    var activityMenu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    fun applySpec(s: LaunchSpec) {
        mode = s.mode; activity = s.activity ?: ""; action = s.action ?: ""; mime = s.mimeType ?: ""; clearTask = s.clearTask
        extras.clear(); extras.addAll(s.extras.map { it.key to it.value })
    }

    fun save() {
        val spec = LaunchSpec(
            mode = mode,
            activity = activity.trim().ifEmpty { null },
            action = action.trim().ifEmpty { null },
            mimeType = mime.trim().ifEmpty { null },
            extras = extras.filter { it.first.isNotBlank() }.map { ExtraTemplate(it.first.trim(), it.second) },
            clearTask = clearTask,
        )
        val base = existing ?: Emulator(
            id = repo.newEmulatorId(), name = "", platformIds = emptySet(), packageCandidates = emptyList(),
            launch = spec, color = color,
        )
        val p = pkg
        val updated = if (p != null && base.variantLaunch.containsKey(p)) {
            base.copy(variantLaunch = base.variantLaunch + (p to spec))
        } else {
            base.copy(launch = spec)
        }
        repo.upsertEmulator(
            updated.copy(
                name = name.trim().ifEmpty { p ?: Txt.get(R.string.emus_default_name) },
                description = description.trim(),
                downloadUrl = downloadUrl.trim().takeIf { it.startsWith("https://") || it.startsWith("http://") },
                color = color,
                platformIds = platformIds.toSet(),
                packageCandidates = if (builtIn) candidates else listOfNotNull(p),
                packageName = p,
            ),
        )
        onDismiss()
    }

    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Bramble.Bg)) {
            Column(
                Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 24.dp, vertical = 16.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (existing == null) stringResource(R.string.emus_editor_new) else stringResource(R.string.emus_editor_configure, existing.name), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                    if (existing != null && !builtIn) {
                        IconButton({ confirmDelete = true }) { Icon(Icons.Outlined.Delete, stringResource(R.string.emus_delete), tint = Bramble.Danger) }
                    }
                    IconButton(onDismiss) { Icon(Icons.Outlined.Close, stringResource(R.string.common_close)) }
                }
                Spacer(Modifier.height(12.dp))

                if (existing == null) {
                    Label(stringResource(R.string.emus_label_template))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        templates.forEach { t ->
                            val tplLabel = t.labelRes?.let { stringResource(it) } ?: t.label
                            ChoiceChip(tplLabel, false) {
                                applySpec(t.spec)
                                if (t.pkg != null && apps.isInstalled(t.pkg)) {
                                    pkg = t.pkg
                                    if (name.isBlank()) name = apps.label(t.pkg) ?: t.label
                                } else if (t.pkg != null && name.isBlank()) {
                                    name = t.label
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                }

                Label(stringResource(R.string.emus_label_app))
                if (builtIn) {
                    val installed = candidates.filter { apps.isInstalled(it) }
                    if (installed.isEmpty()) {
                        Text(stringResource(R.string.emus_no_version_installed), color = Bramble.TextDim)
                        Text(candidates.joinToString("\n"), style = MaterialTheme.typography.bodySmall, color = Bramble.TextFaint)
                    } else {
                        Text(stringResource(R.string.emus_version_used),style = MaterialTheme.typography.bodySmall, color = Bramble.TextDim)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            installed.forEach { c ->
                                ChoiceChip(c + (apps.versionName(c)?.let { "  v" + it.removePrefix("v") } ?: ""), pkg == c) {
                                    pkg = c
                                    applySpec(existing!!.launchFor(c))
                                }
                            }
                        }
                    }
                } else {
                    FocusSurface({ pickingApp = true }, Modifier.fillMaxWidth(), color = Bramble.Surface) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            val icon = remember(pkg) { pkg?.let { apps.icon(it) } }
                            if (icon != null) Image(icon, null, Modifier.size(40.dp)) else
                                Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(Bramble.SurfaceHigher))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(pkg?.let { apps.label(it) ?: it } ?: stringResource(R.string.emus_pick_installed_app), style = MaterialTheme.typography.titleMedium)
                                Text(pkg ?: stringResource(R.string.emus_tap_to_pick), style = MaterialTheme.typography.bodySmall, color = Bramble.TextFaint)
                            }
                            Text(stringResource(R.string.emus_change),color = Bramble.Berry, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(name, { name = it }, Modifier.weight(1f), label = { Text(stringResource(R.string.emus_name)) }, singleLine = true)
                    OutlinedTextField(description, { description = it }, Modifier.weight(1.4f), label = { Text(stringResource(R.string.emus_description)) }, singleLine = true)
                }
                if (!builtIn) {
                    // Built-in emulators are downloaded and updated by Bramble from their releases.
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        downloadUrl, { downloadUrl = it }, Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text(stringResource(R.string.emus_download_page)) },
                        placeholder = { Text("https://…") },
                        supportingText = { Text(stringResource(R.string.emus_download_page_hint)) },
                    )
                }
                Spacer(Modifier.height(18.dp))

                Label(stringResource(R.string.emus_label_systems))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    platforms.forEach { p ->
                        ChoiceChip(p.name, p.id in platformIds, p.color.argb()) {
                            if (p.id in platformIds) platformIds.remove(p.id) else platformIds.add(p.id)
                        }
                    }
                    ChoiceChip(stringResource(R.string.emus_new_system), false) { a.editPlatform(null) }
                }
                Spacer(Modifier.height(18.dp))

                Label(stringResource(R.string.emus_label_launch))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip(stringResource(R.string.emus_chip_content), mode == LaunchMode.CONTENT_URI) { mode = LaunchMode.CONTENT_URI }
                    ChoiceChip(stringResource(R.string.emus_chip_extras), mode == LaunchMode.EXTRAS) { mode = LaunchMode.EXTRAS }
                    ChoiceChip(stringResource(R.string.emus_chip_app_only), mode == LaunchMode.APP_ONLY) { mode = LaunchMode.APP_ONLY }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    when (mode) {
                        LaunchMode.CONTENT_URI -> stringResource(R.string.emus_mode_content_desc)
                        LaunchMode.EXTRAS -> stringResource(R.string.emus_mode_extras_desc)
                        LaunchMode.APP_ONLY -> stringResource(R.string.emus_mode_app_only_desc)
                    },
                    style = MaterialTheme.typography.bodySmall, color = Bramble.TextFaint,
                )

                if (mode != LaunchMode.APP_ONLY) {
                    Spacer(Modifier.height(14.dp))
                    Box {
                        OutlinedTextField(
                            activity, { activity = it }, Modifier.fillMaxWidth(),
                            label = { Text(stringResource(R.string.emus_activity)) }, singleLine = true,
                            trailingIcon = {
                                if (pkg != null) TextButton({ activityMenu = true }) { Text(stringResource(R.string.emus_pick)) }
                            },
                        )
                        DropdownMenu(activityMenu, { activityMenu = false }, Modifier.heightIn(max = 320.dp)) {
                            val list = remember(pkg) { pkg?.let { apps.exportedActivities(it) } ?: emptyList() }
                            if (list.isEmpty()) DropdownMenuItem({ Text(stringResource(R.string.emus_no_activities)) }, { activityMenu = false })
                            list.forEach { act ->
                                DropdownMenuItem({ Text(act, maxLines = 1, overflow = TextOverflow.Ellipsis) }, { activity = act; activityMenu = false })
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(action, { action = it }, Modifier.weight(1f), label = { Text(stringResource(R.string.emus_action)) }, singleLine = true)
                        if (mode == LaunchMode.CONTENT_URI) {
                            OutlinedTextField(mime, { mime = it }, Modifier.weight(1f), label = { Text(stringResource(R.string.emus_mime)) }, singleLine = true)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Label(stringResource(R.string.emus_label_extras))
                    Text(
                        stringResource(R.string.emus_extras_values),
                        style = MaterialTheme.typography.bodySmall, color = Bramble.TextFaint,
                    )
                    Spacer(Modifier.height(8.dp))
                    extras.forEachIndexed { i, (k, v) ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(k, { extras[i] = it to v }, Modifier.weight(1f), label = { Text(stringResource(R.string.emus_key)) }, singleLine = true)
                            OutlinedTextField(v, { extras[i] = k to it }, Modifier.weight(1.6f), label = { Text(stringResource(R.string.emus_value)) }, singleLine = true)
                            IconButton({ extras.removeAt(i) }) { Icon(Icons.Outlined.Close, stringResource(R.string.emus_remove)) }
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                    OutlinedButton({ extras.add("" to "{path}") }) {
                        Icon(Icons.Outlined.Add, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.emus_add_extra))
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.emus_restart_title), style = MaterialTheme.typography.titleSmall)
                            Text(stringResource(R.string.emus_restart_desc),style = MaterialTheme.typography.bodySmall, color = Bramble.TextFaint)
                        }
                        Switch(clearTask, { clearTask = it })
                    }
                }
                Spacer(Modifier.height(18.dp))

                Label(stringResource(R.string.emus_label_color))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Swatches.forEach { c ->
                        Box(
                            Modifier.size(30.dp).clip(CircleShape).background(c.argb())
                                .border(if (c == color) 3.dp else 0.dp, Color.White, CircleShape)
                                .clickable { color = c },
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(::save, enabled = builtIn || pkg != null, colors = ButtonDefaults.buttonColors(containerColor = Bramble.Berry)) {
                        Text(stringResource(R.string.common_save))
                    }
                    if (builtIn) {
                        OutlinedButton({
                            Presets.emulators.firstOrNull { it.id == existing!!.id }?.let {
                                repo.upsertEmulator(it.copy(packageName = existing!!.packageName)); onDismiss()
                            }
                        }) { Text(stringResource(R.string.common_reset)) }
                    }
                    TextButton(onDismiss) { Text(stringResource(R.string.common_cancel)) }
                }
                if (!builtIn && pkg == null) {
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.emus_pick_app_to_save),style = MaterialTheme.typography.bodySmall, color = Bramble.TextFaint)
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (pickingApp) {
        AppPicker(onPick = { app ->
            pkg = app.packageName
            if (name.isBlank()) name = app.label
            pickingApp = false
        }, onDismiss = { pickingApp = false })
    }

    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.emus_remove_title, existing.name)) },
            text = { Text(stringResource(R.string.emus_remove_text)) },
            confirmButton = { TextButton({ repo.deleteEmulator(existing.id); confirmDelete = false; onDismiss() }) { Text(stringResource(R.string.emus_remove), color = Bramble.Danger) } },
            dismissButton = { TextButton({ confirmDelete = false }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }
}

@Composable
private fun AppPicker(onPick: (InstalledApp) -> Unit, onDismiss: () -> Unit) {
    val apps = LocalActions.current.repo.apps
    val all = remember { apps.launcherApps() }
    var query by remember { mutableStateOf("") }
    val shown = all.filter { query.isBlank() || it.label.contains(query, true) || it.packageName.contains(query, true) }
    Dialog(onDismiss) {
        Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().heightIn(max = 560.dp).clip(MaterialTheme.shapes.large).background(Bramble.Surface).padding(16.dp)) {
            Text(stringResource(R.string.emus_picker_title), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), leadingIcon = { Icon(Icons.Outlined.Search, null) }, placeholder = { Text(stringResource(R.string.emus_picker_search)) }, singleLine = true)
            Spacer(Modifier.height(8.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(shown, key = { it.packageName }) { app ->
                    FocusSurface({ onPick(app) }, Modifier.fillMaxWidth(), color = Color.Transparent, focusScale = 1.02f) {
                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            val icon = remember(app.packageName) { apps.icon(app.packageName) }
                            if (icon != null) Image(icon, null, Modifier.size(36.dp))
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(app.label, style = MaterialTheme.typography.titleSmall)
                                Text(app.packageName + (app.versionName?.let { "  ·  v" + it.removePrefix("v") } ?: ""), style = MaterialTheme.typography.bodySmall, color = Bramble.TextFaint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = Bramble.TextFaint)
    Spacer(Modifier.height(8.dp))
}

@Composable
fun ChoiceChip(label: String, selected: Boolean, color: Color = Bramble.Berry, onClick: () -> Unit) {
    FocusSurface(
        onClick, shape = RoundedCornerShape(50),
        color = if (selected) color.copy(alpha = 0.22f) else Bramble.Surface, glow = color, focusScale = 1.04f,
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (selected) { SystemDot(color); Spacer(Modifier.width(7.dp)) }
            Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) Bramble.Text else Bramble.TextDim)
        }
    }
}
