// SPDX-FileCopyrightText: 2026 Bramble Project
// SPDX-License-Identifier: LicenseRef-PolyForm-Shield-1.0.0

package dev.bramble.frontend

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.bramble.frontend.ui.BrambleRoot
import dev.bramble.frontend.ui.theme.BrambleTheme
import kotlinx.coroutines.flow.MutableSharedFlow

class MainActivity : ComponentActivity() {
    /** -1 for L1, +1 for R1. Read here so they work even before anything has focus. */
    private val shoulder = MutableSharedFlow<Int>(extraBufferCapacity = 4)

    /** Game ids from home-screen shortcuts, to launch as soon as the library is loaded. */
    private val playRequests = MutableSharedFlow<String>(replay = 1, extraBufferCapacity = 2)

    private fun handle(intent: Intent?) {
        if (intent?.action == dev.bramble.frontend.launch.Shortcuts.ACTION_PLAY) {
            intent.getStringExtra(dev.bramble.frontend.launch.Shortcuts.EXTRA_GAME)?.let { playRequests.tryEmit(it) }
            // Handled: a rotation or a restore must not launch the game again.
            setIntent(Intent(this, MainActivity::class.java))
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val repo = (application as BrambleApp).repo
        // Count real opens only: not a restore after Android killed Bramble during a game.
        val showReminder = savedInstanceState == null && run {
            val prefs = getSharedPreferences("bramble", MODE_PRIVATE)
            val opens = prefs.getInt("open_count", 0) + 1
            prefs.edit().putInt("open_count", opens).apply()
            opens % dev.bramble.frontend.ui.community.Community.REMINDER_EVERY == 0
        }
        if (savedInstanceState == null) handle(intent)
        setContent {
            val accent by repo.ui.accent.collectAsStateWithLifecycle()
            BrambleTheme(accent) { BrambleRoot(repo, shoulder, showReminder, playRequests) }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val dir = when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_L1 -> -1
            KeyEvent.KEYCODE_BUTTON_R1 -> 1
            else -> 0
        }
        if (dir != 0) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) shoulder.tryEmit(dir)
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onResume() {
        super.onResume()
        // An emulator may have been installed or updated while we were away.
        (application as BrambleApp).repo.notifyAppsChanged()
    }
}
