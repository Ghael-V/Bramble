// SPDX-FileCopyrightText: 2026 Bramble Project
// SPDX-License-Identifier: LicenseRef-PolyForm-Shield-1.0.0

@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package dev.bramble.frontend.ui.library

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import dev.bramble.frontend.data.GameStatus
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.bramble.frontend.R
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.bramble.frontend.data.GameMeta
import dev.bramble.frontend.ui.LocalActions
import dev.bramble.frontend.ui.Tab
import dev.bramble.frontend.ui.components.FocusSurface
import dev.bramble.frontend.ui.components.GameCard
import dev.bramble.frontend.ui.components.SystemDot
import dev.bramble.frontend.ui.components.argb
import dev.bramble.frontend.ui.theme.Bramble

private enum class Sort(@androidx.annotation.StringRes val labelRes: Int) {
    Name(R.string.lib_sort_name), Recent(R.string.lib_sort_recent), Time(R.string.lib_sort_time),
    Most(R.string.lib_sort_most), Added(R.string.lib_sort_added),
}

private const val FAVORITES = "__fav"
private const val STATUS = "status:"
private const val LIST = "list:"

@Composable
fun LibraryScreen() {
    val a = LocalActions.current
    val repo = a.repo
    // One card per game: the discs of a game are chosen in its detail.
    val games by repo.library.collectAsStateWithLifecycle()
    val meta by repo.meta.collectAsStateWithLifecycle()
    val playTime by repo.playTime.collectAsStateWithLifecycle()
    val platforms by repo.platforms.collectAsStateWithLifecycle()
    val lists by repo.lists.collectAsStateWithLifecycle()
    val byId = remember(platforms) { platforms.associateBy { it.id } }
    var filter by a.libraryFilter
    var query by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(Sort.Name) }
    var sortMenu by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<dev.bramble.frontend.data.GameList?>(null) }
    val gridSize by repo.ui.coverSize.collectAsStateWithLifecycle()
    val carousel by repo.ui.carousel.collectAsStateWithLifecycle()
    val noGamesMsg = stringResource(R.string.lib_no_games_filter)

    fun matches(g: dev.bramble.frontend.data.Game, f: String?): Boolean = when {
        f == null -> true
        f == FAVORITES -> meta[g.id]?.favorite == true
        f.startsWith(STATUS) -> meta[g.id]?.status?.name == f.removePrefix(STATUS)
        f.startsWith(LIST) -> lists.firstOrNull { it.id == f.removePrefix(LIST) }?.gameIds?.contains(g.id) == true
        else -> g.platformId == f
    }

    val shown = remember(games, meta, playTime, lists, filter, query, sort) {
        games.asSequence()
            .filter { matches(it, filter) }
            .filter { query.isBlank() || repo.displayTitle(it).contains(query.trim(), ignoreCase = true) || (it.titleId?.contains(query.trim(), true) == true) }
            .toList()
            .let { list ->
                when (sort) {
                    Sort.Name -> list.sortedBy { repo.displayTitle(it).lowercase() }
                    Sort.Recent -> list.sortedByDescending { meta[it.id]?.lastPlayed ?: 0 }
                    Sort.Time -> list.sortedByDescending { playTime[it.id] ?: 0L }
                    Sort.Most -> list.sortedByDescending { meta[it.id]?.playCount ?: 0 }
                    Sort.Added -> list.sortedByDescending { it.addedAt }
                }
            }
    }

    Column(Modifier.fillMaxSize().padding(start = 8.dp, end = 20.dp, top = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.tab_library), style = MaterialTheme.typography.headlineMedium)
                Text(pluralStringResource(R.plurals.lib_count, games.size, shown.size, games.size), style = MaterialTheme.typography.bodyMedium, color = Bramble.TextDim)
            }
            OutlinedTextField(
                query, { query = it },
                Modifier.width(260.dp),
                placeholder = { Text(stringResource(R.string.lib_search)) },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                trailingIcon = { if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(Icons.Outlined.Close, stringResource(R.string.lib_clear)) } },
                singleLine = true,
                shape = RoundedCornerShape(50),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = Bramble.Surface, focusedContainerColor = Bramble.SurfaceHigh,
                    unfocusedBorderColor = Color.Transparent,
                ),
            )
            Spacer(Modifier.width(8.dp))
            // "What should I play?": a random one from what the filter shows.
            FocusSurface(
                { repo.randomGame(shown)?.let { a.openGame(it) } ?: a.message(noGamesMsg) },
                Modifier.size(52.dp), shape = RoundedCornerShape(50),
            ) {
                Icon(Icons.Outlined.Casino, stringResource(R.string.home_random), Modifier.align(Alignment.Center), tint = Bramble.TextDim)
            }
            Spacer(Modifier.width(8.dp))
            Box {
                FocusSurface({ sortMenu = true }, Modifier.size(52.dp), shape = RoundedCornerShape(50)) {
                    Icon(Icons.AutoMirrored.Outlined.Sort, stringResource(R.string.lib_sort), Modifier.align(Alignment.Center), tint = Bramble.TextDim)
                }
                DropdownMenu(sortMenu, { sortMenu = false }) {
                    Sort.entries.forEach { s ->
                        DropdownMenuItem(
                            { Text(stringResource(s.labelRes), color = if (s == sort) Bramble.Berry else Bramble.Text) },
                            { sort = s; sortMenu = false },
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 4.dp, horizontal = 2.dp)) {
            item { Chip(stringResource(R.string.common_all), games.size, filter == null, Bramble.Berry) { filter = null } }
            item {
                Chip(stringResource(R.string.home_favorites), games.count { meta[it.id]?.favorite == true }, filter == FAVORITES, Bramble.Berry, icon = true) { filter = FAVORITES }
            }
            platforms.forEach { p ->
                item(p.id) { Chip(p.shortName, games.count { it.platformId == p.id }, filter == p.id, p.color.argb()) { filter = p.id } }
            }
            GameStatus.entries.forEach { s ->
                val key = STATUS + s.name
                val n = games.count { matches(it, key) }
                if (n > 0 || filter == key) item(key) { Chip(stringResource(s.labelRes), n, filter == key, Bramble.Leaf) { filter = key } }
            }
            lists.forEach { l ->
                val key = LIST + l.id
                item(key) { Chip(l.name, games.count { matches(it, key) }, filter == key, Bramble.TextDim) { filter = key } }
            }
            // The selected collection can be renamed or deleted.
            lists.firstOrNull { filter == LIST + it.id }?.let { l ->
                item("edit") {
                    FocusSurface({ editing = l }, shape = RoundedCornerShape(50), color = Bramble.Surface) {
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Edit, null, Modifier.size(15.dp), tint = Bramble.TextDim)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.lib_edit_collection), style = MaterialTheme.typography.labelLarge, color = Bramble.TextDim)
                        }
                    }
                }
            }
        }
        editing?.let { l ->
            var name by remember(l.id) { mutableStateOf(l.name) }
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { editing = null },
                title = { Text(stringResource(R.string.lib_edit_collection)) },
                text = { OutlinedTextField(name, { name = it }, singleLine = true) },
                confirmButton = {
                    androidx.compose.material3.TextButton({ repo.renameList(l.id, name); editing = null }, enabled = name.isNotBlank()) { Text(stringResource(R.string.common_save)) }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton({ repo.deleteList(l.id); filter = null; editing = null }) {
                        Text(stringResource(R.string.common_delete), color = Bramble.Danger)
                    }
                },
            )
        }
        Spacer(Modifier.height(8.dp))

        if (shown.isEmpty()) {
            Empty(hasGames = games.isNotEmpty())
        } else if (carousel) {
            Carousel(shown, byId, meta, playTime)
        } else {
            LazyVerticalGrid(
                GridCells.Adaptive(gridSize.dp.dp),
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp, start = 2.dp, end = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(shown, key = { it.id }) { g ->
                    GameCard(g, byId[g.platformId], meta[g.id] ?: GameMeta(), repo.displayTitle(g), { a.openGame(g) }, width = null)
                }
            }
        }
    }
}

/** Big covers in a row; the focused one shows its name, time and Play below. */
@Composable
private fun Carousel(
    shown: List<dev.bramble.frontend.data.Game>,
    byId: Map<String, dev.bramble.frontend.data.Platform>,
    meta: Map<String, GameMeta>,
    playTime: Map<String, Long>,
) {
    val a = LocalActions.current
    val repo = a.repo
    var selected by rememberSaveable { mutableStateOf(0) }
    val index = selected.coerceIn(0, (shown.size - 1).coerceAtLeast(0))
    val state = androidx.compose.foundation.lazy.rememberLazyListState()
    androidx.compose.runtime.LaunchedEffect(index) { state.animateScrollToItem((index - 1).coerceAtLeast(0)) }
    val game = shown.getOrNull(index) ?: return
    val platform = byId[game.platformId]
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
    // Covers as big as the height allows, leaving room for the name and Play below.
    val big = (maxHeight - 120.dp).coerceIn(120.dp, 240.dp)
    val small = big * 0.82f
    Column(Modifier.fillMaxSize()) {
        LazyRow(
            state = state,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 14.dp),
        ) {
            items(shown.size, key = { shown[it].id }) { i ->
                val g = shown[i]
                val focused = i == index
                FocusSurface(
                    { if (focused) a.openGame(g) else selected = i },
                    Modifier.size(if (focused) big else small)
                        .onFocusChanged { if (it.isFocused) selected = i },
                    shape = MaterialTheme.shapes.large,
                    glow = byId[g.platformId]?.color?.argb() ?: Bramble.Berry,
                ) {
                    dev.bramble.frontend.ui.components.Cover(
                        g, byId[g.platformId], meta[g.id] ?: GameMeta(), repo.displayTitle(g), Modifier.fillMaxSize(),
                    )
                }
            }
        }
        Row(Modifier.padding(start = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(repo.displayTitle(game), style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(
                        platform?.name,
                        game.tag,
                        playTime[game.id]?.takeIf { it > 0 }?.let { stringResource(R.string.lib_time_played, dev.bramble.frontend.data.Stats.duration(it)) },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium, color = Bramble.TextDim,
                )
            }
            FocusSurface({ a.play(game, null) }, shape = RoundedCornerShape(50), color = Bramble.Berry, glow = Color.White) {
                Text(stringResource(R.string.home_play), Modifier.padding(horizontal = 24.dp, vertical = 11.dp), style = MaterialTheme.typography.labelLarge, color = Color.White)
            }
            Spacer(Modifier.width(10.dp))
            FocusSurface({ a.openGame(game) }, shape = RoundedCornerShape(50), color = Bramble.SurfaceHigher) {
                Text(stringResource(R.string.home_details), Modifier.padding(horizontal = 18.dp, vertical = 11.dp), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
    }
}

@Composable
private fun Chip(label: String, count: Int, selected: Boolean, color: Color, icon: Boolean = false, onClick: () -> Unit) {
    FocusSurface(
        onClick, shape = RoundedCornerShape(50),
        color = if (selected) color.copy(alpha = 0.22f) else Bramble.Surface, glow = color, focusScale = 1.04f,
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon) Icon(Icons.Outlined.FavoriteBorder, null, Modifier.size(14.dp), tint = color) else SystemDot(color)
            Spacer(Modifier.width(7.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) Bramble.Text else Bramble.TextDim)
            Spacer(Modifier.width(6.dp))
            Text("$count", style = MaterialTheme.typography.labelMedium, color = Bramble.TextFaint)
        }
    }
}

@Composable
private fun Empty(hasGames: Boolean) {
    val a = LocalActions.current
    Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Outlined.SportsEsports, null, Modifier.size(48.dp), tint = Bramble.TextFaint)
        Spacer(Modifier.height(10.dp))
        Text(stringResource(if (hasGames) R.string.lib_empty_no_match else R.string.lib_empty_no_games), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(if (hasGames) R.string.lib_empty_try_other else R.string.lib_empty_add_folders),
            style = MaterialTheme.typography.bodyMedium, color = Bramble.TextDim,
        )
        if (!hasGames) {
            Spacer(Modifier.height(14.dp))
            FocusSurface({ a.goTo(Tab.Systems) }, shape = RoundedCornerShape(50), color = Bramble.Berry) {
                Text(stringResource(R.string.lib_go_systems), Modifier.padding(horizontal = 20.dp, vertical = 10.dp), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
