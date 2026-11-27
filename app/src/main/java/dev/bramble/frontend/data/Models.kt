// SPDX-FileCopyrightText: 2026 Bramble Project
// SPDX-License-Identifier: LicenseRef-PolyForm-Shield-1.0.0

package dev.bramble.frontend.data

/**
 * A console. Holds the game folders and the rules that say which files are games, so one Switch
 * folder serves both Lemon and Iron Lemon.
 */
data class Platform(
    val id: String,
    val name: String,
    val shortName: String,
    /** ARGB accent used for covers and chips. */
    val color: Long,
    /** File extensions that are games, lower case, without the dot. */
    val extensions: Set<String>,
    /**
     * File names that mark a folder as one game (for example `eboot.bin`). The game is the folder;
     * the marker file is what gets launched.
     */
    val markerFiles: Set<String> = emptySet(),
    /** SAF tree URIs the user granted. */
    val folders: List<String> = emptyList(),
    val defaultEmulatorId: String? = null,
    val builtIn: Boolean = false,
)

enum class LaunchMode {
    /** ACTION_VIEW with the file's content:// URI and a read grant (yuzu-style emulators). */
    CONTENT_URI,

    /** Explicit activity with string extras built from templates ({path}, {uri}, ...). */
    EXTRAS,

    /** Just open the emulator app. */
    APP_ONLY,
}

data class ExtraTemplate(val key: String, val value: String)

/**
 * How to start a game in one emulator. Templates in [data] and [extras] accept:
 * `{path}` absolute path, `{uri}` content URI, `{dir}` the game's folder, `{name}` the file name,
 * `{title}` the game title.
 */
data class LaunchSpec(
    val mode: LaunchMode,
    /** Activity class name. Null = the app's launcher activity. */
    val activity: String? = null,
    val action: String? = null,
    val mimeType: String? = null,
    val extras: List<ExtraTemplate> = emptyList(),
    /** Start the emulator in a fresh task, for apps that only read the intent in onCreate. */
    val clearTask: Boolean = false,
)

data class Emulator(
    val id: String,
    val name: String,
    val platformIds: Set<String>,
    /**
     * Package names this emulator can be installed under, in order of preference (release builds,
     * then nightlies and debug builds). The first installed one is used unless [packageName] is set.
     */
    val packageCandidates: List<String>,
    /** The variant the user picked; null = first installed candidate. */
    val packageName: String? = null,
    val launch: LaunchSpec,
    /** Per-package overrides, for builds that expose a different launch activity. */
    val variantLaunch: Map<String, LaunchSpec> = emptyMap(),
    val color: Long,
    val description: String = "",
    val builtIn: Boolean = false,
    /**
     * Bumped in [Presets] when a built-in emulator's launch contract changes, so saved copies
     * take the new one instead of keeping a stale intent.
     */
    val revision: Int = 0,
    /** Web page where the emulator is downloaded, opened in the browser when it isn't installed. */
    val downloadUrl: String? = null,
) {
    fun launchFor(pkg: String): LaunchSpec = variantLaunch[pkg] ?: launch

    /** What to show under the name: the user's text, or the built-in one in the user's language. */
    val summary: String get() = description.ifBlank { Presets.defaultDescription(id) ?: "" }
}

data class Game(
    /** Stable id: the document URI of the launched file. */
    val id: String,
    val platformId: String,
    val title: String,
    /** content:// document URI of the file to launch. */
    val uri: String,
    /** Absolute path when the storage volume allows it, for emulators that take paths. */
    val path: String?,
    val fileName: String,
    val sizeBytes: Long,
    /** URI of an icon found next to the game (PS5/PS4 `sce_sys/icon0.png`). */
    val iconUri: String? = null,
    val titleId: String? = null,
    /** Short badge shown on the cover, for example "PS4" for a PS4 game in the PS5 library. */
    val tag: String? = null,
    val addedAt: Long = System.currentTimeMillis(),
    // Computed, never stored: discs of one game share a group and show as one card (the head).
    val groupId: String? = null,
    val disc: Int = 1,
    val groupHead: Boolean = true,
)

enum class GameStatus(@androidx.annotation.StringRes val labelRes: Int) {
    Pending(dev.bramble.frontend.R.string.status_pending),
    Playing(dev.bramble.frontend.R.string.status_playing),
    Completed(dev.bramble.frontend.R.string.status_completed),
    Abandoned(dev.bramble.frontend.R.string.status_abandoned),
    ;

    val label: String get() = Txt.get(labelRes)
}

/** A list the user makes ("Para viajar"). */
data class GameList(val id: String, val name: String, val gameIds: Set<String> = emptySet())

/** What the user did with a game. Kept apart from [Game] so a rescan never loses it. */
data class GameMeta(
    val favorite: Boolean = false,
    val playCount: Int = 0,
    val lastPlayed: Long = 0,
    val customTitle: String? = null,
    val customCover: String? = null,
    val emulatorOverride: String? = null,
    val status: GameStatus? = null,
    /** Disc launched last, for games on several discs. */
    val lastDisc: Int? = null,
)
