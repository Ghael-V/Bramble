// SPDX-FileCopyrightText: 2026 Bramble Project
// SPDX-License-Identifier: LicenseRef-PolyForm-Shield-1.0.0

package dev.bramble.frontend.data

import android.content.ContentResolver
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract

/** What an emulator told Bramble about a game: its real name and icon. */
data class TitleInfo(
    val name: String?,
    /** Icon URI with `?v=<updatedAt>`, so a changed icon is a new image for the cache. */
    val iconUri: String?,
    val titleId: String?,
    val disc: Int = 1,
    val discCount: Int = 1,
    val updatedAt: Long = 0,
)

/** How an emulator's library provider identifies a game. */
enum class TitleKey {
    /** `?path=<absolute path>` (Kiwi360). */
    PATH,

    /** `?doc_id=<document id>`, then `?program_id=<16 hex>` (Lemon, Iron Lemon). */
    DOC_ID,

    /** `?path=<eboot.bin>`, then `?title_id=<PPSA…/CUSA…>` (CapyPS5). */
    PATH_OR_TITLE_ID,
}

/**
 * The provider and the parameter that found a game, so every later call (achievements, saves,
 * the emulator's own screens) asks about the same game the same way.
 */
data class ProviderKey(val emulatorId: String, val pkg: String, val param: String, val value: String) {
    val authority get() = "$pkg.library"
}

/** What one emulator counts for one game, from its `title` row (docs/handoff/2026-11-26_bramble_extras.md). */
data class EmuGameStats(
    val key: ProviderKey,
    val playSeconds: Long? = null,
    val lastPlayed: Long? = null,
    val sessions: Int? = null,
    val achievementsTotal: Int? = null,
    val achievementsUnlocked: Int? = null,
)

data class Achievement(
    val id: String,
    val name: String,
    val description: String?,
    val unlocked: Boolean,
    val unlockedAt: Long?,
    /** `platinum`, `gold`, `silver` or `bronze` (PlayStation). */
    val grade: String?,
    /** Gamerscore (Xbox). */
    val points: Int?,
    val hidden: Boolean,
    val iconUri: String?,
)

data class SaveInfo(val hasSaves: Boolean, val sizeBytes: Long, val updatedAt: Long, val zipUri: String?)

data class Screenshot(val uri: String, val takenAt: Long, val width: Int, val height: Int)

/** One `title` row: the name and icon, plus the counts. */
data class TitleRow(val info: TitleInfo, val stats: EmuGameStats)

/**
 * Reads the read-only `<package>.library` providers the emulators publish for frontends
 * (docs/handoff/2026-11-26_*.md). Every call is IPC; run it off the main thread.
 */
class TitleReader(private val resolver: ContentResolver, private val pm: PackageManager) {

    fun authority(pkg: String) = "$pkg.library"

    fun hasProvider(pkg: String): Boolean =
        runCatching { pm.resolveContentProvider(authority(pkg), 0) != null }.getOrDefault(false)

    fun titleUri(pkg: String): Uri = Uri.parse("content://${authority(pkg)}/title")

    /** The parameters that may identify [game], best first. */
    private fun candidates(key: TitleKey, game: Game): List<Pair<String, String>> = when (key) {
        TitleKey.PATH -> listOfNotNull(game.path?.let { "path" to it })
        TitleKey.DOC_ID -> listOfNotNull(
            runCatching { DocumentsContract.getDocumentId(Uri.parse(game.uri)) }.getOrNull()?.let { "doc_id" to it },
            game.titleId?.takeIf { it.length == 16 }?.let { "program_id" to it },
        )
        TitleKey.PATH_OR_TITLE_ID -> listOfNotNull(
            game.path?.let { "path" to it },
            game.titleId?.takeIf { TITLE_ID.matches(it) }?.let { "title_id" to it },
        )
    }

    /** One game from one emulator package; null when it doesn't know the game. */
    fun read(emulatorId: String, pkg: String, key: TitleKey, game: Game): TitleRow? {
        for ((param, value) in candidates(key, game)) {
            val uri = titleUri(pkg).buildUpon().appendQueryParameter(param, value).build()
            val row = runCatching {
                resolver.query(uri, null, null, null, null)?.use { c ->
                    if (c.moveToFirst()) TitleRow(c.toInfo(), c.toStats(ProviderKey(emulatorId, pkg, param, value))) else null
                }
            }.getOrNull()
            if (row != null) return row
        }
        return null
    }

    fun achievements(key: ProviderKey): List<Achievement> = rows(key, "achievements") {
        val unlocked = int("unlocked") == 1
        val hidden = int("hidden") == 1
        Achievement(
            id = str("id") ?: return@rows null,
            name = str("name") ?: "",
            description = str("description"),
            unlocked = unlocked,
            unlockedAt = long("unlocked_at")?.takeIf { it > 0 },
            grade = str("grade")?.lowercase(),
            points = int("points"),
            hidden = hidden,
            iconUri = str("icon_uri")?.let { absolute(key, it) },
        )
    }

    fun saves(key: ProviderKey): SaveInfo? = rows(key, "saves") {
        SaveInfo(
            hasSaves = int("has_saves") == 1,
            sizeBytes = long("size_bytes") ?: 0,
            updatedAt = long("updated_at") ?: 0,
            zipUri = str("zip_uri")?.let { absolute(key, it) },
        )
    }.firstOrNull()

    fun screenshots(key: ProviderKey): List<Screenshot> = rows(key, "screenshots") {
        Screenshot(
            uri = str("uri")?.let { absolute(key, it) } ?: return@rows null,
            takenAt = long("taken_at") ?: 0,
            width = int("width") ?: 0,
            height = int("height") ?: 0,
        )
    }

    // --- The emulator's own screens ---------------------------------------------------------------

    private fun keyed(action: String, key: ProviderKey) =
        Intent(action).setPackage(key.pkg).putExtra(key.param, key.value)

    /** Opens the emulator's settings for this game. */
    fun settingsIntent(key: ProviderKey) = keyed("${key.pkg}.OPEN_GAME_SETTINGS", key)

    /** Asks the emulator (which asks the user) for the save ZIP; the result carries a one-time grant. */
    fun exportIntent(key: ProviderKey) = keyed("${key.pkg}.EXPORT_SAVES", key)

    /** Hands a save ZIP to the emulator, which shows its own confirmation before writing. */
    fun importIntent(key: ProviderKey, zip: Uri): Intent =
        // With a type: Lemon and Iron Lemon only match typed intents ("*"); CapyPS5 and Kiwi360 take both.
        keyed("${key.pkg}.IMPORT_SAVES", key).setDataAndType(zip, "application/zip").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

    fun resolves(intent: Intent): Boolean =
        runCatching { pm.queryIntentActivities(intent, 0).isNotEmpty() }.getOrDefault(false)

    // --- Cursor helpers ---------------------------------------------------------------------------

    private fun absolute(key: ProviderKey, uri: String) =
        if (uri.startsWith("content://")) uri else "content://${key.authority}/${uri.trimStart('/')}"

    private class Row(val c: Cursor) {
        fun str(col: String) = c.getColumnIndex(col).takeIf { it >= 0 && !c.isNull(it) }?.let { c.getString(it) }?.takeIf { it.isNotBlank() }
        fun long(col: String) = c.getColumnIndex(col).takeIf { it >= 0 && !c.isNull(it) }?.let { c.getLong(it) }
        fun int(col: String) = c.getColumnIndex(col).takeIf { it >= 0 && !c.isNull(it) }?.let { c.getInt(it) }
    }

    private fun <T> rows(key: ProviderKey, path: String, map: Row.() -> T?): List<T> {
        val uri = Uri.parse("content://${key.authority}/$path").buildUpon().appendQueryParameter(key.param, key.value).build()
        return runCatching {
            resolver.query(uri, null, null, null, null)?.use { c ->
                val r = Row(c)
                buildList { while (c.moveToNext()) r.map()?.let { add(it) } }
            }
        }.getOrNull() ?: emptyList()
    }

    private fun Cursor.toInfo(): TitleInfo {
        val r = Row(this)
        val updated = r.long("updated_at") ?: 0L
        return TitleInfo(
            name = r.str("name"),
            iconUri = r.str("icon_uri")?.let { "$it?v=$updated" },
            titleId = r.str("title_id") ?: r.str("program_id"),
            disc = r.int("disc") ?: 1,
            discCount = r.int("disc_count") ?: 1,
            updatedAt = updated,
        )
    }

    private fun Cursor.toStats(key: ProviderKey): EmuGameStats {
        val r = Row(this)
        return EmuGameStats(
            key = key,
            playSeconds = r.long("play_seconds")?.takeIf { it > 0 },
            lastPlayed = r.long("last_played")?.takeIf { it > 0 },
            sessions = r.int("sessions")?.takeIf { it > 0 },
            achievementsTotal = r.int("achievements_total")?.takeIf { it > 0 },
            achievementsUnlocked = r.int("achievements_unlocked"),
        )
    }

    private companion object {
        val TITLE_ID = Regex("[A-Z]{4}[0-9]{5}")
    }
}
