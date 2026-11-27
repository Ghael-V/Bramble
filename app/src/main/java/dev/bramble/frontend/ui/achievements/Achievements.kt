// SPDX-FileCopyrightText: 2026 Bramble Project
// SPDX-License-Identifier: LicenseRef-PolyForm-Shield-1.0.0

package dev.bramble.frontend.ui.achievements

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.bramble.frontend.data.Achievement
import dev.bramble.frontend.data.EmuGameStats
import dev.bramble.frontend.data.Game
import dev.bramble.frontend.R
import dev.bramble.frontend.data.GameMeta
import dev.bramble.frontend.data.Txt
import dev.bramble.frontend.ui.LocalActions
import dev.bramble.frontend.ui.components.Cover
import dev.bramble.frontend.ui.components.FocusSurface
import dev.bramble.frontend.ui.components.argb
import dev.bramble.frontend.ui.components.formatWhen
import dev.bramble.frontend.ui.components.rememberImage
import dev.bramble.frontend.ui.emulators.ChoiceChip
import dev.bramble.frontend.ui.theme.Bramble
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// --- Words and colours ---------------------------------------------------------------------------

val TrophyIcon get() = Icons.Outlined.EmojiEvents

/** PlayStation calls them trophies; everything else, achievements. */
fun isTrophies(platformId: String) = platformId == "ps5"

fun achievementsWord(platformId: String) =
    Txt.get(if (isTrophies(platformId)) R.string.ach_word_trophies else R.string.ach_word_achievements)

enum class Grade(val key: String, private val labelRes: Int, val color: Color) {
    Platinum("platinum", R.string.ach_grade_platinum, Color(0xFFBFD4F2)),
    Gold("gold", R.string.ach_grade_gold, Color(0xFFE6B84A)),
    Silver("silver", R.string.ach_grade_silver, Color(0xFFB4BCC6)),
    Bronze("bronze", R.string.ach_grade_bronze, Color(0xFFC9844F)),
    ;

    val label: String get() = Txt.get(labelRes)

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key }
    }
}

/** Unlocked first (newest first), then the rest in the emulator's order. */
fun List<Achievement>.ordered() = filter { it.unlocked }.sortedByDescending { it.unlockedAt ?: 0 } + filterNot { it.unlocked }

private fun Achievement.shownName(platformId: String) =
    if (hidden && !unlocked) Txt.get(if (isTrophies(platformId)) R.string.ach_hidden_trophy else R.string.ach_hidden_achievement) else name.ifBlank { id }

private fun Achievement.shownDescription() =
    if (hidden && !unlocked) Txt.get(R.string.ach_hidden_description) else description

// --- Pieces ---------------------------------------------------------------------------------------

@Composable
fun ProgressBar(fraction: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 6.dp) {
    Box(modifier.height(height).clip(RoundedCornerShape(50)).background(Bramble.Outline)) {
        if (fraction > 0f) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).clip(RoundedCornerShape(50)).background(color))
        }
    }
}

@Composable
fun AchievementIcon(a: Achievement, size: Dp = 48.dp) {
    val img = rememberImage(a.iconUri, 192)
    val grade = Grade.of(a.grade)
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size / 5)).background(Bramble.SurfaceHigh),
        contentAlignment = Alignment.Center,
    ) {
        if (img != null) {
            // Locked ones in grey, so the list reads at a glance.
            Image(
                img, null, Modifier.fillMaxSize().alpha(if (a.unlocked) 1f else 0.45f), contentScale = ContentScale.Crop,
                colorFilter = if (a.unlocked) null else ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }),
            )
        } else {
            Icon(
                if (a.unlocked) Icons.Outlined.EmojiEvents else Icons.Outlined.Lock, null, Modifier.size(size * 0.45f),
                tint = if (a.unlocked) grade?.color ?: Bramble.Berry else Bramble.TextFaint,
            )
        }
    }
}

@Composable
fun AchievementRow(a: Achievement, platformId: String, modifier: Modifier = Modifier) {
    val grade = Grade.of(a.grade)
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        AchievementIcon(a)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                a.shownName(platformId), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (a.unlocked) Bramble.Text else Bramble.TextDim,
            )
            a.shownDescription()?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = Bramble.TextFaint, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            when {
                grade != null -> GradeLabel(grade)
                a.points != null -> Text("${a.points} G", style = MaterialTheme.typography.labelLarge, color = Bramble.TextDim)
            }
            Text(
                when {
                    !a.unlocked -> stringResource(R.string.ach_locked_one)
                    a.unlockedAt != null -> formatWhen(a.unlockedAt)
                    else -> stringResource(R.string.ach_unlocked_one)
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (a.unlocked) Bramble.Leaf else Bramble.TextFaint,
            )
        }
    }
}

@Composable
private fun GradeLabel(grade: Grade) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(grade.color))
        Spacer(Modifier.width(5.dp))
        Text(grade.label, style = MaterialTheme.typography.labelMedium, color = Bramble.TextDim)
    }
}

/** "12 / 50 · 24 %" */
fun progressText(unlocked: Int, total: Int) =
    Txt.get(R.string.ach_progress, unlocked, total, if (total > 0) unlocked * 100 / total else 0)

// --- One game ------------------------------------------------------------------------------------

private enum class Show(val labelRes: Int) { All(R.string.common_all), Unlocked(R.string.ach_unlocked), Locked(R.string.ach_locked) }

/** Every achievement of one game, full screen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GameAchievementsDialog(game: Game, stats: EmuGameStats, onDismiss: () -> Unit) {
    val repo = LocalActions.current.repo
    val platforms by repo.platforms.collectAsStateWithLifecycle()
    val metaMap by repo.meta.collectAsStateWithLifecycle()
    val platform = platforms.firstOrNull { it.id == game.platformId }
    val meta = metaMap[game.id] ?: GameMeta()
    val title = meta.customTitle ?: game.title
    val color = platform?.color?.argb() ?: Bramble.Berry
    val list by produceState<List<Achievement>?>(null, stats.key) {
        value = withContext(Dispatchers.IO) { repo.achievements(stats.key) }
    }
    var show by rememberSaveable { mutableStateOf(Show.All) }
    val closeFocus = remember { FocusRequester() }

    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Bramble.Bg).windowInsetsPadding(WindowInsets.safeDrawing).padding(24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Cover(game, platform, meta, title, Modifier.size(64.dp).clip(MaterialTheme.shapes.medium), showTitle = false)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("${achievementsWord(game.platformId)} · $title", style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val all = list
                    val unlocked = all?.count { it.unlocked } ?: (stats.achievementsUnlocked ?: 0)
                    val total = all?.size?.takeIf { it > 0 } ?: (stats.achievementsTotal ?: 0)
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ProgressBar(if (total > 0) unlocked / total.toFloat() else 0f, color, Modifier.width(220.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(progressText(unlocked, total), style = MaterialTheme.typography.bodyMedium, color = Bramble.TextDim)
                    }
                }
                FocusSurface(onDismiss, Modifier.size(44.dp).focusRequester(closeFocus), shape = RoundedCornerShape(50), color = Bramble.SurfaceHigh) {
                    Icon(Icons.Outlined.Close, stringResource(R.string.common_close), Modifier.align(Alignment.Center), tint = Bramble.TextDim)
                }
            }
            Spacer(Modifier.height(14.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Show.entries.forEach { s -> ChoiceChip(stringResource(s.labelRes), s == show, color) { show = s } }
                list?.let { all ->
                    // Grades won, for PlayStation.
                    Grade.entries.forEach { g ->
                        val won = all.count { it.unlocked && it.grade == g.key }
                        val of = all.count { it.grade == g.key }
                        if (of > 0) {
                            Row(Modifier.padding(start = 6.dp).height(36.dp), verticalAlignment = Alignment.CenterVertically) {
                                GradeLabel(g)
                                Text(" $won/$of", style = MaterialTheme.typography.labelMedium, color = Bramble.TextFaint)
                            }
                        }
                    }
                    val pts = all.filter { it.points != null }
                    if (pts.isNotEmpty()) {
                        Text(
                            "${pts.filter { it.unlocked }.sumOf { it.points ?: 0 }} / ${pts.sumOf { it.points ?: 0 }} G",
                            Modifier.padding(start = 6.dp, top = 8.dp), style = MaterialTheme.typography.labelLarge, color = Bramble.TextDim,
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            val all = list
            when {
                all == null -> Text(stringResource(R.string.ach_asking_emulator), color = Bramble.TextDim)
                all.isEmpty() -> Text(stringResource(R.string.ach_no_list), color = Bramble.TextDim)
                else -> {
                    val shown = all.ordered().filter {
                        when (show) { Show.All -> true; Show.Unlocked -> it.unlocked; Show.Locked -> !it.unlocked }
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                        items(shown, key = { it.id }) { a ->
                            // Focusable rows, so the D-pad scrolls the list.
                            FocusSurface({}, Modifier.fillMaxWidth(), color = Bramble.Surface, focusScale = 1.01f) {
                                AchievementRow(a, game.platformId, Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
                            }
                        }
                    }
                }
            }
        }
        LaunchedEffect(Unit) { runCatching { closeFocus.requestFocus() } }
    }
}

// --- The achievements screen ---------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AchievementsScreen() {
    val a = LocalActions.current
    val repo = a.repo
    val library by repo.library.collectAsStateWithLifecycle()
    val emuStats by repo.emuStats.collectAsStateWithLifecycle()
    val platforms by repo.platforms.collectAsStateWithLifecycle()
    val metaMap by repo.meta.collectAsStateWithLifecycle()
    val games = remember(library, emuStats) { repo.achievementGames(library) }
    // The full lists, for the newest unlocks and the grades.
    val lists by produceState<Map<String, List<Achievement>>?>(null, emuStats) { value = repo.achievementLibrary() }
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf<Pair<Game, EmuGameStats>?>(null) }

    val shownGames = games.filter { filter == null || it.first.platformId == filter }
    val unlocked = shownGames.sumOf { (g, s) -> lists?.get(g.id)?.count { it.unlocked } ?: (s.achievementsUnlocked ?: 0) }
    val total = shownGames.sumOf { (g, s) -> lists?.get(g.id)?.size?.takeIf { it > 0 } ?: (s.achievementsTotal ?: 0) }
    val all = shownGames.flatMap { (g, _) -> lists?.get(g.id).orEmpty().map { g to it } }
    fun progress(g: Game, s: EmuGameStats): Pair<Int, Int> {
        val l = lists?.get(g.id)
        return (l?.count { it.unlocked } ?: (s.achievementsUnlocked ?: 0)) to (l?.size?.takeIf { it > 0 } ?: (s.achievementsTotal ?: 0))
    }
    val lastUnlock = shownGames.associate { (g, _) -> g.id to (lists?.get(g.id)?.maxOfOrNull { it.unlockedAt ?: 0 } ?: 0L) }
    val sorted = shownGames.sortedWith(
        compareByDescending<Pair<Game, EmuGameStats>> { lastUnlock[it.first.id] ?: 0 }
            .thenByDescending { (g, s) -> progress(g, s).let { (u, t) -> if (t > 0) u / t.toFloat() else 0f } },
    )

    LazyVerticalGrid(
        GridCells.Adaptive(330.dp),
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 8.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.tab_achievements), style = MaterialTheme.typography.headlineMedium)
                    Text(stringResource(R.string.ach_subtitle), style = MaterialTheme.typography.bodyMedium, color = Bramble.TextDim)
                }
                val systems = games.map { it.first.platformId }.distinct()
                if (systems.size > 1) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChoiceChip(stringResource(R.string.common_all), filter == null) { filter = null }
                        systems.forEach { id ->
                            val p = platforms.firstOrNull { it.id == id }
                            ChoiceChip(p?.shortName ?: id, filter == id, p?.color?.argb() ?: Bramble.Berry) { filter = id }
                        }
                    }
                }
            }
        }

        if (games.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { Empty() }
            return@LazyVerticalGrid
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            val complete = shownGames.count { (g, s) -> progress(g, s).let { (u, t) -> t > 0 && u >= t } }
            val platinum = all.count { it.second.unlocked && it.second.grade == Grade.Platinum.key }
            val anyTrophies = all.any { it.second.grade != null }
            val points = all.filter { it.second.unlocked }.sumOf { it.second.points ?: 0 }
            val anyPoints = all.any { it.second.points != null }
            BoxWithConstraints {
                val tiles: @Composable (Modifier) -> Unit = { m ->
                    Tile(stringResource(R.string.ach_unlocked), "$unlocked", stringResource(R.string.ach_tile_unlocked_hint, total, if (total > 0) unlocked * 100 / total else 0), m)
                    Tile(stringResource(R.string.ach_tile_games), "${shownGames.size}", stringResource(R.string.ach_tile_games_hint), m)
                    Tile(stringResource(R.string.ach_tile_completed), "$complete", stringResource(R.string.ach_tile_completed_hint), m)
                    if (anyTrophies) Tile(stringResource(R.string.ach_tile_platinums), "$platinum", pluralStringResource(R.plurals.ach_trophy_hint, platinum), m)
                    if (anyPoints) Tile("Gamerscore", "$points", stringResource(R.string.ach_tile_points_hint), m)
                }
                if (maxWidth >= 640.dp) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { tiles(Modifier.weight(1f)) }
                else FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { tiles(Modifier.widthIn(min = 150.dp)) }
            }
        }

        val recent = all.filter { it.second.unlocked && it.second.unlockedAt != null }.sortedByDescending { it.second.unlockedAt }.take(12)
        if (recent.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Text(stringResource(R.string.ach_recent), style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(recent, key = { (g, x) -> g.id + "/" + x.id }) { (g, x) ->
                            val s = games.firstOrNull { it.first.id == g.id }?.second
                            FocusSurface({ if (s != null) open = g to s }, Modifier.width(250.dp)) {
                                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    AchievementIcon(x, 52.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(x.shownName(g.platformId), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(metaMap[g.id]?.customTitle ?: g.title, style = MaterialTheme.typography.bodySmall, color = Bramble.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(formatWhen(x.unlockedAt ?: 0), style = MaterialTheme.typography.bodySmall, color = Bramble.TextFaint)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) { Text(stringResource(R.string.ach_by_game), style = MaterialTheme.typography.titleLarge) }
        items(sorted, key = { it.first.id }) { (g, s) ->
            val p = platforms.firstOrNull { it.id == g.platformId }
            val meta = metaMap[g.id] ?: GameMeta()
            val title = meta.customTitle ?: g.title
            val color = p?.color?.argb() ?: Bramble.Berry
            val (u, t) = progress(g, s)
            FocusSurface({ open = g to s }, Modifier.fillMaxWidth(), glow = color) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Cover(g, p, meta, title, Modifier.size(64.dp).clip(MaterialTheme.shapes.small), showTitle = false)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${p?.shortName ?: ""} · ${achievementsWord(g.platformId)}", style = MaterialTheme.typography.bodySmall, color = Bramble.TextFaint)
                        Spacer(Modifier.height(6.dp))
                        ProgressBar(if (t > 0) u / t.toFloat() else 0f, color, Modifier.fillMaxWidth())
                        Spacer(Modifier.height(4.dp))
                        Text(progressText(u, t), style = MaterialTheme.typography.bodySmall, color = Bramble.TextDim)
                    }
                }
            }
        }
    }

    open?.let { (g, s) -> GameAchievementsDialog(g, s, onDismiss = { open = null }) }
}

@Composable
private fun Tile(label: String, value: String, hint: String, modifier: Modifier) {
    Column(modifier.clip(MaterialTheme.shapes.medium).background(Bramble.Surface).padding(horizontal = 18.dp, vertical = 14.dp)) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = Bramble.TextFaint)
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.headlineMedium)
        Text(hint, style = MaterialTheme.typography.bodySmall, color = Bramble.TextDim)
    }
}

@Composable
private fun Empty() {
    Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Outlined.EmojiEvents, null, Modifier.size(48.dp), tint = Bramble.TextFaint)
        Spacer(Modifier.height(10.dp))
        Text(stringResource(R.string.ach_empty_title), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(R.string.ach_empty_body),
            Modifier.widthIn(max = 520.dp),
            style = MaterialTheme.typography.bodyMedium, color = Bramble.TextDim, textAlign = TextAlign.Center,
        )
    }
}
