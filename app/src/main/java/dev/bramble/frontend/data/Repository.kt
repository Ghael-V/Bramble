// SPDX-FileCopyrightText: 2026 Bramble Project
// SPDX-License-Identifier: LicenseRef-PolyForm-Shield-1.0.0

package dev.bramble.frontend.data

import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import dev.bramble.frontend.R
import dev.bramble.frontend.launch.Apps
import dev.bramble.frontend.launch.LaunchResult
import dev.bramble.frontend.launch.Launcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class ScanState(val running: Boolean = false, val platform: String? = null, val folder: String? = null)

/** Single source of truth for platforms, emulators and games. */
class Repository(private val context: Context) {
    private val store = Store(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** One writer at a time, so two saves never race on the same temp file. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    val apps = Apps(context)
    val ui = UiPrefs(context)
    private val launcher = Launcher(context, apps)

    private val _platforms = MutableStateFlow<List<Platform>>(emptyList())
    private val _emulators = MutableStateFlow<List<Emulator>>(emptyList())
    private val _games = MutableStateFlow<List<Game>>(emptyList())
    private val _meta = MutableStateFlow<Map<String, GameMeta>>(emptyMap())
    /** Names and icons the emulators published for each game (by game id). */
    private val _titles = MutableStateFlow<Map<String, TitleInfo>>(emptyMap())
    private val _scan = MutableStateFlow(ScanState())
    /** Bumped when apps are installed or removed, so the UI re-reads install state. */
    private val _appsVersion = MutableStateFlow(0)

    val platforms: StateFlow<List<Platform>> = _platforms.asStateFlow()
    val emulators: StateFlow<List<Emulator>> = _emulators.asStateFlow()

    /**
     * The games as the UI shows them: what the scan found, with the emulator's name and icon on top
     * when it published them. The raw scan stays in [_games], so a rescan never loses them.
     */
    val games: StateFlow<List<Game>> = combine(_games, _titles) { list, titles ->
        groupDiscs(list.map { g -> titles[g.id]?.let { withTitle(g, it) } ?: g }, titles)
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** What the library shows: one card per game, so the discs of a game appear once. */
    val library: StateFlow<List<Game>> = games
        .map { list -> list.filter { it.groupHead } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** All discs of [game]'s group, in order (just the game when it has one disc). */
    fun discsOf(game: Game): List<Game> =
        game.groupId?.let { id -> games.value.filter { it.groupId == id }.sortedBy { it.disc } } ?: listOf(game)

    /** The card a game shows under: the first disc of its group. */
    fun headOf(game: Game): Game = discsOf(game).firstOrNull { it.groupHead } ?: game

    fun headId(gameId: String): String = games.value.firstOrNull { it.id == gameId }?.let { headOf(it).id } ?: gameId

    /**
     * Discs of one game: the Title ID and disc number the emulator published, or "disc1",
     * "Disco 2", "(CD1)" in the file name. Only groups of two or more become one card.
     */
    private fun groupDiscs(list: List<Game>, titles: Map<String, TitleInfo>): List<Game> {
        data class Key(val platform: String, val base: String)
        val keyed = list.map { g ->
            val t = titles[g.id]
            val stem = g.fileName.substringBeforeLast('.')
            val match = discToken.find(stem)
            val disc = t?.takeIf { it.discCount > 1 }?.disc ?: match?.groupValues?.get(2)?.toIntOrNull()
            val base = when {
                t != null && t.discCount > 1 && t.titleId != null -> "id:${t.titleId}"
                match != null -> "name:" + stem.removeRange(match.range).lowercase().replace(Regex("[^a-z0-9]"), "")
                else -> null
            }
            Triple(g, disc, base?.let { Key(g.platformId, it) })
        }
        val groups = keyed.filter { it.second != null && it.third != null }.groupBy { it.third!! }.filterValues { it.size > 1 }
        if (groups.isEmpty()) return list
        val info = mutableMapOf<String, Game>()
        groups.forEach { (key, members) ->
            val sorted = members.sortedBy { it.second }
            val gid = "${key.platform}|${key.base}"
            sorted.forEachIndexed { i, (g, disc, _) ->
                info[g.id] = g.copy(
                    groupId = gid,
                    disc = disc ?: (i + 1),
                    groupHead = i == 0,
                    // The card says how many discs; each disc says which one it is.
                    tag = if (i == 0) Txt.get(R.string.tag_discs, sorted.size) else Txt.get(R.string.tag_disc, disc ?: (i + 1)),
                    title = cleanDiscTitle(g.title),
                )
            }
        }
        return list.map { info[it.id] ?: it }
    }

    private fun cleanDiscTitle(t: String) = discToken.replace(t, "").trim().ifEmpty { t }
    val meta: StateFlow<Map<String, GameMeta>> = _meta.asStateFlow()
    val scan: StateFlow<ScanState> = _scan.asStateFlow()
    val appsVersion: StateFlow<Int> = _appsVersion.asStateFlow()

    init {
        // Saved platforms keep the user's folders and edits.
        _platforms.value = mergePresets(store.loadPlatforms(), Presets.platforms) { saved, _ -> saved.copy(builtIn = true) }
        _emulators.value = mergePresets(store.loadEmulators(), Presets.emulators) { saved, preset ->
            if (saved.revision < preset.revision) {
                // The emulator changed how it takes games: drop the old intent, keep the user's choices.
                return@mergePresets preset.copy(
                    packageName = saved.packageName, platformIds = saved.platformIds, color = saved.color,
                    description = saved.description.takeUnless { it in Presets.legacyDescriptions } ?: "",
                )
            }
            // New builds of an emulator can add package names; keep the list current.
            saved.copy(
                builtIn = true,
                description = saved.description.takeUnless { it in Presets.legacyDescriptions } ?: "",
                downloadUrl = saved.downloadUrl ?: preset.downloadUrl,
                packageCandidates = (preset.packageCandidates + saved.packageCandidates).distinct(),
                variantLaunch = preset.variantLaunch + saved.variantLaunch.filterKeys { it !in preset.variantLaunch },
            )
        }
        _games.value = store.loadGames()
        _meta.value = store.loadMeta()
        _titles.value = store.loadTitles()
    }

    private fun <T> mergePresets(saved: List<T>, presets: List<T>, merge: (T, T) -> T): List<T> where T : Any {
        fun idOf(x: T) = when (x) { is Platform -> x.id; is Emulator -> x.id; else -> error("") }
        val byId = saved.associateBy { idOf(it) }
        val merged = presets.map { p -> byId[idOf(p)]?.let { merge(it, p) } ?: p }
        val custom = saved.filter { s -> presets.none { idOf(it) == idOf(s) } }
        return merged + custom
    }

    fun notifyAppsChanged() {
        _appsVersion.update { it + 1 }
        // Back from a game or an install: the emulator may know new names or icons.
        refreshTitles()
        resumeInstalls()
        checkUpdates()
        // Back in Bramble: the game the user launched is over.
        closeSession()
    }

    // --- Platforms -------------------------------------------------------------------------------

    fun upsertPlatform(p: Platform) {
        _platforms.update { list -> if (list.any { it.id == p.id }) list.map { if (it.id == p.id) p else it } else list + p }
        persistPlatforms()
    }

    fun deletePlatform(id: String) {
        _platforms.update { list -> list.filterNot { it.id == id && !it.builtIn } }
        _games.update { list -> list.filterNot { it.platformId == id } }
        persistPlatforms(); persistGames()
    }

    fun newPlatformId() = "custom-" + UUID.randomUUID().toString().take(8)

    fun addFolder(platformId: String, tree: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }.onFailure {
            runCatching { context.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        val p = _platforms.value.firstOrNull { it.id == platformId } ?: return
        if (tree.toString() in p.folders) return
        upsertPlatform(p.copy(folders = p.folders + tree.toString()))
        rescan(platformId)
    }

    fun removeFolder(platformId: String, folder: String) {
        val p = _platforms.value.firstOrNull { it.id == platformId } ?: return
        upsertPlatform(p.copy(folders = p.folders - folder))
        // Release the grant unless another platform uses the same folder.
        if (_platforms.value.none { folder in it.folders }) {
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    Uri.parse(folder), Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
        }
        rescan(platformId)
    }

    // --- Emulators -------------------------------------------------------------------------------

    fun upsertEmulator(e: Emulator) {
        _emulators.update { list -> if (list.any { it.id == e.id }) list.map { if (it.id == e.id) e else it } else list + e }
        persistEmulators()
    }

    fun deleteEmulator(id: String) {
        _emulators.update { list -> list.filterNot { it.id == id && !it.builtIn } }
        _platforms.update { list -> list.map { if (it.defaultEmulatorId == id) it.copy(defaultEmulatorId = null) else it } }
        _meta.update { m -> m.mapValues { (_, v) -> if (v.emulatorOverride == id) v.copy(emulatorOverride = null) else v } }
        persistEmulators(); persistPlatforms(); persistMeta()
    }

    fun newEmulatorId() = "custom-emu-" + UUID.randomUUID().toString().take(8)

    fun emulatorsFor(platformId: String) = _emulators.value.filter { platformId in it.platformIds }

    /** Per-game choice, then the platform default, then the first installed emulator for the platform. */
    fun emulatorFor(game: Game): Emulator? {
        val all = emulatorsFor(game.platformId)
        val override = _meta.value[headId(game.id)]?.emulatorOverride
        val default = _platforms.value.firstOrNull { it.id == game.platformId }?.defaultEmulatorId
        return all.firstOrNull { it.id == override }
            ?: all.firstOrNull { it.id == default }
            ?: all.firstOrNull { apps.resolvePackage(it) != null }
            ?: all.firstOrNull()
    }

    // --- Games -----------------------------------------------------------------------------------

    fun meta(id: String) = _meta.value[id] ?: GameMeta()

    fun updateMeta(id: String, change: (GameMeta) -> GameMeta) {
        _meta.update { it + (id to change(it[id] ?: GameMeta())) }
        persistMeta()
    }

    // --- Collections ------------------------------------------------------------------------------

    private val _lists = MutableStateFlow(store.loadCollections())
    val lists: StateFlow<List<GameList>> = _lists.asStateFlow()

    private fun persistLists() = io.launch { store.saveCollections(_lists.value) }

    fun createList(name: String, firstGame: String? = null): GameList {
        val list = GameList("list-" + UUID.randomUUID().toString().take(8), name.trim(), setOfNotNull(firstGame))
        _lists.update { it + list }
        persistLists()
        return list
    }

    fun renameList(id: String, name: String) {
        _lists.update { l -> l.map { if (it.id == id) it.copy(name = name.trim()) else it } }
        persistLists()
    }

    fun deleteList(id: String) {
        _lists.update { l -> l.filterNot { it.id == id } }
        persistLists()
    }

    fun toggleInList(listId: String, gameId: String) {
        _lists.update { l ->
            l.map { if (it.id != listId) it else it.copy(gameIds = if (gameId in it.gameIds) it.gameIds - gameId else it.gameIds + gameId) }
        }
        persistLists()
    }

    // --- Backup ----------------------------------------------------------------------------------

    /** Writes everything the user set up to [uri] (a file they picked). */
    suspend fun exportBackup(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val text = store.backupJson(
                Store.Backup(_platforms.value, _emulators.value, _meta.value, _lists.value, _sessions.value, ui.snapshot()),
            )
            context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) }
                ?: error(Txt.get(R.string.error_write_file))
        }
    }

    /**
     * Merges a backup into what's here: imported values win, nothing is deleted. Folder grants
     * don't travel between devices, so folders stay as they are here.
     */
    suspend fun importBackup(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                ?: error(Txt.get(R.string.error_read_file))
            val b = store.parseBackup(text)
            _platforms.update { here ->
                val byId = here.associateBy { it.id }.toMutableMap()
                b.platforms.forEach { p -> byId[p.id] = p.copy(folders = byId[p.id]?.folders ?: emptyList(), builtIn = byId[p.id]?.builtIn ?: p.builtIn) }
                here.map { byId.getValue(it.id) } + byId.values.filter { n -> here.none { it.id == n.id } }
            }
            _emulators.update { here ->
                val byId = here.associateBy { it.id }.toMutableMap()
                b.emulators.forEach { e -> byId[e.id] = e }
                here.map { byId.getValue(it.id) } + byId.values.filter { n -> here.none { it.id == n.id } }
            }
            _meta.update { it + b.meta }
            _lists.update { here -> here.filterNot { h -> b.lists.any { it.id == h.id } } + b.lists }
            _sessions.update { here ->
                val seen = here.map { it.gameId to it.start }.toSet()
                (here + b.sessions.filter { (it.gameId to it.start) !in seen }).sortedBy { it.start }
            }
            ui.restore(b.ui)
            persistPlatforms(); persistEmulators(); persistMeta(); persistLists()
            io.launch { store.saveSessions(_sessions.value) }
            Txt.get(R.string.backup_imported, b.meta.size, b.lists.size, b.sessions.size)
        }
    }

    /** A random game to play: from [among], skipping completed and abandoned ones when others remain. */
    fun randomGame(among: List<Game> = library.value): Game? {
        val open = among.filter { _meta.value[it.id]?.status.let { s -> s != GameStatus.Completed && s != GameStatus.Abandoned } }
        return (open.ifEmpty { among }).randomOrNull()
    }

    fun displayTitle(game: Game) = _meta.value[headId(game.id)]?.customTitle ?: game.title

    fun launch(game: Game, emulatorId: String? = null): LaunchResult {
        val emu = emulatorId?.let { id -> _emulators.value.firstOrNull { it.id == id } } ?: emulatorFor(game)
            ?: return LaunchResult.Failed(Txt.get(R.string.launch_no_emulator))
        // A bad custom configuration must never take the frontend down.
        val result = try {
            launcher.launch(game, emu)
        } catch (e: Exception) {
            LaunchResult.Failed(Txt.get(R.string.launch_error, emu.name, e.message ?: e.javaClass.simpleName))
        }
        if (result is LaunchResult.Started) {
            // Favourites, status and counts belong to the game, not to one of its discs.
            updateMeta(headId(game.id)) {
                it.copy(playCount = it.playCount + 1, lastPlayed = System.currentTimeMillis(), lastDisc = game.disc.takeIf { game.groupId != null })
            }
            apps.resolvePackage(emu)?.let { startSession(game, emu, it) }
        }
        return result
    }

    fun openEmulator(emu: Emulator): LaunchResult {
        val pkg = apps.resolvePackage(emu) ?: return launcher.notInstalled(emu)
        return launcher.openApp(pkg, emu)
    }

    fun openDownload(emu: Emulator): LaunchResult = launcher.openDownload(emu)

    // --- Downloading, installing and updating emulators -----------------------------------------

    private val downloader = EmulatorDownloader(context)
    private val prefs = context.getSharedPreferences("bramble", Context.MODE_PRIVATE)
    private val _downloads = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
    private val _updates = MutableStateFlow<Map<String, ReleaseApk>>(emptyMap())
    private val _checkingUpdates = MutableStateFlow(false)
    private var checkedThisRun = false

    /** Per emulator id: what its download is doing. */
    val downloads: StateFlow<Map<String, DownloadState>> = _downloads.asStateFlow()

    /** Per emulator id: a release newer than the installed one. */
    val updates: StateFlow<Map<String, ReleaseApk>> = _updates.asStateFlow()
    val checkingUpdates: StateFlow<Boolean> = _checkingUpdates.asStateFlow()
    val lastUpdateCheck: Long get() = prefs.getLong(KEY_LAST_CHECK, 0)

    /** Bramble can fetch this emulator's APK itself. */
    fun canInstall(emu: Emulator) = Presets.releaseSource(emu.id) != null

    private fun setDownload(id: String, state: DownloadState?) =
        _downloads.update { if (state == null) it - id else it + (id to state) }

    /** Downloads the newest release APK and opens Android's installer, which asks the user. */
    fun install(emu: Emulator) {
        val source = Presets.releaseSource(emu.id) ?: return
        installFrom(emu.id, emu.name, source, _updates.value[emu.id])
    }

    /** Bramble's own update: the same download, check and installer as the emulators'. */
    fun installSelf() {
        val apk = _selfUpdate.value ?: return
        installFrom(Presets.SELF_ID, "Bramble", Presets.selfRelease, apk)
    }

    private fun installFrom(id: String, name: String, source: ReleaseSource, known: ReleaseApk?) {
        val current = _downloads.value[id]
        if (current is DownloadState.Checking || current is DownloadState.Downloading) return
        scope.launch {
            setDownload(id, DownloadState.Checking)
            try {
                val apk = known ?: downloader.newest(source)
                setDownload(id, DownloadState.Downloading(apk.tag, 0, apk.size))
                val file = downloader.download(id, apk) { done, total ->
                    setDownload(id, DownloadState.Downloading(apk.tag, done, total))
                }
                // Never hand anything else to the installer than the app's own package.
                if (downloader.packageOf(file) != source.packageName) {
                    file.delete()
                    error(Txt.get(R.string.download_wrong_apk, name))
                }
                handOff(id, apk.tag, file)
            } catch (e: Exception) {
                setDownload(id, DownloadState.Failed(e.message ?: Txt.get(R.string.download_failed, name)))
            }
        }
    }

    // --- Bramble's own updates ---

    private val _selfUpdate = MutableStateFlow<ReleaseApk?>(null)

    /** A Bramble release newer than this one. Only the release build looks: a debug build is another package. */
    val selfUpdate: StateFlow<ReleaseApk?> = _selfUpdate.asStateFlow()

    /** The release the user chose to skip: it isn't offered on start again, only in Settings. */
    val skippedSelfUpdate: String? get() = prefs.getString(KEY_SKIPPED_SELF, null)

    fun skipSelfUpdate(tag: String) = prefs.edit().putString(KEY_SKIPPED_SELF, tag).apply()

    private fun checkSelf(): ReleaseApk? {
        val source = Presets.selfRelease
        if (context.packageName != source.packageName) return null
        val installed = apps.versionName(source.packageName) ?: return null
        val newest = runCatching { downloader.newest(source) }.getOrNull() ?: return _selfUpdate.value
        if (EmulatorDownloader.compareVersions(newest.tag, installed) > 0) return newest
        // Up to date: the APK of an earlier update isn't needed any more.
        java.io.File(java.io.File(context.cacheDir, EmulatorDownloader.DIR), Presets.SELF_ID).deleteRecursively()
        return null
    }

    private fun handOff(id: String, tag: String, file: java.io.File) {
        val allowed = downloader.canInstall()
        setDownload(id, DownloadState.Ready(tag, file, needsPermission = !allowed))
        runCatching { context.startActivity(if (allowed) downloader.installIntent(file) else downloader.permissionIntent()) }
    }

    /** Back in Bramble: finish what the installer or the permission screen left pending. */
    private fun resumeInstalls() {
        for ((id, state) in _downloads.value) {
            if (state !is DownloadState.Ready) continue
            val source = Presets.releaseSource(id) ?: continue
            val installed = apps.versionName(source.packageName)
            when {
                installed != null && EmulatorDownloader.compareVersions(installed, state.tag) >= 0 -> {
                    setDownload(id, null)
                    state.file.delete()
                }
                // Just allowed to install apps: go on to the installer.
                state.needsPermission && downloader.canInstall() -> handOff(id, state.tag, state.file)
            }
        }
        // Drop updates that are now installed.
        _updates.update { m ->
            m.filter { (id, apk) ->
                val pkg = Presets.releaseSource(id)?.packageName ?: return@filter false
                val v = apps.versionName(pkg) ?: return@filter false
                EmulatorDownloader.compareVersions(apk.tag, v) > 0
            }
        }
    }

    fun dismissDownload(id: String) = setDownload(id, null)

    /** Asks the release servers, at most every few hours unless [force]. */
    fun checkUpdates(force: Boolean = false) {
        if (_checkingUpdates.value) return
        // The answer lives in memory only, so each start asks once; then every few hours.
        if (!force && checkedThisRun && System.currentTimeMillis() - lastUpdateCheck < UPDATE_INTERVAL) return
        checkedThisRun = true
        _checkingUpdates.value = true
        scope.launch {
            try {
                val found = mutableMapOf<String, ReleaseApk>()
                for (e in _emulators.value) {
                    val source = Presets.releaseSource(e.id) ?: continue
                    // Only the release package: nightly and debug builds don't update from releases.
                    val installed = apps.versionName(source.packageName) ?: continue
                    val newest = runCatching { downloader.newest(source) }.getOrNull() ?: continue
                    if (EmulatorDownloader.compareVersions(newest.tag, installed) > 0) found[e.id] = newest
                }
                _updates.value = found
                _selfUpdate.value = checkSelf()
                prefs.edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
            } finally {
                _checkingUpdates.value = false
            }
        }
    }

    fun rescanAll() = scope.launch { _platforms.value.forEach { scanPlatform(it.id) } }

    fun rescan(platformId: String) = scope.launch { scanPlatform(platformId) }

    private suspend fun scanPlatform(platformId: String) = withContext(Dispatchers.IO) {
        val p = _platforms.value.firstOrNull { it.id == platformId } ?: return@withContext
        _scan.value = ScanState(true, p.shortName)
        try {
            val found = Scanner(context.contentResolver).scan(p) { folder -> _scan.value = ScanState(true, p.shortName, folder) }
            val old = _games.value.associateBy { it.id }
            val merged = found.map { g -> old[g.id]?.let { g.copy(addedAt = it.addedAt) } ?: g }
            _games.update { list -> list.filterNot { it.platformId == platformId } + merged }
            persistGames()
        } finally {
            _scan.value = ScanState()
        }
        refreshTitles()
    }

    // --- Names and icons from the emulators ------------------------------------------------------

    private val titleReader = TitleReader(context.contentResolver, context.packageManager)
    private val observedProviders = mutableSetOf<String>()
    private val titleLock = Any()
    private var titleJob: kotlinx.coroutines.Job? = null
    private var titleAgain = false

    private val titleObserver = object : ContentObserver(null) {
        override fun onChange(selfChange: Boolean) = refreshTitles()
    }

    private fun withTitle(g: Game, t: TitleInfo) = g.copy(
        title = t.name ?: g.title,
        // An icon found next to the game (PS5) wins; otherwise the emulator's.
        iconUri = g.iconUri ?: t.iconUri,
        titleId = g.titleId ?: t.titleId,
        tag = if (t.discCount > 1) Txt.get(R.string.tag_disc_of, t.disc, t.discCount) else g.tag,
    )

    /** Asks the emulators again; calls while one runs collapse into one more pass. */
    fun refreshTitles() {
        synchronized(titleLock) {
            if (titleJob?.isActive == true) { titleAgain = true; return }
            titleJob = scope.launch {
                do {
                    synchronized(titleLock) { titleAgain = false }
                    runCatching { readTitles() }
                } while (synchronized(titleLock) { titleAgain })
            }
        }
    }

    private fun readTitles() {
        val games = _games.value
        val result = _titles.value.toMutableMap()
        // Packages of each emulator that publish the provider: the one Bramble launches first.
        val providers = mutableMapOf<String, List<String>>()
        fun providersOf(e: Emulator) = providers.getOrPut(e.id) {
            (listOfNotNull(apps.resolvePackage(e)) + apps.installedVariants(e)).distinct()
                .filter { titleReader.hasProvider(it) }
                .onEach { observe(it) }
        }

        val stats = mutableMapOf<String, Map<String, EmuGameStats>>()
        for (g in games) {
            val emus = emulatorsFor(g.platformId).filter { Presets.titleKey(it.id) != null }
            if (emus.isEmpty()) continue
            val ordered = (listOfNotNull(emulatorFor(g)?.takeIf { it in emus }) + emus).distinct()
            var asked = false
            var found: TitleInfo? = null
            val perEmu = mutableMapOf<String, EmuGameStats>()
            // Every emulator counts its own time, achievements and saves; the first that knows
            // the game (the one Bramble launches) gives the name and icon.
            for (e in ordered) {
                val key = Presets.titleKey(e.id) ?: continue
                for (pkg in providersOf(e)) {
                    asked = true
                    val row = titleReader.read(e.id, pkg, key, g) ?: continue
                    if (found == null) found = row.info
                    perEmu[e.id] = row.stats
                    break
                }
            }
            if (perEmu.isNotEmpty()) stats[g.id] = perEmu
            when {
                found != null -> result[g.id] = found
                // Some emulator answered and none knows it: drop what an older answer said.
                asked -> result.remove(g.id)
            }
        }
        result.keys.retainAll(games.map { it.id }.toSet())
        if (result != _titles.value) {
            _titles.value = result
            io.launch { store.saveTitles(result) }
        }
        if (stats != _emuStats.value) _emuStats.value = stats
    }

    // --- What each emulator keeps about a game --------------------------------------------------

    /** Per game id, per emulator id: time, sessions and achievements the emulator counts. */
    private val _emuStats = MutableStateFlow<Map<String, Map<String, EmuGameStats>>>(emptyMap())
    val emuStats: StateFlow<Map<String, Map<String, EmuGameStats>>> = _emuStats.asStateFlow()

    /** The emulator Bramble uses for [game], if its provider knows the game. */
    fun statsFor(game: Game, emulatorId: String? = emulatorFor(game)?.id): EmuGameStats? =
        emulatorId?.let { _emuStats.value[game.id]?.get(it) }

    /** Achievements for one game, from the emulator that has them (the chosen one first). */
    fun achievementStatsFor(game: Game): EmuGameStats? {
        val all = _emuStats.value[game.id] ?: return null
        val chosen = emulatorFor(game)?.id
        return all[chosen]?.takeIf { it.achievementsTotal != null } ?: all.values.firstOrNull { it.achievementsTotal != null }
    }

    /** A game of the library with achievements, for the achievements screen. */
    fun achievementGames(lib: List<Game> = library.value): List<Pair<Game, EmuGameStats>> =
        lib.mapNotNull { head -> discsOf(head).firstNotNullOfOrNull { achievementStatsFor(it) }?.let { head to it } }

    /** Every list of every game that has achievements (one provider query per game). */
    suspend fun achievementLibrary(): Map<String, List<Achievement>> = withContext(Dispatchers.IO) {
        achievementGames().associate { (g, s) -> g.id to titleReader.achievements(s.key) }
    }

    fun achievements(key: ProviderKey) = titleReader.achievements(key)
    fun saves(key: ProviderKey) = titleReader.saves(key)
    fun screenshots(key: ProviderKey) = titleReader.screenshots(key)
    fun settingsIntent(key: ProviderKey) = titleReader.settingsIntent(key).takeIf { titleReader.resolves(it) }
    fun exportIntent(key: ProviderKey) = titleReader.exportIntent(key).takeIf { titleReader.resolves(it) }
    fun importIntent(key: ProviderKey, zip: Uri) = titleReader.importIntent(key, zip)
    /** Checked with the same shape as the real intent: a content:// ZIP, no type. */
    fun canImport(key: ProviderKey) =
        titleReader.resolves(titleReader.importIntent(key, Uri.parse("content://${context.packageName}.check/save.zip")))

    /** Copies a save ZIP the emulator gave to a file the user picked. */
    suspend fun copySave(from: Uri, to: Uri): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val r = context.contentResolver
            r.openInputStream(from)?.use { input ->
                r.openOutputStream(to, "wt")?.use { input.copyTo(it) } ?: error(Txt.get(R.string.error_write_file))
            } ?: error(Txt.get(R.string.save_not_given))
        }
    }

    private fun observe(pkg: String) {
        if (!observedProviders.add(pkg)) return
        runCatching { context.contentResolver.registerContentObserver(titleReader.titleUri(pkg), true, titleObserver) }
    }

    // After the fields above exist: Kotlin runs init blocks and initializers in source order.
    init {
        refreshTitles()
    }

    // --- Play sessions -----------------------------------------------------------------------------

    val playClock = PlayClock(context)
    private val _sessions = MutableStateFlow(store.loadSessions())
    val sessions: StateFlow<List<Session>> = _sessions.asStateFlow()

    /**
     * Time the emulators counted that Bramble didn't (before Bramble, or opened from the emulator
     * itself), per game head: what each emulator says minus Bramble's sessions with it, never below 0.
     */
    val outsideByEmulator: StateFlow<Map<String, Map<String, Long>>> = combine(_sessions, games, _emuStats) { list, all, stats ->
        val heads = headIndex(all)
        val bramble = list.groupBy { (heads[it.gameId] ?: it.gameId) to it.emulatorId }.mapValues { (_, v) -> v.sumOf { it.durationMs } }
        val emu = mutableMapOf<Pair<String, String>, MutableList<Long>>()
        stats.forEach { (gameId, perEmu) ->
            perEmu.forEach { (emuId, s) -> s.playSeconds?.let { emu.getOrPut((heads[gameId] ?: gameId) to emuId) { mutableListOf() } += it * 1000 } }
        }
        emu.entries.mapNotNull { (k, discs) ->
            // Discs that all report the same total are one count kept per title, not per disc.
            val total = if (discs.size > 1 && discs.distinct().size == 1) discs.first() else discs.sum()
            (total - (bramble[k] ?: 0L)).takeIf { it > 0 }?.let { k to it }
        }.groupBy({ it.first.first }, { it.first.second to it.second }).mapValues { it.value.toMap() }
    }.stateIn(scope, SharingStarted.Eagerly, emptyMap())

    /** [outsideByEmulator] per game head, all emulators together. */
    val outsideTime: StateFlow<Map<String, Long>> = outsideByEmulator
        .map { m -> m.mapValues { it.value.values.sum() } }
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    /** Total time played per game (the head id: all discs of a game add up), Bramble's and the emulators'. */
    val playTime: StateFlow<Map<String, Long>> = combine(_sessions, games, outsideTime) { list, all, outside ->
        val heads = headIndex(all)
        val mine = list.groupBy { heads[it.gameId] ?: it.gameId }.mapValues { (_, v) -> v.sumOf { it.durationMs } }
        (mine.keys + outside.keys).associateWith { (mine[it] ?: 0L) + (outside[it] ?: 0L) }
    }.stateIn(scope, SharingStarted.Eagerly, emptyMap())

    /** Sessions with each disc folded into its game, for the statistics. */
    val gameSessions: StateFlow<List<Session>> = combine(_sessions, games) { list, all ->
        val heads = headIndex(all)
        list.map { s -> heads[s.gameId]?.let { s.copy(gameId = it) } ?: s }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    private fun headIndex(all: List<Game>): Map<String, String> {
        val headOfGroup = all.filter { it.groupId != null && it.groupHead }.associate { it.groupId to it.id }
        return all.filter { it.groupId != null }.associate { it.id to (headOfGroup[it.groupId] ?: it.id) }
    }

    private fun pending(): PendingSession? {
        val game = prefs.getString(KEY_PENDING_GAME, null) ?: return null
        return PendingSession(
            game,
            prefs.getString(KEY_PENDING_PLATFORM, "") ?: "",
            prefs.getString(KEY_PENDING_EMU, "") ?: "",
            prefs.getString(KEY_PENDING_PKG, "") ?: "",
            prefs.getLong(KEY_PENDING_START, 0),
        )
    }

    private fun startSession(game: Game, emu: Emulator, pkg: String) {
        closeSession()
        // Written synchronously: Android often kills Bramble while a heavy emulator runs.
        prefs.edit()
            .putString(KEY_PENDING_GAME, game.id).putString(KEY_PENDING_PLATFORM, game.platformId)
            .putString(KEY_PENDING_EMU, emu.id).putString(KEY_PENDING_PKG, pkg)
            .putLong(KEY_PENDING_START, System.currentTimeMillis())
            .commit()
    }

    /** Ends the running session, if any, measuring it with usage access when there is. */
    private fun closeSession() {
        val p = pending() ?: return
        prefs.edit().remove(KEY_PENDING_GAME).remove(KEY_PENDING_PLATFORM).remove(KEY_PENDING_EMU)
            .remove(KEY_PENDING_PKG).remove(KEY_PENDING_START).commit()
        val end = System.currentTimeMillis()
        if (end <= p.start) return
        scope.launch {
            val measured = playClock.foregroundTime(p.pkg, p.start, end)
            // Without usage access only the clock is known; cap it so a forgotten night doesn't count.
            val ms = measured ?: minOf(end - p.start, MAX_CLOCK_SESSION)
            if (ms < MIN_SESSION) return@launch // the emulator failed to start, or the user backed out
            val s = Session(p.gameId, p.platformId, p.emulatorId, p.start, end, ms, approximate = measured == null)
            _sessions.update { it + s }
            io.launch { store.saveSessions(_sessions.value) }
        }
    }

    init {
        // Bramble was killed during a game: close what it left open.
        closeSession()
    }

    private companion object {
        // In the companion: the games flow starts collecting before later instance fields exist.
        val discToken = Regex("(?i)[\\s_.\\-(\\[]*(disc|disk|disco|cd)[\\s_.\\-]*([0-9]{1,2})[)\\]]?")
        const val KEY_PENDING_GAME = "pending_game"
        const val KEY_PENDING_PLATFORM = "pending_platform"
        const val KEY_PENDING_EMU = "pending_emulator"
        const val KEY_PENDING_PKG = "pending_package"
        const val KEY_PENDING_START = "pending_start"
        const val MIN_SESSION = 20_000L
        const val MAX_CLOCK_SESSION = 6 * 60 * 60 * 1000L
        const val KEY_LAST_CHECK = "last_update_check"
        const val KEY_SKIPPED_SELF = "skipped_self_update"
        const val UPDATE_INTERVAL = 6 * 60 * 60 * 1000L
    }

    // --- Persistence -----------------------------------------------------------------------------

    private fun persistPlatforms() = io.launch { store.savePlatforms(_platforms.value) }
    private fun persistEmulators() = io.launch { store.saveEmulators(_emulators.value) }
    private fun persistGames() = io.launch { store.saveGames(_games.value) }
    private fun persistMeta() = io.launch { store.saveMeta(_meta.value) }
}
