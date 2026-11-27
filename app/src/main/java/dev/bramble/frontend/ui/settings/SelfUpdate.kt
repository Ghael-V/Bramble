// SPDX-FileCopyrightText: 2026 Bramble Project
// SPDX-License-Identifier: LicenseRef-PolyForm-Shield-1.0.0

package dev.bramble.frontend.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.bramble.frontend.R
import dev.bramble.frontend.data.DownloadState
import dev.bramble.frontend.data.Presets
import dev.bramble.frontend.ui.LocalActions
import dev.bramble.frontend.ui.components.FocusSurface
import dev.bramble.frontend.ui.theme.Bramble

/**
 * Offers Bramble's newest release, like Lemon and CapyPS5 offer theirs: what changed, then download
 * with progress and Android's installer, which always asks. Closes itself once nothing is on offer.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SelfUpdateDialog(onDismiss: () -> Unit) {
    val repo = LocalActions.current.repo
    val update by repo.selfUpdate.collectAsStateWithLifecycle()
    val downloads by repo.downloads.collectAsStateWithLifecycle()
    val apk = update
    if (apk == null) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val context = LocalContext.current
    val installed = remember { repo.apps.versionName(context.packageName).orEmpty() }
    val state = downloads[Presets.SELF_ID]
    val busy = state is DownloadState.Checking || state is DownloadState.Downloading
    val first = remember { FocusRequester() }

    // Landscape handhelds are short: the notes get only the height the buttons leave.
    val maxHeight = LocalConfiguration.current.screenHeightDp.dp * 0.84f
    Dialog(onDismissRequest = { if (!busy) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.widthIn(max = 680.dp).fillMaxWidth(0.9f).heightIn(max = maxHeight).clip(MaterialTheme.shapes.large)
                .background(Bramble.Surface).padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(48.dp))
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(stringResource(R.string.self_update_title), style = MaterialTheme.typography.titleLarge, maxLines = 1)
                    Text(
                        stringResource(R.string.self_update_versions, apk.tag, installed),
                        style = MaterialTheme.typography.bodyMedium, color = Bramble.TextDim,
                    )
                }
            }
            val notes = remember(apk.notes) { plainNotes(apk.notes) }
            if (notes.isNotEmpty()) {
                Text(
                    notes,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f, fill = false).fillMaxWidth().clip(MaterialTheme.shapes.medium)
                        .background(Bramble.SurfaceHigh).padding(14.dp).verticalScroll(rememberScrollState()),
                )
            }
            when (state) {
                DownloadState.Checking -> Text(stringResource(R.string.self_update_checking), color = Bramble.TextDim)
                is DownloadState.Downloading -> {
                    LinearProgressIndicator(
                        progress = { state.fraction ?: 0f }, modifier = Modifier.fillMaxWidth(),
                        color = Bramble.Berry, trackColor = Bramble.SurfaceHigher,
                    )
                    Text(
                        stringResource(R.string.self_update_downloading, ((state.fraction ?: 0f) * 100).toInt()),
                        style = MaterialTheme.typography.bodySmall, color = Bramble.TextDim,
                    )
                }
                is DownloadState.Ready -> Text(
                    stringResource(if (state.needsPermission) R.string.self_update_permission else R.string.self_update_installer),
                    style = MaterialTheme.typography.bodyMedium, color = Bramble.TextDim,
                )
                is DownloadState.Failed -> Text(state.message, style = MaterialTheme.typography.bodyMedium, color = Bramble.Danger)
                null -> Unit
            }
            Spacer(Modifier.height(2.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!busy) {
                    val label = when (state) {
                        is DownloadState.Ready -> R.string.self_update_install
                        is DownloadState.Failed -> R.string.common_retry
                        else -> R.string.self_update_download
                    }
                    DialogButton(stringResource(label), primary = true, modifier = Modifier.focusRequester(first)) { repo.installSelf() }
                }
                DialogButton(stringResource(R.string.self_update_later)) { onDismiss() }
                if (state == null) {
                    DialogButton(stringResource(R.string.self_update_skip)) { repo.skipSelfUpdate(apk.tag); onDismiss() }
                }
            }
        }
    }
    LaunchedEffect(busy) { if (!busy) runCatching { first.requestFocus() } }
}

@Composable
private fun DialogButton(label: String, primary: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    FocusSurface(
        onClick, modifier, shape = RoundedCornerShape(50),
        color = if (primary) Bramble.Berry else Bramble.SurfaceHigher, glow = Color.White,
    ) {
        Text(
            label, Modifier.padding(horizontal = 20.dp, vertical = 11.dp),
            style = MaterialTheme.typography.labelLarge, color = if (primary) Color.White else Bramble.Text,
        )
    }
}

/** Release notes are Markdown on Forgejo and GitHub: shown as plain text, without the marks. */
private fun plainNotes(md: String): String = md.lines().joinToString("\n") { line ->
    line.replace(Regex("^#{1,6}\\s*"), "").replace(Regex("^\\s*[-*]\\s+"), "• ").replace("**", "").replace("__", "").replace("`", "")
}.replace(Regex("\n{3,}"), "\n\n").trim()
