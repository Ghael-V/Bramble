// SPDX-FileCopyrightText: 2026 Bramble Project
// SPDX-License-Identifier: LicenseRef-PolyForm-Shield-1.0.0

package dev.bramble.frontend.data

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import java.util.Locale

/**
 * Text from the resources (`res/values` English, `res/values-es` Spanish; Android picks by the
 * user's language) for code that has no Compose context: the repository, the launcher, formatters.
 * Composables use `stringResource` instead.
 */
object Txt {
    private lateinit var app: Context

    fun init(context: Context) {
        app = context.applicationContext
    }

    fun get(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    fun plural(@PluralsRes id: Int, count: Int, vararg args: Any): String =
        app.resources.getQuantityString(id, count, *(if (args.isEmpty()) arrayOf<Any>(count) else args))

    val locale: Locale get() = app.resources.configuration.locales[0]
}
