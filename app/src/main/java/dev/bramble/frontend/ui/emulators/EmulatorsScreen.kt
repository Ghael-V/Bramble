// SPDX-FileCopyrightText: 2026 Bramble Project
// SPDX-License-Identifier: LicenseRef-PolyForm-Shield-1.0.0

package dev.bramble.frontend.ui.emulators

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.InstallMobile
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.LinearProgressIndicator
import dev.bramble.frontend.data.DownloadState
import dev.bramble.frontend.data.ReleaseApk
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.res.stringResource
import dev.bramble.frontend.R
import dev.bramble.frontend.data.Emulator
import dev.bramble.frontend.data.LaunchMode
import dev.bramble.frontend.data.Platform
import dev.bramble.frontend.launch.LaunchResult
import dev.bramble.frontend.ui.LocalActions
import dev.bramble.frontend.ui.components.EmulatorIcon
import dev.bramble.frontend.ui.components.FocusSurface
import dev.bramble.frontend.ui.components.Pill
import dev.bramble.frontend.ui.components.argb
import dev.bramble.frontend.ui.theme.Bramble

@Composable
fun EmulatorsScreen() {
    val a = LocalActions.current
    val emulators by a.repo.emulators.collectAsStateWithLifecycle()
    val platforms by a.repo.platforms.collectAsStateWithLifecycle()
    val appsVersion by a.repo.appsVersion.collectAsStateWithLifecycle()

    LazyVerticalGrid(
        GridCells.Adaptive(300.dp),
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 8.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(bottom = 4.dp)) {
                Text(stringResource(R.string.emus_title), style = MaterialTheme.typography.headlineMedium)
                Text(
                    stringResource(R.string.emus_intro),
                    style = MaterialTheme.typography.bodyMedium, color = Bramble.TextDim,
                )
            }
        }
        items(emulators, key = { it.id }) { emu -> EmulatorCard(emu, platforms, appsVersion) }
        item {
            FocusSurface({ a.editEmulator(null) }, Modifier.fillMaxWidth().heightIn(min = 150.dp), color = Color.Transparent) {
                Column(
                    Modifier.align(Alignment.Center).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.size(48.dp).border(2.dp, Bramble.Outline, RoundedCornerShape(50)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Add, null, tint = Bramble.Berry)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.emus_add), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.emus_add_hint),style = MaterialTheme.typography.bodySmall, color = Bramble.TextFaint)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmulatorCard(emu: Emulator, platforms: List<Platform>, appsVersion: Int) {
    val a = LocalActions.current
    val apps = a.repo.apps
    val downloads by a.repo.downloads.collectAsStateWithLifecycle()
    val updates by a.repo.updates.collectAsStateWithLifecycle()
    val pkg = remember(emu, appsVersion) { apps.resolvePackage(emu) }
    val version = remember(pkg, appsVersion) { pkg?.let { apps.versionName(it) } }
    val variants = remember(emu, appsVersion) { apps.installedVariants(emu) }
    val spec = pkg?.let { emu.launchFor(it) } ?: emu.launch
    val color = emu.color.argb()

    Column(
        Modifier.fillMaxWidth().padding(0.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().background(Bramble.Surface, MaterialTheme.shapes.medium).padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EmulatorIcon(emu, apps, pkg, size = 52.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(emu.name, style = MaterialTheme.typography.titleLarge)
                    Text(
                        emu.summary.ifBlank { pkg ?: emu.packageCandidates.firstOrNull() ?: "" },
                        style = MaterialTheme.typography.bodySmall, color = Bramble.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                StatusBadge(pkg != null, version)
            }
            Spacer(Modifier.height(12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                platforms.filter { it.id in emu.platformIds }.forEach { Pill(it.shortName, it.color.argb()) }
                Pill(
                    when (spec.mode) {
                        LaunchMode.CONTENT_URI -> stringResource(R.string.emus_mode_content)
                        LaunchMode.EXTRAS -> stringResource(R.string.emus_mode_path)
                        LaunchMode.APP_ONLY -> stringResource(R.string.emus_mode_app_only)
                    },
                    Bramble.TextDim,
                )
            }
            if (pkg != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    pkg + if (variants.size > 1) "  ·  " + stringResource(R.string.emus_versions_installed, variants.size) else "",
                    style = MaterialTheme.typography.bodySmall, color = Bramble.TextFaint, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            val download = downloads[emu.id]
            val update = updates[emu.id]
            if (update != null && download == null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.emus_new_version, update.tag.removePrefix("ironlemon-")),
                    style = MaterialTheme.typography.labelMedium, color = Bramble.Leaf,
                )
            }
            when (download) {
                is DownloadState.Downloading -> {
                    Spacer(Modifier.height(10.dp))
                    val f = download.fraction
                    if (f != null) LinearProgressIndicator({ f }, Modifier.fillMaxWidth().height(4.dp), color = color, trackColor = Bramble.Outline)
                    else LinearProgressIndicator(Modifier.fillMaxWidth().height(4.dp), color = color, trackColor = Bramble.Outline)
                }
                is DownloadState.Failed -> {
                    Spacer(Modifier.height(8.dp))
                    Text(download.message, style = MaterialTheme.typography.bodySmall, color = Bramble.Danger, maxLines = 2)
                }
                is DownloadState.Ready -> {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (download.needsPermission) stringResource(R.string.emus_allow_install_hint)
                        else stringResource(R.string.emus_downloaded_confirm),
                        style = MaterialTheme.typography.bodySmall, color = Bramble.TextDim, maxLines = 2,
                    )
                }
                else -> {}
            }
            Spacer(Modifier.height(14.dp))
            // Wraps: with an update there are three buttons, too wide for a narrow card.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InstallButton(emu, pkg, download, update, color)
                if (pkg != null) {
                    CardButton(Icons.AutoMirrored.Outlined.OpenInNew, stringResource(R.string.common_open), color) {
                        (a.repo.openEmulator(emu) as? LaunchResult.Failed)?.let { a.fail(it) }
                    }
                }
                CardButton(Icons.Outlined.Tune, stringResource(R.string.emus_configure),Bramble.TextDim) { a.editEmulator(emu) }
            }
        }
    }
}

/** Download / update / install, depending on what's installed and what the download is doing. */
@Composable
private fun InstallButton(emu: Emulator, pkg: String?, download: DownloadState?, update: ReleaseApk?, color: Color) {
    val a = LocalActions.current
    val repo = a.repo
    val canFetch = repo.canInstall(emu)
    fun v(tag: String) = tag.removePrefix("ironlemon-")
    when (download) {
        DownloadState.Checking -> CardButton(Icons.Outlined.Download, stringResource(R.string.emus_checking), color, enabled = false) {}
        is DownloadState.Downloading ->
            CardButton(Icons.Outlined.Download, download.fraction?.let { stringResource(R.string.emus_downloading_pct, (it * 100).toInt()) } ?: stringResource(R.string.emus_downloading), color, enabled = false) {}
        is DownloadState.Ready ->
            CardButton(Icons.Outlined.InstallMobile, if (download.needsPermission) stringResource(R.string.emus_allow_and_install) else stringResource(R.string.emus_install_version, v(download.tag)), color) { repo.install(emu) }
        is DownloadState.Failed -> CardButton(Icons.Outlined.Refresh, stringResource(R.string.common_retry), color) { repo.install(emu) }
        null -> when {
            pkg == null && canFetch -> CardButton(Icons.Outlined.Download, stringResource(R.string.common_download), color) { repo.install(emu) }
            update != null -> CardButton(Icons.Outlined.SystemUpdate, stringResource(R.string.emus_update_to, v(update.tag)), Bramble.Leaf) { repo.install(emu) }
            pkg == null && !emu.downloadUrl.isNullOrBlank() -> CardButton(Icons.Outlined.Download, stringResource(R.string.common_download), color) {
                (repo.openDownload(emu) as? LaunchResult.Failed)?.let { a.message(it.message) }
            }
            pkg == null -> CardButton(Icons.AutoMirrored.Outlined.OpenInNew, stringResource(R.string.common_open), color, enabled = false) {}
            else -> {}
        }
    }
}

@Composable
private fun StatusBadge(installed: Boolean, version: String?) {
    Column(horizontalAlignment = Alignment.End) {
        Text(
            if (installed) stringResource(R.string.emus_installed) else stringResource(R.string.emus_not_installed),
            style = MaterialTheme.typography.labelSmall,
            color = if (installed) Bramble.Leaf else Bramble.TextFaint,
        )
        if (version != null) Text("v" + version.removePrefix("v"), style = MaterialTheme.typography.bodySmall, color = Bramble.TextFaint, maxLines = 1)
    }
}

@Composable
private fun CardButton(icon: ImageVector, label: String, color: Color, enabled: Boolean = true, onClick: () -> Unit) {
    FocusSurface(
        { if (enabled) onClick() }, shape = RoundedCornerShape(50),
        color = if (enabled) color.copy(alpha = 0.16f) else Bramble.SurfaceHigh, glow = color,
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(17.dp), tint = if (enabled) color else Bramble.TextFaint)
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = if (enabled) Bramble.Text else Bramble.TextFaint)
        }
    }
}
