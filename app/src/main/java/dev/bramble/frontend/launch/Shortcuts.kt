// SPDX-FileCopyrightText: 2026 Bramble Project
// SPDX-License-Identifier: LicenseRef-PolyForm-Shield-1.0.0

package dev.bramble.frontend.launch

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import dev.bramble.frontend.MainActivity
import dev.bramble.frontend.data.Game
import dev.bramble.frontend.data.Repository

/**
 * Home-screen shortcuts that open a game straight away: pinned ones ("Acceso directo" in the game's
 * detail) and the recent games Android shows on a long press of Bramble's icon.
 */
object Shortcuts {
    const val ACTION_PLAY = "dev.bramble.frontend.PLAY"
    const val EXTRA_GAME = "game_id"
    private const val ICON_PX = 192

    /** Asks the launcher to pin [game]; returns what to tell the user. */
    fun pin(context: Context, repo: Repository, game: Game): String {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
            return context.getString(dev.bramble.frontend.R.string.shortcut_unsupported)
        }
        return if (ShortcutManagerCompat.requestPinShortcut(context, build(context, repo, game), null)) {
            context.getString(dev.bramble.frontend.R.string.shortcut_confirm)
        } else {
            context.getString(dev.bramble.frontend.R.string.shortcut_failed)
        }
    }

    /** Adds [game] to the recent ones on Bramble's icon (Android keeps the newest few). */
    fun pushRecent(context: Context, repo: Repository, game: Game) {
        runCatching { ShortcutManagerCompat.pushDynamicShortcut(context, build(context, repo, game)) }
    }

    private fun build(context: Context, repo: Repository, game: Game): ShortcutInfoCompat {
        val head = repo.headOf(game)
        val title = repo.displayTitle(head)
        val intent = Intent(context, MainActivity::class.java)
            .setAction(ACTION_PLAY)
            .putExtra(EXTRA_GAME, head.id)
        return ShortcutInfoCompat.Builder(context, "game-" + head.id.hashCode().toUInt().toString(16))
            .setShortLabel(title.take(24))
            .setLongLabel(title.take(60))
            .setIcon(IconCompat.createWithBitmap(icon(context, repo, head, title)))
            .setIntent(intent)
            .build()
    }

    /** The game's cover, or a tile in its system's colour with its initials. */
    private fun icon(context: Context, repo: Repository, game: Game, title: String): Bitmap {
        val uri = repo.meta(game.id).customCover ?: game.iconUri
        uri?.let { decode(context, it) }?.let { return roundSquare(it) }
        val color = repo.platforms.value.firstOrNull { it.id == game.platformId }?.color?.toInt() ?: 0xFFD946EF.toInt()
        val bmp = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, ICON_PX.toFloat(), ICON_PX.toFloat(), color, 0xFF1A1024.toInt(), Shader.TileMode.CLAMP)
        }
        c.drawRoundRect(RectF(0f, 0f, ICON_PX.toFloat(), ICON_PX.toFloat()), 40f, 40f, p)
        val initials = title.split(' ', ':', '-').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = 0xFFFFFFFF.toInt(); textSize = 84f; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER
        }
        c.drawText(initials, ICON_PX / 2f, ICON_PX / 2f - (text.descent() + text.ascent()) / 2, text)
        return bmp
    }

    private fun decode(context: Context, uri: String): Bitmap? = runCatching {
        val u = Uri.parse(uri)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= ICON_PX) sample *= 2
        context.contentResolver.openInputStream(u)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        }
    }.getOrNull()

    private fun roundSquare(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.BitmapShader(
                Bitmap.createScaledBitmap(src, ICON_PX, ICON_PX, true), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP,
            )
        }
        c.drawRoundRect(RectF(0f, 0f, ICON_PX.toFloat(), ICON_PX.toFloat()), 40f, 40f, p)
        return out
    }
}
