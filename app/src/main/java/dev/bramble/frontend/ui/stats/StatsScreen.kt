// SPDX-FileCopyrightText: 2026 Bramble Project
// SPDX-License-Identifier: LicenseRef-PolyForm-Shield-1.0.0

package dev.bramble.frontend.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.bramble.frontend.R
import dev.bramble.frontend.data.Txt
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.bramble.frontend.data.Bucket
import dev.bramble.frontend.data.GameMeta
import dev.bramble.frontend.data.Session
import dev.bramble.frontend.data.Share
import dev.bramble.frontend.data.Stats
import dev.bramble.frontend.data.StatsPeriod
import dev.bramble.frontend.data.StatsSummary
import dev.bramble.frontend.ui.LocalActions
import dev.bramble.frontend.ui.components.Cover
import dev.bramble.frontend.ui.components.EmulatorIcon
import dev.bramble.frontend.ui.components.FocusSurface
import dev.bramble.frontend.ui.components.SystemDot
import dev.bramble.frontend.ui.components.argb
import dev.bramble.frontend.ui.emulators.ChoiceChip
import dev.bramble.frontend.ui.theme.Bramble
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatsScreen() {
    val a = LocalActions.current
    val repo = a.repo
    // Discs of one game count as one game.
    val sessions by repo.gameSessions.collectAsStateWithLifecycle()
    val appsVersion by repo.appsVersion.collectAsStateWithLifecycle()
    var period by rememberSaveable { mutableStateOf(StatsPeriod.Week) }
    val outsideByEmu by repo.outsideByEmulator.collectAsStateWithLifecycle()
    val allGames by repo.games.collectAsStateWithLifecycle()
    val outside = remember(outsideByEmu) { outsideByEmu.mapValues { it.value.values.sum() } }
    val summary = remember(sessions, period, outsideByEmu, allGames) {
        val s = Stats.summarize(sessions, period)
        // The emulators' own count has no dates: it only adds to the whole history.
        if (period != StatsPeriod.All || outsideByEmu.isEmpty()) s else {
            fun merge(base: List<Share>, extra: Map<String, Long>) = (base.map { it.id } + extra.keys).distinct().map { id ->
                val m = base.firstOrNull { it.id == id }
                Share(id, (m?.ms ?: 0L) + (extra[id] ?: 0L), m?.sessions ?: 0)
            }.sortedByDescending { it.ms }
            val platformOf = allGames.associate { it.id to it.platformId }
            val byEmu = mutableMapOf<String, Long>()
            val byPlatform = mutableMapOf<String, Long>()
            outsideByEmu.forEach { (game, perEmu) ->
                perEmu.forEach { (emu, ms) ->
                    byEmu.merge(emu, ms, Long::plus)
                    platformOf[game]?.let { byPlatform.merge(it, ms, Long::plus) }
                }
            }
            val byGame = merge(s.byGame, outside)
            val extra = outside.values.sum()
            s.copy(
                totalMs = s.totalMs + extra, byGame = byGame, games = byGame.size, outsideMs = extra,
                byEmulator = merge(s.byEmulator, byEmu), byPlatform = merge(s.byPlatform, byPlatform),
            )
        }
    }
    // Re-read on every return to Bramble (the user may have just granted it).
    val hasAccess = remember(appsVersion) { repo.playClock.hasUsageAccess() }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 8.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.stats_title), style = MaterialTheme.typography.headlineMedium)
                    Text(stringResource(R.string.stats_subtitle), style = MaterialTheme.typography.bodyMedium, color = Bramble.TextDim)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatsPeriod.entries.forEach { p -> ChoiceChip(p.label, p == period) { period = p } }
                }
            }
        }
        if (!hasAccess) item { UsageBanner() }
        if (sessions.isEmpty() && (period != StatsPeriod.All || outside.isEmpty())) {
            item { Empty() }
        } else {
            item { Tiles(summary) }
            item { ActivityCard(summary, period) }
            item {
                BoxWithConstraints {
                    if (maxWidth >= 640.dp) {
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            PlatformShares(summary, Modifier.weight(1f))
                            EmulatorShares(summary, Modifier.weight(1f))
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            PlatformShares(summary, Modifier.fillMaxWidth())
                            EmulatorShares(summary, Modifier.fillMaxWidth())
                        }
                    }
                }
            }
            item { TopGames(summary) }
            item { RecentSessions(sessions) }
        }
    }
}

// --- Pieces --------------------------------------------------------------------------------------

@Composable
private fun Card(title: String, modifier: Modifier = Modifier, subtitle: String? = null, content: @Composable () -> Unit) {
    Column(modifier.clip(MaterialTheme.shapes.medium).background(Bramble.Surface).padding(18.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Bramble.TextFaint) }
        Spacer(Modifier.height(14.dp))
        content()
    }
}

@Composable
private fun UsageBanner() {
    val repo = LocalActions.current.repo
    val context = androidx.compose.ui.platform.LocalContext.current
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(Bramble.BerryDeep.copy(alpha = 0.35f)).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Timer, null, tint = Bramble.Berry)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.stats_banner_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.stats_banner_body),
                style = MaterialTheme.typography.bodySmall, color = Bramble.TextDim,
            )
        }
        Spacer(Modifier.width(12.dp))
        FocusSurface(
            { runCatching { context.startActivity(repo.playClock.usageAccessIntent()) } },
            shape = RoundedCornerShape(50), color = Bramble.Berry,
        ) {
            Text(stringResource(R.string.stats_banner_action),Modifier.padding(horizontal = 16.dp, vertical = 9.dp), style = MaterialTheme.typography.labelLarge, color = Color.White)
        }
    }
}

@Composable
private fun Empty() {
    Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Outlined.Insights, null, Modifier.size(48.dp), tint = Bramble.TextFaint)
        Spacer(Modifier.height(10.dp))
        Text(stringResource(R.string.stats_empty_title), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(R.string.stats_empty_body),
            style = MaterialTheme.typography.bodyMedium, color = Bramble.TextDim, textAlign = TextAlign.Center,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
private fun Tiles(s: StatsSummary) {
    val tiles: @Composable (Modifier) -> Unit = { m ->
        Tile(
            stringResource(R.string.stats_tile_time), (if (s.approximate) "≈ " else "") + Stats.short(s.totalMs),
            if (s.outsideMs > 0) stringResource(R.string.stats_tile_time_emus) else Stats.duration(s.totalMs), m,
        )
        Tile(stringResource(R.string.stats_tile_sessions), "${s.sessions}", pluralStringResource(R.plurals.stats_tile_sessions_hint, s.sessions), m)
        Tile(stringResource(R.string.stats_tile_games), "${s.games}", stringResource(R.string.stats_tile_games_hint), m)
        Tile(stringResource(R.string.stats_tile_average), Stats.short(s.averageMs), stringResource(R.string.stats_tile_average_hint), m)
        Tile(stringResource(R.string.stats_tile_streak), "${s.streak}", pluralStringResource(R.plurals.stats_tile_streak_hint, s.streak), m)
    }
    BoxWithConstraints {
        // One row of five on a handheld; wrapping on a phone.
        if (maxWidth >= 640.dp) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { tiles(Modifier.weight(1f)) }
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { tiles(Modifier.widthIn(min = 150.dp)) }
        }
    }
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

/** Minutes per gridline step, so the axis reads in round numbers. */
private fun niceStepMs(max: Long): Long {
    val steps = longArrayOf(5, 10, 15, 30, 60, 120, 180, 240, 360, 480, 720).map { it * 60_000 }
    return steps.firstOrNull { it * 3 >= max } ?: steps.last()
}

@Composable
private fun ActivityCard(s: StatsSummary, period: StatsPeriod) {
    var selected by remember(s.buckets, period) { mutableStateOf<Int?>(null) }
    val sel = selected?.let { s.buckets.getOrNull(it) }
    Card(
        stringResource(R.string.stats_activity),
        Modifier.fillMaxWidth(),
        stringResource(if (period == StatsPeriod.All) R.string.stats_activity_weekly else R.string.stats_activity_daily),
    ) {
        // The readout: the selected bar, or the period's total.
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                // What the bars add up to: the emulators' own time has no dates, so it isn't here.
                Stats.duration(sel?.ms ?: s.buckets.sumOf { it.ms }),
                style = MaterialTheme.typography.headlineSmall,
            )
            Spacer(Modifier.width(10.dp))
            Text(
                sel?.longLabel ?: stringResource(if (period == StatsPeriod.All) R.string.stats_in_last_weeks else R.string.stats_in_total),
                style = MaterialTheme.typography.bodyMedium, color = Bramble.TextDim, modifier = Modifier.padding(bottom = 3.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        BarChart(s.buckets, selected, { selected = if (selected == it) null else it }, Modifier.fillMaxWidth().height(170.dp))
    }
}

@Composable
private fun BarChart(buckets: List<Bucket>, selected: Int?, onSelect: (Int) -> Unit, modifier: Modifier) {
    val max = buckets.maxOfOrNull { it.ms } ?: 0L
    val step = niceStepMs(max)
    val top = step * 3
    val labelEvery = when { buckets.size > 20 -> 5; else -> 1 }
    val measurer = rememberTextMeasurer()
    val axisStyle = MaterialTheme.typography.labelSmall.copy(color = Bramble.TextFaint)
    val axisWidth = 48.dp
    Row(modifier) {
        Column(Modifier.fillMaxSize()) {
            Canvas(
                Modifier.weight(1f).fillMaxWidth().pointerInput(buckets) {
                    detectTapGestures { pos ->
                        val left = axisWidth.toPx()
                        val slot = (size.width - left) / buckets.size
                        if (pos.x >= left) onSelect(((pos.x - left) / slot).toInt().coerceIn(0, buckets.lastIndex))
                    }
                },
            ) {
                // Y axis: three round gridlines, each labelled on its own line at the left.
                val left = axisWidth.toPx()
                val pad = 8.dp.toPx() // room for the top label
                val h = size.height
                val plotH = h - pad
                val grid = Color.White.copy(alpha = 0.07f)
                for (i in 0..3) {
                    val y = h - plotH * i / 3f
                    if (i > 0) drawLine(grid, Offset(left, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                    val label = measurer.measure(if (i == 0) "0" else Stats.short(step * i), axisStyle)
                    drawText(label, topLeft = Offset(0f, (y - label.size.height / 2f).coerceIn(0f, h - label.size.height)))
                }
                drawLine(Color.White.copy(alpha = 0.18f), Offset(left, h), Offset(size.width, h), 1.dp.toPx())
                translate(left = left) {
                val slot = (size.width - left) / buckets.size
                val gap = 2.dp.toPx() + slot * 0.18f
                val r = 4.dp.toPx()
                buckets.forEachIndexed { i, b ->
                    val x = i * slot + gap / 2
                    val w = (slot - gap).coerceAtLeast(2f)
                    if (b.ms <= 0) {
                        drawRect(Color.White.copy(alpha = 0.10f), Offset(x, h - 2.dp.toPx()), Size(w, 2.dp.toPx()))
                        return@forEachIndexed
                    }
                    val bh = (plotH * b.ms / top.toFloat()).coerceAtLeast(3.dp.toPx())
                    val color = when {
                        selected == null || selected == i -> Bramble.Berry
                        else -> Bramble.Berry.copy(alpha = 0.35f)
                    }
                    // Rounded at the data end only, square on the baseline.
                    val path = Path().apply {
                        addRoundRect(
                            androidx.compose.ui.geometry.RoundRect(
                                left = x, top = h - bh, right = x + w, bottom = h,
                                topLeftCornerRadius = CornerRadius(r), topRightCornerRadius = CornerRadius(r),
                                bottomLeftCornerRadius = CornerRadius.Zero, bottomRightCornerRadius = CornerRadius.Zero,
                            ),
                        )
                    }
                    drawPath(path, color)
                }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth().padding(start = axisWidth)) {
                buckets.forEachIndexed { i, b ->
                    Text(
                        if (i % labelEvery == 0 || i == buckets.lastIndex) b.label else "",
                        Modifier.weight(1f), textAlign = TextAlign.Center, maxLines = 1,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected == i) Bramble.Text else Bramble.TextFaint,
                    )
                }
            }
        }
    }
}

@Composable
private fun ShareRow(leading: @Composable () -> Unit, name: String, share: Share, total: Long, max: Long, barColor: Color) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            leading()
            Spacer(Modifier.width(10.dp))
            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(Stats.duration(share.ms), style = MaterialTheme.typography.bodyMedium, color = Bramble.Text)
            Spacer(Modifier.width(10.dp))
            Text(
                "${if (total > 0) (share.ms * 100 / total) else 0} %",
                Modifier.width(44.dp), textAlign = TextAlign.End,
                style = MaterialTheme.typography.bodySmall, color = Bramble.TextFaint,
            )
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.06f))) {
            Box(
                Modifier.fillMaxWidth(if (max > 0) (share.ms.toFloat() / max).coerceIn(0.02f, 1f) else 0f).height(6.dp)
                    .clip(RoundedCornerShape(3.dp)).background(barColor),
            )
        }
    }
}

@Composable
private fun PlatformShares(s: StatsSummary, modifier: Modifier) {
    val platforms by LocalActions.current.repo.platforms.collectAsStateWithLifecycle()
    val removed = stringResource(R.string.stats_removed_system)
    Card(stringResource(R.string.stats_by_system), modifier) {
        if (s.byPlatform.isEmpty()) Text(stringResource(R.string.stats_no_sessions_period), color = Bramble.TextDim)
        val max = s.byPlatform.maxOfOrNull { it.ms } ?: 0
        s.byPlatform.forEach { share ->
            val p = platforms.firstOrNull { it.id == share.id }
            val color = p?.color?.argb() ?: Bramble.TextFaint
            ShareRow({ SystemDot(color, size = 10.dp) }, p?.name ?: removed, share, s.totalMs, max, color)
        }
    }
}

@Composable
private fun EmulatorShares(s: StatsSummary, modifier: Modifier) {
    val repo = LocalActions.current.repo
    val emulators by repo.emulators.collectAsStateWithLifecycle()
    // Lemon and Iron Lemon share a hue family: the icon and the name carry identity, the bars one colour.
    val removed = stringResource(R.string.stats_removed_emulator)
    Card(stringResource(R.string.stats_by_emulator), modifier) {
        if (s.byEmulator.isEmpty()) Text(stringResource(R.string.stats_no_sessions_period), color = Bramble.TextDim)
        val max = s.byEmulator.maxOfOrNull { it.ms } ?: 0
        s.byEmulator.forEach { share ->
            val e = emulators.firstOrNull { it.id == share.id }
            ShareRow(
                { if (e != null) EmulatorIcon(e, repo.apps, remember(e) { repo.apps.resolvePackage(e) }, size = 24.dp) else SystemDot(Bramble.TextFaint) },
                e?.name ?: removed, share, s.totalMs, max, Bramble.Berry,
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun TopGames(s: StatsSummary) {
    val a = LocalActions.current
    val games by a.repo.games.collectAsStateWithLifecycle()
    val meta by a.repo.meta.collectAsStateWithLifecycle()
    val platforms by a.repo.platforms.collectAsStateWithLifecycle()
    Card(stringResource(R.string.stats_top_games), Modifier.fillMaxWidth(), stringResource(R.string.stats_in_this_period)) {
        if (s.byGame.isEmpty()) Text(stringResource(R.string.stats_no_sessions_period), color = Bramble.TextDim)
        s.byGame.take(8).forEachIndexed { i, share ->
            val g = games.firstOrNull { it.id == share.id } ?: return@forEachIndexed
            val p = platforms.firstOrNull { it.id == g.platformId }
            val m = meta[g.id] ?: GameMeta()
            FocusSurface({ a.openGame(g) }, Modifier.fillMaxWidth().padding(vertical = 3.dp), color = Color.Transparent, outline = false, focusScale = 1.01f) {
                Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", Modifier.width(26.dp), style = MaterialTheme.typography.titleMedium, color = Bramble.TextFaint)
                    Cover(g, p, m, a.repo.displayTitle(g), Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)), showTitle = false)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(a.repo.displayTitle(g), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${p?.shortName ?: ""} · " +
                                if (share.sessions == 0) stringResource(R.string.stats_counted_by_emulator)
                                else pluralStringResource(R.plurals.stats_sessions_in_bramble, share.sessions, share.sessions),
                            style = MaterialTheme.typography.bodySmall, color = Bramble.TextFaint,
                        )
                    }
                    Text(Stats.duration(share.ms), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun whenLabel(t: Long): String {
    val c = Calendar.getInstance().apply { timeInMillis = t }
    val today = Calendar.getInstance()
    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    fun same(a: Calendar, b: Calendar) = a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    val locale = Locale.getDefault()
    val time = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT, locale).format(Date(t))
    return when {
        same(c, today) -> Txt.get(R.string.stats_today, time)
        same(c, yesterday) -> Txt.get(R.string.stats_yesterday, time)
        else -> SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(locale, "dMMMjm"), locale).format(Date(t))
    }
}

@Composable
private fun RecentSessions(sessions: List<Session>) {
    val a = LocalActions.current
    val games by a.repo.games.collectAsStateWithLifecycle()
    val meta by a.repo.meta.collectAsStateWithLifecycle()
    val platforms by a.repo.platforms.collectAsStateWithLifecycle()
    val emulators by a.repo.emulators.collectAsStateWithLifecycle()
    val recent = remember(sessions) { sessions.sortedByDescending { it.start }.take(10) }
    val removedGame = stringResource(R.string.stats_removed_game)
    val approxNote = stringResource(R.string.stats_recent_approx)
    Card(stringResource(R.string.stats_recent), Modifier.fillMaxWidth(), if (recent.any { it.approximate }) approxNote else null) {
        recent.forEach { s ->
            val g = games.firstOrNull { it.id == s.gameId }
            val p = platforms.firstOrNull { it.id == s.platformId }
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (g != null) Cover(g, p, meta[g.id] ?: GameMeta(), a.repo.displayTitle(g), Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)), showTitle = false)
                else Box(Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)).background(Bramble.SurfaceHigher))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(g?.let { a.repo.displayTitle(it) } ?: removedGame, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        whenLabel(s.start) + (emulators.firstOrNull { it.id == s.emulatorId }?.let { " · ${it.name}" } ?: ""),
                        style = MaterialTheme.typography.bodySmall, color = Bramble.TextFaint,
                    )
                }
                Text((if (s.approximate) "≈ " else "") + Stats.duration(s.durationMs), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
