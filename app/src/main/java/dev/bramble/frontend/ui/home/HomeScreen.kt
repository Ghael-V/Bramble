// SPDX-FileCopyrightText: 2026 Bramble Project
// SPDX-License-Identifier: LicenseRef-PolyForm-Shield-1.0.0

@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package dev.bramble.frontend.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.BatteryStd
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.bramble.frontend.R
import dev.bramble.frontend.data.Txt
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.bramble.frontend.data.Emulator
import dev.bramble.frontend.data.Game
import dev.bramble.frontend.data.GameMeta
import dev.bramble.frontend.data.Platform
import dev.bramble.frontend.ui.LocalActions
import dev.bramble.frontend.ui.Tab
import dev.bramble.frontend.ui.components.Cover
import dev.bramble.frontend.ui.components.EmulatorIcon
import dev.bramble.frontend.ui.components.FocusSurface
import dev.bramble.frontend.ui.components.GameCard
import dev.bramble.frontend.ui.components.Pill
import dev.bramble.frontend.ui.components.SectionHeader
import dev.bramble.frontend.ui.components.argb
import dev.bramble.frontend.ui.components.formatWhen
import dev.bramble.frontend.ui.components.rememberImage
import dev.bramble.frontend.ui.theme.Bramble
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen() {
    val a = LocalActions.current
    val repo = a.repo
    val games by repo.library.collectAsStateWithLifecycle()
    val meta by repo.meta.collectAsStateWithLifecycle()
    val platforms by repo.platforms.collectAsStateWithLifecycle()
    val emulators by repo.emulators.collectAsStateWithLifecycle()
    val appsVersion by repo.appsVersion.collectAsStateWithLifecycle()
    val byId = remember(platforms) { platforms.associateBy { it.id } }

    val recent = remember(games, meta) {
        games.filter { (meta[it.id]?.lastPlayed ?: 0) > 0 }.sortedByDescending { meta[it.id]!!.lastPlayed }.take(15)
    }
    val favorites = remember(games, meta) { games.filter { meta[it.id]?.favorite == true }.sortedBy { repo.displayTitle(it).lowercase() } }
    val newest = remember(games) { games.sortedByDescending { it.addedAt }.take(15) }
    val playing = remember(games, meta) {
        games.filter { meta[it.id]?.status == dev.bramble.frontend.data.GameStatus.Playing }.sortedByDescending { meta[it.id]?.lastPlayed ?: 0 }
    }
    val hero = recent.firstOrNull() ?: newest.firstOrNull()

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 8.dp, end = 24.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        item { Header(games.size, emulators.count { repo.apps.resolvePackage(it) != null }.also { appsVersion }) }

        if (games.isEmpty()) {
            item { Welcome(platforms) }
        } else if (hero != null) {
            item { Hero(hero, byId[hero.platformId], meta[hero.id] ?: GameMeta(), repo.displayTitle(hero), repo.emulatorFor(hero)) }
        }

        if (playing.isNotEmpty()) item {
            GameRow(stringResource(R.string.home_now_playing), playing, byId, meta, subtitle = stringResource(R.string.home_now_playing_subtitle))
        }
        if (recent.size > 1) item { GameRow(stringResource(R.string.home_continue), recent.drop(1), byId, meta) }
        if (favorites.isNotEmpty()) item { GameRow(stringResource(R.string.home_favorites), favorites, byId, meta) }
        if (games.isNotEmpty() && recent.isEmpty()) item { GameRow(stringResource(R.string.home_recently_added), newest, byId, meta) }

        platforms.forEach { p ->
            val list = games.filter { it.platformId == p.id }.sortedBy { repo.displayTitle(it).lowercase() }
            if (list.isNotEmpty()) {
                item(key = "row-${p.id}") {
                    GameRow(p.name, list.take(20), byId, meta, subtitle = pluralStringResource(R.plurals.home_games_count, list.size, list.size), platformId = p.id)
                }
            }
        }

        item { EmulatorStrip(emulators, appsVersion) }
        item { dev.bramble.frontend.ui.community.CommunityCard(Modifier.padding(start = 8.dp)) }
    }
}

@Composable
private fun Header(gameCount: Int, installed: Int) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(15_000) } }
    val hour = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY)
    val greeting = stringResource(
        when (hour) { in 6..13 -> R.string.home_greeting_morning; in 14..20 -> R.string.home_greeting_afternoon; else -> R.string.home_greeting_evening },
    )
    val locale = Txt.locale
    val datePattern = remember(locale) { android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM") }
    val a = LocalActions.current
    val showDevice by a.repo.ui.showDevice.collectAsStateWithLifecycle()
    Row(Modifier.fillMaxWidth().padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(greeting, style = MaterialTheme.typography.headlineMedium)
            Text(
                pluralStringResource(R.plurals.home_games_count, gameCount, gameCount) + " · " +
                    pluralStringResource(R.plurals.home_emulators_installed, installed, installed),
                style = MaterialTheme.typography.bodyMedium, color = Bramble.TextDim,
            )
        }
        if (gameCount > 0) {
            FocusSurface(
                { a.repo.randomGame()?.let { a.openGame(it) } },
                shape = RoundedCornerShape(50), color = Bramble.SurfaceHigh,
            ) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Casino, null, Modifier.size(19.dp), tint = Bramble.Berry)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.home_random), style = MaterialTheme.typography.labelLarge)
                }
            }
            Spacer(Modifier.width(20.dp))
        }
        if (showDevice) {
            DeviceStatus(now)
            Spacer(Modifier.width(20.dp))
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(now)), style = MaterialTheme.typography.headlineSmall)
            Text(
                SimpleDateFormat(datePattern, locale).format(Date(now)).replaceFirstChar { it.uppercase(locale) },
                style = MaterialTheme.typography.bodySmall, color = Bramble.TextFaint,
            )
        }
    }
}

/** Battery level, charging and temperature: what matters on a handheld. Refreshed with the clock. */
@Composable
private fun DeviceStatus(tick: Long) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val battery = remember(tick) {
        context.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
    } ?: return
    val level = battery.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1)
    val scale = battery.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100)
    val pct = if (level >= 0 && scale > 0) level * 100 / scale else return
    val status = battery.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1)
    val charging = status == android.os.BatteryManager.BATTERY_STATUS_CHARGING || status == android.os.BatteryManager.BATTERY_STATUS_FULL
    val tempC = battery.getIntExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE }?.let { it / 10f }
    Column(horizontalAlignment = Alignment.End) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (charging) Icons.Outlined.BatteryChargingFull else Icons.Outlined.BatteryStd, null,
                Modifier.size(20.dp), tint = if (pct <= 15 && !charging) Bramble.Danger else Bramble.TextDim,
            )
            Spacer(Modifier.width(4.dp))
            Text("$pct %", style = MaterialTheme.typography.titleMedium)
        }
        tempC?.let {
            Text(
                "%.0f °C".format(it),
                style = MaterialTheme.typography.bodySmall,
                // Warm devices throttle: flag it before the games slow down.
                color = if (it >= 42f) Bramble.Danger else Bramble.TextFaint,
            )
        }
    }
}

@Composable
private fun Hero(game: Game, platform: Platform?, meta: GameMeta, title: String, emu: Emulator?) {
    val a = LocalActions.current
    val color = platform?.color?.argb() ?: Bramble.Berry
    val img = rememberImage(meta.customCover ?: game.iconUri)
    Box(
        Modifier.padding(start = 8.dp).fillMaxWidth().height(190.dp).clip(MaterialTheme.shapes.large)
            .background(Brush.linearGradient(listOf(color.copy(alpha = 0.45f), Bramble.Surface))),
    ) {
        if (img != null) {
            Image(img, null, Modifier.fillMaxSize().blur(40.dp).alpha(0.45f), contentScale = ContentScale.Crop)
        }
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color.Transparent, Bramble.Bg.copy(alpha = 0.7f)))))
        Row(Modifier.fillMaxSize().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(game, platform, meta, title, Modifier.size(154.dp).clip(MaterialTheme.shapes.medium))
            Spacer(Modifier.width(20.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(if (meta.lastPlayed > 0) R.string.home_hero_last else R.string.home_hero_new),
                    style = MaterialTheme.typography.labelSmall, color = color,
                )
                Spacer(Modifier.height(4.dp))
                Text(title, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    platform?.let { Pill(it.shortName, color) }
                    if (meta.lastPlayed > 0) {
                        Text("${formatWhen(meta.lastPlayed)} · " + pluralStringResource(R.plurals.home_plays, meta.playCount, meta.playCount), style = MaterialTheme.typography.bodySmall, color = Bramble.TextDim)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FocusSurface({ a.play(game, null) }, shape = RoundedCornerShape(50), color = Bramble.Berry, glow = Color.White) {
                        Row(Modifier.padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.PlayArrow, null, tint = Color.White)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (emu != null) stringResource(R.string.home_play_with, emu.name) else stringResource(R.string.home_play),
                                style = MaterialTheme.typography.labelLarge, color = Color.White,
                            )
                        }
                    }
                    FocusSurface({ a.openGame(game) }, shape = RoundedCornerShape(50), color = Bramble.SurfaceHigher) {
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Info, null, tint = Bramble.TextDim, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.home_details), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GameRow(
    title: String,
    list: List<Game>,
    byId: Map<String, Platform>,
    meta: Map<String, GameMeta>,
    subtitle: String? = null,
    platformId: String? = null,
) {
    val a = LocalActions.current
    val size by a.repo.ui.coverSize.collectAsStateWithLifecycle()
    Column {
        SectionHeader(title, Modifier.padding(start = 8.dp), subtitle)
        Spacer(Modifier.height(10.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        ) {
            items(list, key = { it.id }) { g ->
                GameCard(g, byId[g.platformId], meta[g.id] ?: GameMeta(), a.repo.displayTitle(g), { a.openGame(g) }, width = size.dp.dp)
            }
            if (platformId != null) {
                item {
                    FocusSurface(
                        { a.libraryFilter.value = platformId; a.goTo(Tab.Library) },
                        Modifier.size(size.dp.dp), color = Bramble.SurfaceHigh,
                    ) {
                        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = Bramble.TextDim)
                            Spacer(Modifier.height(4.dp))
                            Text(stringResource(R.string.home_see_all), style = MaterialTheme.typography.labelLarge, color = Bramble.TextDim)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Welcome(platforms: List<Platform>) {
    val a = LocalActions.current
    Column(
        Modifier.padding(start = 8.dp).fillMaxWidth().clip(MaterialTheme.shapes.large)
            .background(Brush.linearGradient(listOf(Bramble.BerryDeep.copy(alpha = 0.55f), Bramble.Surface)))
            .padding(22.dp),
    ) {
        Text(stringResource(R.string.home_welcome_title), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.home_welcome_body),
            style = MaterialTheme.typography.bodyMedium, color = Bramble.TextDim,
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            platforms.take(4).forEach { p ->
                FocusSurface({ a.pickFolder(p.id) }, shape = RoundedCornerShape(14.dp), color = Bramble.SurfaceHigher, glow = p.color.argb()) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.CreateNewFolder, null, tint = p.color.argb(), modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(p.shortName, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun EmulatorStrip(emulators: List<Emulator>, appsVersion: Int) {
    val a = LocalActions.current
    val apps = a.repo.apps
    val updates by a.repo.updates.collectAsStateWithLifecycle()
    val downloads by a.repo.downloads.collectAsStateWithLifecycle()
    Column {
        SectionHeader(stringResource(R.string.home_your_emulators), Modifier.padding(start = 8.dp), stringResource(R.string.home_your_emulators_subtitle))
        Spacer(Modifier.height(10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)) {
            items(emulators, key = { it.id }) { emu ->
                val pkg = remember(emu, appsVersion) { apps.resolvePackage(emu) }
                val canDownload = pkg == null && (a.repo.canInstall(emu) || !emu.downloadUrl.isNullOrBlank())
                val update = updates[emu.id]
                val busy = downloads[emu.id]
                FocusSurface(
                    {
                        val r = when {
                            // Progress, updates and the installer live on the Emulators screen.
                            busy != null -> { a.goTo(Tab.Emulators); null }
                            pkg != null -> a.repo.openEmulator(emu)
                            canDownload && a.repo.canInstall(emu) -> { a.repo.install(emu); a.goTo(Tab.Emulators); null }
                            canDownload -> a.repo.openDownload(emu)
                            else -> { a.goTo(Tab.Emulators); null }
                        }
                        (r as? dev.bramble.frontend.launch.LaunchResult.Failed)?.let { a.message(it.message) }
                    },
                    Modifier.width(196.dp), glow = emu.color.argb(),
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        EmulatorIcon(emu, apps, pkg, size = 40.dp)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(emu.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                when {
                                    busy is dev.bramble.frontend.data.DownloadState.Downloading -> stringResource(R.string.home_emu_downloading)
                                    busy != null -> stringResource(R.string.home_emu_view_download)
                                    pkg != null && update != null -> stringResource(R.string.home_emu_new_version, update.tag.removePrefix("ironlemon-"))
                                    pkg != null -> stringResource(R.string.common_open)
                                    canDownload -> stringResource(R.string.common_download)
                                    else -> stringResource(R.string.home_emu_not_installed)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = when { pkg != null -> Bramble.Leaf; canDownload -> emu.color.argb(); else -> Bramble.TextFaint },
                            )
                        }
                    }
                }
            }
        }
    }
}
