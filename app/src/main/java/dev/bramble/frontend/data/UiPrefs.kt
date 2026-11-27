// SPDX-FileCopyrightText: 2026 Bramble Project
// SPDX-License-Identifier: LicenseRef-PolyForm-Shield-1.0.0

package dev.bramble.frontend.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class CoverSize(@androidx.annotation.StringRes val labelRes: Int, val dp: Int) {
    Small(dev.bramble.frontend.R.string.cover_small, 104),
    Medium(dev.bramble.frontend.R.string.cover_medium, 124),
    Large(dev.bramble.frontend.R.string.cover_large, 160),
    ;

    val label: String get() = Txt.get(labelRes)
}

/** How Bramble looks: the user's choices in Settings → Apariencia. */
class UiPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("bramble_ui", Context.MODE_PRIVATE)

    private val _accent = MutableStateFlow(prefs.getLong("accent", DEFAULT_ACCENT))
    private val _coverSize = MutableStateFlow(
        runCatching { CoverSize.valueOf(prefs.getString("cover_size", null) ?: "") }.getOrDefault(CoverSize.Medium),
    )
    private val _carousel = MutableStateFlow(prefs.getBoolean("carousel", false))
    private val _showDevice = MutableStateFlow(prefs.getBoolean("show_device", true))

    val accent: StateFlow<Long> = _accent.asStateFlow()
    val coverSize: StateFlow<CoverSize> = _coverSize.asStateFlow()

    /** Library as a carousel of big covers instead of a grid. */
    val carousel: StateFlow<Boolean> = _carousel.asStateFlow()

    /** Battery and temperature in the home header. */
    val showDevice: StateFlow<Boolean> = _showDevice.asStateFlow()

    fun setAccent(v: Long) { _accent.value = v; prefs.edit().putLong("accent", v).apply() }
    fun setCoverSize(v: CoverSize) { _coverSize.value = v; prefs.edit().putString("cover_size", v.name).apply() }
    fun setCarousel(v: Boolean) { _carousel.value = v; prefs.edit().putBoolean("carousel", v).apply() }
    fun setShowDevice(v: Boolean) { _showDevice.value = v; prefs.edit().putBoolean("show_device", v).apply() }

    /** For the backup. */
    fun snapshot(): Map<String, Any> = mapOf(
        "accent" to _accent.value, "cover_size" to _coverSize.value.name,
        "carousel" to _carousel.value, "show_device" to _showDevice.value,
    )

    fun restore(m: Map<String, Any?>) {
        (m["accent"] as? Number)?.let { setAccent(it.toLong()) }
        (m["cover_size"] as? String)?.let { s -> runCatching { setCoverSize(CoverSize.valueOf(s)) } }
        (m["carousel"] as? Boolean)?.let { setCarousel(it) }
        (m["show_device"] as? Boolean)?.let { setShowDevice(it) }
    }

    companion object {
        const val DEFAULT_ACCENT = 0xFFD946EF
    }
}
