// SPDX-FileCopyrightText: 2026 Bramble Project
// SPDX-License-Identifier: LicenseRef-PolyForm-Shield-1.0.0

package dev.bramble.frontend

import android.app.Application
import dev.bramble.frontend.data.Repository

class BrambleApp : Application() {
    lateinit var repo: Repository
        private set

    override fun onCreate() {
        super.onCreate()
        dev.bramble.frontend.data.Txt.init(this)
        repo = Repository(this)
    }
}
