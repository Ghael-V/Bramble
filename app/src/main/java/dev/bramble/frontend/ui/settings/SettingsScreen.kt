// SPDX-FileCopyrightText: 2026 Bramble Project
// SPDX-License-Identifier: LicenseRef-PolyForm-Shield-1.0.0

package dev.bramble.frontend.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Check
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.launch
import dev.bramble.frontend.ui.components.formatWhen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.ExperimentalComposeUiApi
import dev.bramble.frontend.data.Txt
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalContext
import dev.bramble.frontend.R
import dev.bramble.frontend.ui.LocalActions
import dev.bramble.frontend.ui.Tab
import dev.bramble.frontend.ui.components.FocusSurface
import dev.bramble.frontend.ui.components.formatSize
import dev.bramble.frontend.ui.theme.Bramble

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SettingsScreen() {
    val a = LocalActions.current
    val games by a.repo.games.collectAsStateWithLifecycle()
    val platforms by a.repo.platforms.collectAsStateWithLifecycle()
    val emulators by a.repo.emulators.collectAsStateWithLifecycle()
    val selfUpdate by a.repo.selfUpdate.collectAsStateWithLifecycle()
    var selfUpdateOpen by remember { mutableStateOf(false) }
    if (selfUpdateOpen) SelfUpdateDialog(onDismiss = { selfUpdateOpen = false })

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 8.dp, end = 20.dp, top = 16.dp, bottom = 24.dp)
            .widthIn(max = 760.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.tab_settings), style = MaterialTheme.typography.headlineMedium)

        Row(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(Bramble.Surface).padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(72.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                val context = LocalContext.current
                Text("Bramble " + (a.repo.apps.versionName(context.packageName) ?: ""), style = MaterialTheme.typography.titleLarge)
                Text(
                    stringResource(R.string.settings_summary, games.size, formatSize(games.sumOf { it.sizeBytes }), platforms.size, emulators.size),
                    style = MaterialTheme.typography.bodyMedium, color = Bramble.TextDim,
                )
            }
            selfUpdate?.let { u ->
                Spacer(Modifier.width(12.dp))
                FocusSurface({ selfUpdateOpen = true }, shape = RoundedCornerShape(50), color = Bramble.Berry, glow = Color.White) {
                    Row(Modifier.padding(horizontal = 18.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.SystemUpdate, null, Modifier.size(19.dp), tint = Color.White)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.self_update_button, u.tag), style = MaterialTheme.typography.labelLarge, color = Color.White)
                    }
                }
            }
        }

        Row_(stringResource(R.string.settings_rescan_title), stringResource(R.string.settings_rescan_subtitle), Icons.Outlined.Refresh) { a.repo.rescanAll() }
        Row_(stringResource(R.string.tab_emulators), stringResource(R.string.settings_emulators_subtitle), Icons.Outlined.SportsEsports) { a.goTo(Tab.Emulators) }

        val checking by a.repo.checkingUpdates.collectAsStateWithLifecycle()
        val updates by a.repo.updates.collectAsStateWithLifecycle()
        val last = a.repo.lastUpdateCheck
        Row_(
            stringResource(R.string.settings_updates_title),
            when {
                checking -> stringResource(R.string.settings_updates_checking)
                updates.isNotEmpty() || selfUpdate != null -> {
                    val names = listOfNotNull("Bramble".takeIf { selfUpdate != null }) +
                        updates.keys.mapNotNull { id -> emulators.firstOrNull { it.id == id }?.name }
                    pluralStringResource(R.plurals.settings_updates_available, names.size, names.joinToString(", "))
                }
                last > 0 -> stringResource(R.string.settings_updates_up_to_date, formatWhen(last).replaceFirstChar { it.lowercase() })
                else -> stringResource(R.string.settings_updates_hint)
            },
            Icons.Outlined.SystemUpdate,
        ) {
            when {
                selfUpdate != null -> selfUpdateOpen = true
                updates.isNotEmpty() -> a.goTo(Tab.Emulators)
                else -> a.repo.checkUpdates(force = true)
            }
        }

        Appearance()
        HomeAndBackup()

        dev.bramble.frontend.ui.community.CommunityCard()

        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.settings_controls_header), style = MaterialTheme.typography.labelSmall, color = Bramble.TextFaint)
        Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(Bramble.Surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Control(stringResource(R.string.settings_control_dpad), stringResource(R.string.settings_control_dpad_action))
            Control("A", stringResource(R.string.settings_control_a_action))
            Control("B", stringResource(R.string.settings_control_b_action))
            Control("Y", stringResource(R.string.settings_control_y_action))
            Control("L1 · R1", stringResource(R.string.settings_control_shoulders_action))
        }

        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.settings_launch_header), style = MaterialTheme.typography.labelSmall, color = Bramble.TextFaint)
        Text(
            stringResource(R.string.settings_launch_body),
            style = MaterialTheme.typography.bodyMedium, color = Bramble.TextDim,
        )
    }
}

@Composable
private fun Row_(title: String, subtitle: String, icon: ImageVector, onClick: () -> Unit) {
    FocusSurface(onClick, Modifier.fillMaxWidth(), focusScale = 1.02f) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = Bramble.Berry)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Bramble.TextFaint)
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = Bramble.TextFaint)
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Spacer(Modifier.height(4.dp))
    Text(title, style = MaterialTheme.typography.labelSmall, color = Bramble.TextFaint)
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(Bramble.Surface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) { content() }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Appearance() {
    val ui = LocalActions.current.repo.ui
    val accent by ui.accent.collectAsStateWithLifecycle()
    val size by ui.coverSize.collectAsStateWithLifecycle()
    val carousel by ui.carousel.collectAsStateWithLifecycle()
    val device by ui.showDevice.collectAsStateWithLifecycle()
    Section(stringResource(R.string.settings_appearance_header)) {
        Column {
            Text(stringResource(R.string.settings_accent), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                dev.bramble.frontend.ui.emulators.Swatches.forEach { c ->
                    FocusSurface(
                        { ui.setAccent(c) }, Modifier.size(34.dp), shape = androidx.compose.foundation.shape.CircleShape,
                        color = Color(c), glow = Color.White, outline = c == accent,
                    ) {
                        if (c == accent) Icon(Icons.Outlined.Check, null, Modifier.align(Alignment.Center).size(18.dp), tint = Color.White)
                    }
                }
            }
        }
        Column {
            Text(stringResource(R.string.settings_cover_size), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                dev.bramble.frontend.data.CoverSize.entries.forEach { s ->
                    dev.bramble.frontend.ui.emulators.ChoiceChip(s.label, s == size) { ui.setCoverSize(s) }
                }
            }
        }
        Column {
            Text(stringResource(R.string.settings_library_view), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                dev.bramble.frontend.ui.emulators.ChoiceChip(stringResource(R.string.settings_view_grid), !carousel) { ui.setCarousel(false) }
                dev.bramble.frontend.ui.emulators.ChoiceChip(stringResource(R.string.settings_view_carousel), carousel) { ui.setCarousel(true) }
            }
        }
        SwitchRow(stringResource(R.string.settings_device_title), stringResource(R.string.settings_device_subtitle), device) { ui.setShowDevice(it) }
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    FocusSurface({ onChange(!checked) }, Modifier.fillMaxWidth(), color = Color.Transparent, outline = false, focusScale = 1.01f) {
        Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Bramble.TextFaint)
            }
            androidx.compose.material3.Switch(checked, onChange)
        }
    }
}

@Composable
private fun HomeAndBackup() {
    val a = LocalActions.current
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val appsVersion by a.repo.appsVersion.collectAsStateWithLifecycle()
    // Re-read when coming back from Android's home picker.
    val offered = androidx.compose.runtime.remember(appsVersion) { dev.bramble.frontend.launch.HomeApp.isOffered(context) }
    val isHome = androidx.compose.runtime.remember(appsVersion) { dev.bramble.frontend.launch.HomeApp.isDefault(context) }

    val export = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) scope.launch {
            a.repo.exportBackup(uri).onSuccess { a.message(Txt.get(R.string.settings_backup_saved)) }
                .onFailure { a.message(Txt.get(R.string.settings_backup_save_failed, it.message ?: "")) }
        }
    }
    val import = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) scope.launch {
            a.repo.importBackup(uri).onSuccess { a.message(Txt.get(R.string.settings_backup_imported, it.toString())) }
                .onFailure { a.message(Txt.get(R.string.settings_backup_import_failed, it.message ?: "")) }
        }
    }

    val exportName = stringResource(R.string.settings_backup_filename, java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(java.util.Date()))
    Section(stringResource(R.string.settings_system_header)) {
        SwitchRow(
            stringResource(R.string.settings_home_title),
            stringResource(
                when {
                    isHome -> R.string.settings_home_active
                    offered -> R.string.settings_home_offered
                    else -> R.string.settings_home_off
                },
            ),
            offered,
        ) { dev.bramble.frontend.launch.HomeApp.set(context, it); a.repo.notifyAppsChanged() }
    }

    Section(stringResource(R.string.settings_backup_header)) {
        Text(
            stringResource(R.string.settings_backup_body),
            style = MaterialTheme.typography.bodySmall, color = Bramble.TextDim,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FocusSurface({ export.launch(exportName) }, shape = androidx.compose.foundation.shape.RoundedCornerShape(50), color = Bramble.SurfaceHigh) {
                Text(stringResource(R.string.settings_backup_export),Modifier.padding(horizontal = 18.dp, vertical = 10.dp), style = MaterialTheme.typography.labelLarge)
            }
            FocusSurface({ import.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }, shape = androidx.compose.foundation.shape.RoundedCornerShape(50), color = Bramble.SurfaceHigh) {
                Text(stringResource(R.string.settings_backup_import),Modifier.padding(horizontal = 18.dp, vertical = 10.dp), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun Control(button: String, action: String) {
    Row {
        Text(button, Modifier.width(130.dp), style = MaterialTheme.typography.labelLarge, color = Bramble.Text)
        Text(action, style = MaterialTheme.typography.bodyMedium, color = Bramble.TextDim)
    }
}
