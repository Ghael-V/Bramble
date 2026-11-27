// SPDX-FileCopyrightText: 2026 Bramble Project
// SPDX-License-Identifier: LicenseRef-PolyForm-Shield-1.0.0

package dev.bramble.frontend.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.bramble.frontend.data.Emulator
import dev.bramble.frontend.data.Game
import dev.bramble.frontend.data.GameMeta
import dev.bramble.frontend.data.Platform
import dev.bramble.frontend.data.Txt
import dev.bramble.frontend.R
import dev.bramble.frontend.launch.Apps
import dev.bramble.frontend.ui.theme.Bramble
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

fun Long.argb() = Color(this)

// --- Focus -------------------------------------------------------------------------------------

/**
 * A clickable surface that grows and glows when focused, so the whole app works with a gamepad
 * (D-pad moves focus, A clicks, B goes back).
 */
@Composable
fun FocusSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.medium,
    glow: Color = Bramble.Berry,
    focusScale: Float = 1.05f,
    color: Color = Bramble.Surface,
    outline: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) focusScale else 1f, spring(stiffness = 600f), label = "focus")
    Box(
        modifier
            .scale(scale)
            .clip(shape)
            .background(color)
            .border(
                if (focused) 3.dp else 1.dp,
                when { focused -> glow; outline -> Color.White.copy(alpha = 0.06f); else -> Color.Transparent },
                shape,
            )
            .clickable(interactionSource = source, indication = androidx.compose.foundation.LocalIndication.current, onClick = onClick),
        content = content,
    )
}

// --- Images ------------------------------------------------------------------------------------

object Images {
    private val cache = object : LruCache<String, ImageBitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    fun cached(uri: String): ImageBitmap? = cache.get(uri)

    suspend fun load(context: Context, uri: String, maxPx: Int = 512): ImageBitmap? {
        cache.get(uri)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val u = Uri.parse(uri)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= maxPx && bounds.outHeight / (sample * 2) >= maxPx) sample *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                context.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, opts) }
                    ?.asImageBitmap()
            }.getOrNull()?.also { cache.put(uri, it) }
        }
    }
}

@Composable
fun rememberImage(uri: String?, maxPx: Int = 512): ImageBitmap? {
    val context = LocalContext.current
    val img by produceState(uri?.let { Images.cached(it) }, uri) {
        value = uri?.let { Images.load(context, it, maxPx) }
    }
    return img
}

/** The game's cover: custom image, then the icon found next to it, then generated art. */
@Composable
fun Cover(game: Game, platform: Platform?, meta: GameMeta, title: String, modifier: Modifier = Modifier, showTitle: Boolean = true) {
    val img = rememberImage(meta.customCover ?: game.iconUri)
    val color = platform?.color?.argb() ?: Bramble.Berry
    Box(modifier) {
        if (img != null) {
            Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            GeneratedArt(color, platform?.shortName ?: "", title, showTitle)
        }
        game.tag?.let {
            Text(
                it,
                Modifier.align(Alignment.TopEnd).padding(6.dp).clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.65f)).padding(horizontal = 6.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall, color = Color.White,
            )
        }
        if (meta.favorite) {
            Icon(
                Icons.Filled.Favorite, null,
                Modifier.align(Alignment.TopStart).padding(6.dp).size(18.dp)
                    .background(Color.Black.copy(alpha = 0.5f), CircleShape).padding(3.dp),
                tint = Bramble.Berry,
            )
        }
    }
}

@Composable
private fun GeneratedArt(color: Color, system: String, title: String, showTitle: Boolean) {
    Box(
        Modifier.fillMaxSize().background(
            Brush.linearGradient(listOf(color, color.copy(alpha = 0.55f).compositeOver(Bramble.BerryDeep), Bramble.Bg), Offset.Zero, Offset.Infinite),
        ),
    ) {
        // Soft rings, so covers without art still look designed.
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension
            drawCircle(Color.White.copy(alpha = 0.10f), r * 0.55f, Offset(size.width * 0.95f, size.height * 0.05f), style = androidx.compose.ui.graphics.drawscope.Stroke(r * 0.08f))
            drawCircle(Color.White.copy(alpha = 0.06f), r * 0.35f, Offset(size.width * 0.95f, size.height * 0.05f), style = androidx.compose.ui.graphics.drawscope.Stroke(r * 0.05f))
        }
        Text(
            system.uppercase(),
            Modifier.align(Alignment.TopStart).padding(10.dp),
            style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f),
        )
        if (showTitle) {
            Text(
                title,
                Modifier.align(Alignment.BottomStart).padding(10.dp),
                color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp, lineHeight = 17.sp,
                maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun Color.compositeOver(bg: Color): Color {
    val a = alpha
    return Color(red * a + bg.red * (1 - a), green * a + bg.green * (1 - a), blue * a + bg.blue * (1 - a), 1f)
}

@Composable
fun GameCard(
    game: Game,
    platform: Platform?,
    meta: GameMeta,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp? = 124.dp,
) {
    Column(if (width != null) modifier.width(width) else modifier) {
        FocusSurface(onClick, Modifier.fillMaxWidth().aspectRatio(1f), glow = platform?.color?.argb() ?: Bramble.Berry) {
            Cover(game, platform, meta, title, Modifier.fillMaxSize(), showTitle = game.iconUri == null && meta.customCover == null)
        }
        Spacer(Modifier.height(6.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(platform?.shortName ?: "", style = MaterialTheme.typography.bodySmall, color = Bramble.TextFaint, maxLines = 1)
    }
}

// --- Small pieces ------------------------------------------------------------------------------

@Composable
fun SystemDot(color: Color, modifier: Modifier = Modifier, size: Dp = 8.dp) {
    Box(modifier.size(size).clip(CircleShape).background(color))
}

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.16f)).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        SystemDot(color, size = 6.dp)
        Text(text, style = MaterialTheme.typography.labelMedium, color = color.lighten())
    }
}

fun Color.lighten(f: Float = 0.35f) = Color(red + (1 - red) * f, green + (1 - green) * f, blue + (1 - blue) * f, alpha)

@Composable
fun EmulatorIcon(emu: Emulator, apps: Apps, pkg: String?, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    val icon = remember(pkg) { pkg?.let { apps.icon(it) } }
    Box(modifier.size(size).clip(RoundedCornerShape(size / 4)).background(emu.color.argb().copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
        if (icon != null) {
            Image(icon, null, Modifier.fillMaxSize())
        } else {
            Text(emu.name.take(1).uppercase(), color = emu.color.argb().lighten(), fontWeight = FontWeight.Black, fontSize = (size.value * 0.45f).sp)
        }
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, subtitle: String? = null, trailing: @Composable (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Bramble.TextFaint) }
        }
        trailing?.invoke()
    }
}

fun formatSize(bytes: Long): String = when {
    bytes <= 0 -> "—"
    bytes < 1024L * 1024 -> String.format(Txt.locale, "%.0f KB", bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> String.format(Txt.locale, "%.1f MB", bytes / (1024.0 * 1024))
    else -> String.format(Txt.locale, "%.2f GB", bytes / (1024.0 * 1024 * 1024))
}

fun formatWhen(time: Long): String {
    if (time <= 0) return Txt.get(R.string.when_never)
    val diff = System.currentTimeMillis() - time
    val min = diff / 60_000
    return when {
        min < 1 -> Txt.get(R.string.when_now)
        min < 60 -> Txt.get(R.string.when_minutes, min)
        min < 60 * 24 -> Txt.get(R.string.when_hours, min / 60)
        min < 60 * 24 * 7 -> Txt.plural(R.plurals.when_days, (min / (60 * 24)).toInt())
        else -> DateFormat.getDateInstance(DateFormat.MEDIUM, Txt.locale).format(Date(time))
    }
}
