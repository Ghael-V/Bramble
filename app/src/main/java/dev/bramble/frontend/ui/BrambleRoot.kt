// SPDX-FileCopyrightText: 2026 Bramble Project
// SPDX-License-Identifier: LicenseRef-PolyForm-Shield-1.0.0

package dev.bramble.frontend.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.bramble.frontend.R
import dev.bramble.frontend.data.Emulator
import dev.bramble.frontend.data.Game
import dev.bramble.frontend.data.Platform
import dev.bramble.frontend.data.Repository
import dev.bramble.frontend.launch.LaunchResult
import dev.bramble.frontend.ui.components.FocusSurface
import dev.bramble.frontend.ui.emulators.EmulatorEditor
import dev.bramble.frontend.ui.emulators.EmulatorsScreen
import dev.bramble.frontend.ui.game.GameDetail
import dev.bramble.frontend.ui.home.HomeScreen
import dev.bramble.frontend.ui.library.LibraryScreen
import dev.bramble.frontend.ui.settings.SettingsScreen
import dev.bramble.frontend.ui.systems.PlatformEditor
import dev.bramble.frontend.ui.systems.SystemsScreen
import dev.bramble.frontend.ui.theme.Bramble
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

enum class Tab(@androidx.annotation.StringRes val labelRes: Int, val icon: ImageVector) {
    Home(R.string.tab_home, Icons.Outlined.Home),
    Library(R.string.tab_library, Icons.Outlined.Apps),
    Stats(R.string.tab_stats, Icons.Outlined.Insights),
    Achievements(R.string.tab_achievements, Icons.Outlined.EmojiEvents),
    Emulators(R.string.tab_emulators, Icons.Outlined.SportsEsports),
    Systems(R.string.tab_systems, Icons.Outlined.Memory),
    Settings(R.string.tab_settings, Icons.Outlined.Settings),
    ;

    val label: String get() = dev.bramble.frontend.data.Txt.get(labelRes)
}

/** Actions every screen can trigger, so screens stay free of navigation state. */
class AppActions(
    val repo: Repository,
    val openGame: (Game) -> Unit,
    val play: (Game, String?) -> Unit,
    val pickFolder: (platformId: String) -> Unit,
    val editEmulator: (Emulator?) -> Unit,
    val editPlatform: (Platform?) -> Unit,
    val goTo: (Tab) -> Unit,
    /** Platform the library opens filtered to (null = all). */
    val libraryFilter: androidx.compose.runtime.MutableState<String?>,
    val message: (String) -> Unit,
    /** Shows a failed launch; offers "Descargar" when the emulator is missing and has a page. */
    val fail: (LaunchResult.Failed) -> Unit,
)

val LocalActions = staticCompositionLocalOf<AppActions> { error("no actions") }

@Composable
fun BrambleRoot(
    repo: Repository,
    shoulder: kotlinx.coroutines.flow.Flow<Int>,
    showReminder: Boolean = false,
    playRequests: kotlinx.coroutines.flow.MutableSharedFlow<String>? = null,
) {
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    var reminder by rememberSaveable { mutableStateOf(showReminder) }
    var openGameId by rememberSaveable { mutableStateOf<String?>(null) }

    // L1 / R1 switch sections, like a console menu.
    LaunchedEffect(shoulder) {
        shoulder.collect { dir ->
            if (openGameId == null) tab = Tab.entries[(tab.ordinal + dir + Tab.entries.size) % Tab.entries.size]
        }
    }
    var editingEmulator by remember { mutableStateOf<Emulator?>(null) }
    var creatingEmulator by remember { mutableStateOf(false) }
    var editingPlatform by remember { mutableStateOf<Platform?>(null) }
    var creatingPlatform by remember { mutableStateOf(false) }
    var folderTarget by rememberSaveable { mutableStateOf<String?>(null) }
    val libraryFilter = rememberSaveable { mutableStateOf<String?>(null) }

    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val scan by repo.scan.collectAsStateWithLifecycle()
    val games by repo.games.collectAsStateWithLifecycle()
    val downloadLabel = stringResource(R.string.common_download)
    val gameGoneMsg = stringResource(R.string.root_game_gone)

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        val target = folderTarget
        if (uri != null && target != null) repo.addFolder(target, uri)
        folderTarget = null
    }

    val fail: (LaunchResult.Failed) -> Unit = { r ->
        scope.launch {
            val download = r.download
            val result = snackbar.showSnackbar(
                r.message,
                actionLabel = if (download != null) downloadLabel else null,
                withDismissAction = download != null,
                duration = if (download != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed && download != null) {
                if (repo.canInstall(download)) {
                    // Bramble downloads it; the Emulators screen shows the progress.
                    repo.install(download)
                    tab = Tab.Emulators
                } else {
                    (repo.openDownload(download) as? LaunchResult.Failed)?.let { snackbar.showSnackbar(it.message) }
                }
            }
        }
    }

    val actions = remember {
        AppActions(
            repo = repo,
            openGame = { openGameId = it.id },
            play = { game, emuId ->
                when (val r = repo.launch(game, emuId)) {
                    is LaunchResult.Started -> {
                        r.notice?.let { scope.launch { snackbar.showSnackbar(it) } }
                        dev.bramble.frontend.launch.Shortcuts.pushRecent(context, repo, game)
                    }
                    is LaunchResult.Failed -> fail(r)
                }
            },
            pickFolder = { id -> folderTarget = id; folderPicker.launch(null) },
            editEmulator = { e -> if (e == null) creatingEmulator = true else editingEmulator = e },
            editPlatform = { p -> if (p == null) creatingPlatform = true else editingPlatform = p },
            goTo = { tab = it },
            libraryFilter = libraryFilter,
            message = { scope.launch { snackbar.showSnackbar(it) } },
            fail = fail,
        )
    }

    // B / back on another section goes to Inicio; on Inicio, when Bramble is the home app, it stays.
    androidx.activity.compose.BackHandler(enabled = tab != Tab.Home) { tab = Tab.Home }
    androidx.activity.compose.BackHandler(enabled = tab == Tab.Home && dev.bramble.frontend.launch.HomeApp.isDefault(context)) {}

    // A home-screen shortcut: wait for the library, then play the game on its last disc.
    LaunchedEffect(playRequests) {
        playRequests?.collect { id ->
            playRequests.resetReplayCache()
            val all = kotlinx.coroutines.withTimeoutOrNull(5_000) { repo.games.first { list -> list.any { it.id == id } } }
            val game = all?.firstOrNull { it.id == id }
            if (game == null) {
                snackbar.showSnackbar(gameGoneMsg)
            } else {
                val lastDisc = repo.meta(repo.headId(id)).lastDisc
                actions.play(repo.discsOf(game).firstOrNull { it.disc == lastDisc } ?: game, null)
            }
        }
    }

    CompositionLocalProvider(LocalActions provides actions) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .background(Brush.radialGradient(listOf(Color(0xFF231333), Bramble.Bg), radius = 1800f)),
        ) {
            val wide = maxWidth > maxHeight
            if (wide) {
                Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                    NavRail(tab) { tab = it }
                    Content(tab, Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                    Content(tab, Modifier.weight(1f).fillMaxWidth())
                    BottomBar(tab) { tab = it }
                }
            }

            if (scan.running) {
                Column(
                    Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 8.dp)
                        .clip(RoundedCornerShape(50)).background(Bramble.SurfaceHigher).padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        stringResource(R.string.root_scanning, scan.platform.orEmpty()) + (scan.folder?.let { " · $it" } ?: ""),
                        style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.width(260.dp),
                    )
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(Modifier.width(260.dp).height(3.dp), color = Bramble.Berry, trackColor = Bramble.Outline)
                }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing))
        }

        games.firstOrNull { it.id == openGameId }?.let { game ->
            GameDetail(game, onDismiss = { openGameId = null })
        }
        if (creatingEmulator || editingEmulator != null) {
            EmulatorEditor(editingEmulator, onDismiss = { creatingEmulator = false; editingEmulator = null })
        }
        if (creatingPlatform || editingPlatform != null) {
            PlatformEditor(editingPlatform, onDismiss = { creatingPlatform = false; editingPlatform = null })
        }
        if (reminder) {
            dev.bramble.frontend.ui.community.SupportReminder(onDismiss = { reminder = false })
        }
        // Bramble's own update: offered once per start, after the reminder, unless the user skipped that release.
        val selfUpdate by repo.selfUpdate.collectAsStateWithLifecycle()
        var selfUpdateOffered by rememberSaveable { mutableStateOf(false) }
        var selfUpdateOpen by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(selfUpdate, reminder) {
            val u = selfUpdate ?: return@LaunchedEffect
            if (!reminder && !selfUpdateOffered && u.tag != repo.skippedSelfUpdate) {
                selfUpdateOffered = true
                selfUpdateOpen = true
            }
        }
        if (selfUpdateOpen) {
            dev.bramble.frontend.ui.settings.SelfUpdateDialog(onDismiss = { selfUpdateOpen = false })
        }
    }
}

@Composable
private fun Content(tab: Tab, modifier: Modifier) {
    AnimatedContent(tab, modifier, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "tab") { t ->
        when (t) {
            Tab.Home -> HomeScreen()
            Tab.Library -> LibraryScreen()
            Tab.Stats -> dev.bramble.frontend.ui.stats.StatsScreen()
            Tab.Achievements -> dev.bramble.frontend.ui.achievements.AchievementsScreen()
            Tab.Emulators -> EmulatorsScreen()
            Tab.Systems -> SystemsScreen()
            Tab.Settings -> SettingsScreen()
        }
    }
}

@Composable
private fun NavRail(current: Tab, onSelect: (Tab) -> Unit) {
    Column(
        // Seven sections must fit a 1080p handheld in landscape (~400 dp tall between the system bars);
        // it scrolls if a screen is shorter still.
        Modifier.fillMaxHeight().width(92.dp).verticalScroll(rememberScrollState()).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Image(painterResource(R.drawable.ic_launcher_foreground), "Bramble", Modifier.size(32.dp))
        Tab.entries.forEach { t -> NavItem(t, t == current, Modifier.size(width = 80.dp, height = 47.dp)) { onSelect(t) } }
    }
}

@Composable
private fun NavItem(tab: Tab, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    FocusSurface(
        onClick, modifier,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) Bramble.Berry.copy(alpha = 0.18f) else Color.Transparent,
        focusScale = 1.06f,
        outline = false,
    ) {
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(tab.icon, null, tint = if (selected) Bramble.Berry else Bramble.TextDim, modifier = Modifier.size(22.dp))
            Text(
                tab.label, style = MaterialTheme.typography.labelSmall,
                color = if (selected) Bramble.Text else Bramble.TextFaint, maxLines = 1,
            )
        }
        // A dot on Emulators while an emulator has an update.
        if (tab == Tab.Emulators) {
            val updates by LocalActions.current.repo.updates.collectAsStateWithLifecycle()
            if (updates.isNotEmpty()) {
                Box(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 14.dp).size(9.dp).clip(RoundedCornerShape(50)).background(Bramble.Leaf))
            }
        }
        // And on Settings while Bramble itself has one.
        if (tab == Tab.Settings) {
            val self by LocalActions.current.repo.selfUpdate.collectAsStateWithLifecycle()
            if (self != null) {
                Box(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 14.dp).size(9.dp).clip(RoundedCornerShape(50)).background(Bramble.Leaf))
            }
        }
    }
}

@Composable
private fun BottomBar(current: Tab, onSelect: (Tab) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Bramble.Surface).padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Tab.entries.forEach { t -> NavItem(t, t == current, Modifier.weight(1f).height(54.dp)) { onSelect(t) } }
    }
}
