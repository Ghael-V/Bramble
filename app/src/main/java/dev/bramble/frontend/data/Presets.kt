// SPDX-FileCopyrightText: 2026 Bramble Project
// SPDX-License-Identifier: LicenseRef-PolyForm-Shield-1.0.0

package dev.bramble.frontend.data

/** The systems and emulators Bramble knows out of the box. The user can add more. */
object Presets {
    const val SWITCH = "switch"
    const val PS5 = "ps5"
    const val X360 = "x360"

    val platforms = listOf(
        Platform(
            id = SWITCH,
            name = "Nintendo Switch",
            shortName = "Switch",
            color = 0xFFE60012,
            extensions = setOf("nsp", "xci", "nsz", "xcz", "nro"),
            defaultEmulatorId = "lemon",
            builtIn = true,
        ),
        Platform(
            id = PS5,
            name = "PlayStation 5 / 4",
            shortName = "PS5",
            color = 0xFF2563EB,
            extensions = emptySet(),
            markerFiles = setOf("eboot.bin"),
            defaultEmulatorId = "capyps5",
            builtIn = true,
        ),
        Platform(
            id = X360,
            name = "Xbox 360",
            shortName = "X360",
            color = 0xFF16A34A,
            extensions = setOf("iso", "xex"),
            markerFiles = setOf("default.xex"),
            defaultEmulatorId = "kiwi360",
            builtIn = true,
        ),
    )

    /** A built-in emulator's description in the user's language (built-ins store none). */
    fun defaultDescription(emulatorId: String): String? = when (emulatorId) {
        "lemon" -> Txt.get(dev.bramble.frontend.R.string.emu_desc_lemon)
        "ironlemon" -> Txt.get(dev.bramble.frontend.R.string.emu_desc_ironlemon)
        "capyps5" -> Txt.get(dev.bramble.frontend.R.string.emu_desc_capyps5)
        "kiwi360" -> Txt.get(dev.bramble.frontend.R.string.emu_desc_kiwi360)
        else -> null
    }

    /** Descriptions older Bramble saved for the built-ins, in Spanish; they now follow the language. */
    val legacyDescriptions = setOf("Switch para Adreno y Mali", "Switch sobre Yuzu mainline", "PS5 y PS4 con FEX", "Xbox 360 con Vulkan nativo")

    /** Built-in emulators that publish names and icons through a `<package>.library` provider. */
    fun titleKey(emulatorId: String): TitleKey? = when (emulatorId) {
        "kiwi360" -> TitleKey.PATH
        "lemon", "ironlemon" -> TitleKey.DOC_ID
        "capyps5" -> TitleKey.PATH_OR_TITLE_ID
        else -> null
    }

    private const val LEMON_RELEASES = "lemon/Lemon-Project/releases"

    /** Bramble's own id in the download and update maps, next to the emulators'. */
    const val SELF_ID = "bramble"

    /**
     * Bramble's own releases: the release build updates itself from them, like Lemon and CapyPS5.
     * Each release carries `Bramble-vX.Y.Z.apk`, signed with the same key as the one before.
     */
    val selfRelease = ReleaseSource(
        apis = listOf(
            "https://git.bramble-hub.org/api/v1/repos/Bramble/Bramble/releases?limit=20",
            "https://api.github.com/repos/Ghael-V/Bramble/releases?per_page=20",
        ),
        tag = Regex("^v\\d.*"),
        apk = Regex("^Bramble-v[^-]*\\.apk$"),
        packageName = "dev.bramble.frontend",
    )

    /** Where each built-in emulator publishes its APKs (Bramble downloads and updates them), and Bramble itself. */
    fun releaseSource(emulatorId: String): ReleaseSource? = when (emulatorId) {
        SELF_ID -> selfRelease
        "lemon" -> ReleaseSource(
            apis = listOf(
                "https://git.lemon-emu.org/api/v1/repos/$LEMON_RELEASES?limit=50",
                "https://api.github.com/repos/Ghael-V/Lemon-Project/releases?per_page=50",
            ),
            tag = Regex("^v\\d.*"),
            apk = Regex("^Lemon-v.*-standard\\.apk$"),
            packageName = "dev.lemon.lemon_emulator",
        )
        "ironlemon" -> ReleaseSource(
            apis = listOf(
                "https://git.lemon-emu.org/api/v1/repos/$LEMON_RELEASES?limit=50",
                "https://api.github.com/repos/Ghael-V/Lemon-Project/releases?per_page=50",
            ),
            tag = Regex("^ironlemon-v\\d.*"),
            apk = Regex("^IronLemon-v.*-standard\\.apk$"),
            packageName = "dev.ironlemon.ironlemon_emulator",
            prereleases = true,
        )
        "capyps5" -> ReleaseSource(
            apis = listOf(
                "https://git.capyps5.org/api/v1/repos/CapyPS5/CapyPS5/releases?limit=20",
                "https://api.github.com/repos/Ghael-V/CapyPS5/releases?per_page=20",
            ),
            tag = Regex("^v\\d.*"),
            apk = Regex("^CapyPS5-v[^-]*\\.apk$"),
            packageName = "org.capyps5.emulator",
        )
        // Kiwi360's docs/RELEASE.md: each release carries Kiwi360-vX.Y.Z.apk, next to the LGPL source ZIP
        // and the notices, which the APK pattern leaves out. The GitHub mirror is private for now.
        "kiwi360" -> ReleaseSource(
            apis = listOf(
                "https://git.kiwi360.org/api/v1/repos/Kiwi360/Kiwi360/releases?limit=20",
                "https://api.github.com/repos/Ghael-V/Kiwi360/releases?per_page=20",
            ),
            tag = Regex("^v\\d.*"),
            apk = Regex("^Kiwi360-v[^-]*\\.apk$"),
            packageName = "dev.kiwi360",
        )
        else -> null
    }

    private val yuzuStyle = LaunchSpec(
        mode = LaunchMode.CONTENT_URI,
        action = "android.intent.action.VIEW",
        mimeType = "application/octet-stream",
    )

    val emulators = listOf(
        Emulator(
            id = "lemon",
            name = "Lemon",
            platformIds = setOf(SWITCH),
            packageCandidates = listOf(
                "dev.lemon.lemon_emulator",
                "dev.lemon.lemon_emulator.nightly",
                "dev.lemon.lemon_emulator.experimental",
                "dev.lemon.lemon_emulator.lite",
                "dev.lemon.lemon_emulator.relWithDebInfo",
                "dev.lemon.lemon_emulator.codex.debug",
                "dev.lemon.lemon_emulator.debug",
            ),
            launch = yuzuStyle.copy(activity = "dev.lemon.lemon_emu.activities.EmulationActivity"),
            color = 0xFFFACC15,
            builtIn = true,
            downloadUrl = "https://git.lemon-emu.org/lemon/Lemon-Project/releases/latest",
        ),
        Emulator(
            id = "ironlemon",
            name = "Iron Lemon",
            platformIds = setOf(SWITCH),
            packageCandidates = listOf(
                "dev.ironlemon.ironlemon_emulator",
                "dev.ironlemon.ironlemon_emulator.ea",
                "dev.ironlemon.ironlemon_emulator.relWithDebInfo",
                "dev.ironlemon.ironlemon_emulator.debug",
            ),
            launch = yuzuStyle.copy(
                activity = "dev.ironlemon.ironlemon_emulator.activities.EmulationActivity",
            ),
            color = 0xFFF97316,
            builtIn = true,
            downloadUrl = "https://git.lemon-emu.org/lemon/Lemon-Project/releases?q=ironlemon",
        ),
        Emulator(
            id = "capyps5",
            name = "CapyPS5",
            platformIds = setOf(PS5),
            packageCandidates = listOf("org.capyps5.emulator", "org.capyps5.emulator.debug"),
            launch = LaunchSpec(
                mode = LaunchMode.EXTRAS,
                activity = "org.capyps5.emulator.MainActivity",
                extras = listOf(
                    ExtraTemplate("launch_elf", "{path}"),
                    ExtraTemplate("launch_dir", "{dir}"),
                ),
                // MainActivity only reads launch_elf in onCreate.
                clearTask = true,
            ),
            color = 0xFF60A5FA,
            builtIn = true,
            // From CapyPS5's README: releases live on its Forgejo.
            downloadUrl = "https://git.capyps5.org/CapyPS5/CapyPS5/releases/latest",
        ),
        Emulator(
            id = "kiwi360",
            name = "Kiwi360",
            platformIds = setOf(X360),
            packageCandidates = listOf("dev.kiwi360", "dev.kiwi360.proto"),
            // Kiwi360's public entry for frontends: action + package, game path in "path".
            // It has its own task and handles a second launch while a game runs, so no clearTask.
            // Builds older than this entry (release 0.1.0) don't resolve it: Bramble then opens the app.
            launch = LaunchSpec(
                mode = LaunchMode.EXTRAS,
                action = "dev.kiwi360.LAUNCH_GAME",
                extras = listOf(ExtraTemplate("path", "{path}")),
            ),
            color = 0xFF84CC16,
            builtIn = true,
            revision = 1,
            downloadUrl = "https://git.kiwi360.org/Kiwi360/Kiwi360/releases/latest",
        ),
    )
}
