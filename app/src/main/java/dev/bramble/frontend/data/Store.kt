// SPDX-FileCopyrightText: 2026 Bramble Project
// SPDX-License-Identifier: LicenseRef-PolyForm-Shield-1.0.0

package dev.bramble.frontend.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Saves the library as JSON files in the app's private storage. */
class Store(context: Context) {
    private val dir = File(context.filesDir, "library").apply { mkdirs() }

    fun loadPlatforms(): List<Platform> = readArray("platforms.json").map { it.toPlatform() }
    fun loadEmulators(): List<Emulator> = readArray("emulators.json").map { it.toEmulator() }
    fun loadGames(): List<Game> = readArray("games.json").map { it.toGame() }
    fun loadMeta(): Map<String, GameMeta> {
        val obj = readObject("meta.json")
        return obj.keys().asSequence().associateWith { obj.getJSONObject(it).toMeta() }
    }

    fun loadTitles(): Map<String, TitleInfo> {
        val obj = readObject("titles.json")
        return obj.keys().asSequence().associateWith { k ->
            obj.getJSONObject(k).let { o ->
                TitleInfo(
                    name = o.optStringOrNull("name"),
                    iconUri = o.optStringOrNull("iconUri"),
                    titleId = o.optStringOrNull("titleId"),
                    disc = o.optInt("disc", 1),
                    discCount = o.optInt("discCount", 1),
                    updatedAt = o.optLong("updatedAt"),
                )
            }
        }
    }

    fun saveTitles(map: Map<String, TitleInfo>) = write(
        "titles.json",
        JSONObject().apply {
            map.forEach { (k, t) ->
                put(
                    k,
                    JSONObject().put("name", t.name).put("iconUri", t.iconUri).put("titleId", t.titleId)
                        .put("disc", t.disc).put("discCount", t.discCount).put("updatedAt", t.updatedAt),
                )
            }
        },
    )

    fun loadSessions(): List<Session> = readArray("sessions.json").map { it.toSession() }

    fun saveSessions(list: List<Session>) = write("sessions.json", JSONArray(list.map { it.toJson() }))

    fun loadCollections(): List<GameList> = readArray("collections.json").map { it.toGameList() }

    fun saveCollections(list: List<GameList>) = write("collections.json", JSONArray(list.map { it.toJson() }))

    // --- Backup --------------------------------------------------------------------------------

    data class Backup(
        val platforms: List<Platform>,
        val emulators: List<Emulator>,
        val meta: Map<String, GameMeta>,
        val lists: List<GameList>,
        val sessions: List<Session>,
        val ui: Map<String, Any?>,
    )

    fun backupJson(b: Backup): String = JSONObject()
        .put("app", "Bramble").put("version", 1).put("created", System.currentTimeMillis())
        .put("platforms", JSONArray(b.platforms.map { it.toJson() }))
        .put("emulators", JSONArray(b.emulators.map { it.toJson() }))
        .put("meta", JSONObject().apply { b.meta.forEach { (k, v) -> put(k, v.toJson()) } })
        .put("lists", JSONArray(b.lists.map { it.toJson() }))
        .put("sessions", JSONArray(b.sessions.map { it.toJson() }))
        .put("ui", JSONObject(b.ui))
        .toString(1)

    /** Throws [IllegalArgumentException] when [text] isn't a Bramble backup. */
    fun parseBackup(text: String): Backup {
        val o = runCatching { JSONObject(text) }.getOrElse { throw IllegalArgumentException(Txt.get(dev.bramble.frontend.R.string.backup_not_json)) }
        require(o.optString("app") == "Bramble") { Txt.get(dev.bramble.frontend.R.string.backup_not_bramble) }
        fun arr(k: String) = o.optJSONArray(k)?.let { a -> List(a.length()) { a.getJSONObject(it) } } ?: emptyList()
        val metaObj = o.optJSONObject("meta") ?: JSONObject()
        val uiObj = o.optJSONObject("ui") ?: JSONObject()
        return Backup(
            platforms = arr("platforms").map { it.toPlatform() },
            emulators = arr("emulators").map { it.toEmulator() },
            meta = metaObj.keys().asSequence().associateWith { metaObj.getJSONObject(it).toMeta() },
            lists = arr("lists").map { it.toGameList() },
            sessions = arr("sessions").map { it.toSession() },
            ui = uiObj.keys().asSequence().associateWith { uiObj.opt(it) },
        )
    }

    fun savePlatforms(list: List<Platform>) = write("platforms.json", JSONArray(list.map { it.toJson() }))
    fun saveEmulators(list: List<Emulator>) = write("emulators.json", JSONArray(list.map { it.toJson() }))
    fun saveGames(list: List<Game>) = write("games.json", JSONArray(list.map { it.toJson() }))
    fun saveMeta(map: Map<String, GameMeta>) =
        write("meta.json", JSONObject().apply { map.forEach { (k, v) -> put(k, v.toJson()) } })

    private fun readArray(name: String): List<JSONObject> = try {
        val f = File(dir, name)
        if (!f.isFile) emptyList() else JSONArray(f.readText()).let { a -> List(a.length()) { a.getJSONObject(it) } }
    } catch (_: Exception) {
        emptyList()
    }

    private fun readObject(name: String): JSONObject = try {
        val f = File(dir, name)
        if (f.isFile) JSONObject(f.readText()) else JSONObject()
    } catch (_: Exception) {
        JSONObject()
    }

    /** Writes to a temp file first so a crash never leaves half a library. */
    private fun write(name: String, value: Any) {
        val tmp = File(dir, "$name.tmp")
        tmp.writeText(value.toString())
        tmp.renameTo(File(dir, name))
    }
}

// --- JSON mapping -------------------------------------------------------------------------------

private fun JSONObject.optStringOrNull(key: String): String? =
    if (has(key) && !isNull(key)) getString(key) else null

private fun JSONObject.stringList(key: String): List<String> =
    optJSONArray(key)?.let { a -> List(a.length()) { a.getString(it) } } ?: emptyList()

private fun Collection<String>.toJsonArray() = JSONArray(this.toList())

private fun Platform.toJson() = JSONObject().apply {
    put("id", id); put("name", name); put("shortName", shortName); put("color", color)
    put("extensions", extensions.toJsonArray()); put("markerFiles", markerFiles.toJsonArray())
    put("folders", folders.toJsonArray()); put("defaultEmulatorId", defaultEmulatorId)
    put("builtIn", builtIn)
}

private fun JSONObject.toPlatform() = Platform(
    id = getString("id"),
    name = getString("name"),
    shortName = optString("shortName", getString("name")),
    color = optLong("color", 0xFF888888),
    extensions = stringList("extensions").toSet(),
    markerFiles = stringList("markerFiles").toSet(),
    folders = stringList("folders"),
    defaultEmulatorId = optStringOrNull("defaultEmulatorId"),
    builtIn = optBoolean("builtIn"),
)

private fun LaunchSpec.toJson() = JSONObject().apply {
    put("mode", mode.name); put("activity", activity); put("action", action); put("mimeType", mimeType)
    put("extras", JSONArray(extras.map { JSONObject().put("key", it.key).put("value", it.value) }))
    put("clearTask", clearTask)
}

private fun JSONObject.toLaunch() = LaunchSpec(
    mode = runCatching { LaunchMode.valueOf(getString("mode")) }.getOrDefault(LaunchMode.APP_ONLY),
    activity = optStringOrNull("activity"),
    action = optStringOrNull("action"),
    mimeType = optStringOrNull("mimeType"),
    extras = optJSONArray("extras")?.let { a ->
        List(a.length()) { a.getJSONObject(it).let { e -> ExtraTemplate(e.getString("key"), e.getString("value")) } }
    } ?: emptyList(),
    clearTask = optBoolean("clearTask"),
)

private fun Emulator.toJson() = JSONObject().apply {
    put("id", id); put("name", name); put("platformIds", platformIds.toJsonArray())
    put("packageCandidates", packageCandidates.toJsonArray()); put("packageName", packageName)
    put("launch", launch.toJson())
    put("variantLaunch", JSONObject().apply { variantLaunch.forEach { (k, v) -> put(k, v.toJson()) } })
    put("color", color); put("description", description); put("builtIn", builtIn); put("revision", revision)
    put("downloadUrl", downloadUrl)
}

private fun JSONObject.toEmulator() = Emulator(
    id = getString("id"),
    name = getString("name"),
    platformIds = stringList("platformIds").toSet(),
    packageCandidates = stringList("packageCandidates"),
    packageName = optStringOrNull("packageName"),
    launch = getJSONObject("launch").toLaunch(),
    variantLaunch = optJSONObject("variantLaunch")?.let { o ->
        o.keys().asSequence().associateWith { o.getJSONObject(it).toLaunch() }
    } ?: emptyMap(),
    color = optLong("color", 0xFF888888),
    description = optString("description"),
    builtIn = optBoolean("builtIn"),
    revision = optInt("revision"),
    downloadUrl = optStringOrNull("downloadUrl"),
)

private fun Game.toJson() = JSONObject().apply {
    put("id", id); put("platformId", platformId); put("title", title); put("uri", uri); put("path", path)
    put("fileName", fileName); put("sizeBytes", sizeBytes); put("iconUri", iconUri); put("titleId", titleId)
    put("tag", tag); put("addedAt", addedAt)
}

private fun JSONObject.toGame() = Game(
    id = getString("id"),
    platformId = getString("platformId"),
    title = getString("title"),
    uri = getString("uri"),
    path = optStringOrNull("path"),
    fileName = optString("fileName"),
    sizeBytes = optLong("sizeBytes"),
    iconUri = optStringOrNull("iconUri"),
    titleId = optStringOrNull("titleId"),
    tag = optStringOrNull("tag"),
    addedAt = optLong("addedAt"),
)

private fun Session.toJson() = JSONObject().put("game", gameId).put("platform", platformId).put("emulator", emulatorId)
    .put("start", start).put("end", end).put("ms", durationMs).put("approx", approximate)

private fun JSONObject.toSession() = Session(
    gameId = getString("game"),
    platformId = optString("platform"),
    emulatorId = optString("emulator"),
    start = getLong("start"),
    end = getLong("end"),
    durationMs = getLong("ms"),
    approximate = optBoolean("approx"),
)

private fun GameList.toJson() = JSONObject().put("id", id).put("name", name).put("games", gameIds.toJsonArray())

private fun JSONObject.toGameList() = GameList(getString("id"), getString("name"), stringList("games").toSet())

private fun GameMeta.toJson() = JSONObject().apply {
    put("favorite", favorite); put("playCount", playCount); put("lastPlayed", lastPlayed)
    put("customTitle", customTitle); put("customCover", customCover); put("emulatorOverride", emulatorOverride)
    put("status", status?.name); put("lastDisc", lastDisc)
}

private fun JSONObject.toMeta() = GameMeta(
    favorite = optBoolean("favorite"),
    playCount = optInt("playCount"),
    lastPlayed = optLong("lastPlayed"),
    customTitle = optStringOrNull("customTitle"),
    customCover = optStringOrNull("customCover"),
    emulatorOverride = optStringOrNull("emulatorOverride"),
    status = optStringOrNull("status")?.let { s -> runCatching { GameStatus.valueOf(s) }.getOrNull() },
    lastDisc = if (has("lastDisc") && !isNull("lastDisc")) getInt("lastDisc") else null,
)
