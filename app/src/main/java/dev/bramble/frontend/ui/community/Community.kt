// SPDX-FileCopyrightText: 2026 Bramble Project
// SPDX-License-Identifier: LicenseRef-PolyForm-Shield-1.0.0

package dev.bramble.frontend.ui.community

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.VolunteerActivism
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import dev.bramble.frontend.R
import dev.bramble.frontend.ui.components.FocusSurface
import dev.bramble.frontend.ui.theme.Bramble

/** The project's community and donation pages (the same ones the Lemon and CapyPS5 sites link). */
object Community {
    const val DISCORD = "https://discord.com/invite/PEE7Q5TVM5"
    const val KOFI = "https://ko-fi.com/LemonProject"
    const val BUY_ME_A_COFFEE = "https://buymeacoffee.com/ghael"
    const val WEBSITE = "https://bramble-hub.org"

    /** The reminder shows on every Nth time the user opens Bramble. */
    const val REMINDER_EVERY = 10

    fun open(context: Context, url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

private val DiscordBlurple = Color(0xFF5865F2)
private val KofiRed = Color(0xFFFF5E5B)
private val CoffeeYellow = Color(0xFFFFDD00)

@Composable
private fun LinkButton(
    label: String,
    icon: ImageVector,
    color: Color,
    content: Color,
    url: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    FocusSurface({ Community.open(context, url) }, modifier, shape = RoundedCornerShape(50), color = color, glow = Color.White) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(19.dp), tint = content)
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = content)
        }
    }
}

@Composable
fun DiscordButton(modifier: Modifier = Modifier) =
    LinkButton(stringResource(R.string.community_discord), Icons.Outlined.Forum, DiscordBlurple, Color.White, Community.DISCORD, modifier)

/** Bramble's website, in the language the site picks for the user. */
@Composable
fun WebsiteButton(modifier: Modifier = Modifier) =
    LinkButton("bramble-hub.org", Icons.Outlined.Language, Bramble.SurfaceHigher, Bramble.Text, Community.WEBSITE, modifier)

@Composable
fun KofiButton(modifier: Modifier = Modifier) =
    LinkButton("Ko-fi", Icons.Outlined.VolunteerActivism, KofiRed, Color.White, Community.KOFI, modifier)

@Composable
fun CoffeeButton(modifier: Modifier = Modifier) =
    LinkButton("Buy Me a Coffee", Icons.Outlined.Coffee, CoffeeYellow, Color(0xFF1A1300), Community.BUY_ME_A_COFFEE, modifier)

/** Discord, and apart from it the donation buttons. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CommunityCard(modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
            .background(Brush.linearGradient(listOf(DiscordBlurple.copy(alpha = 0.22f), Bramble.Surface)))
            .padding(20.dp),
    ) {
        Text(stringResource(R.string.community_title), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(R.string.community_body),
            style = MaterialTheme.typography.bodyMedium, color = Bramble.TextDim,
        )
        Spacer(Modifier.height(12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            DiscordButton()
            WebsiteButton()
        }
        Spacer(Modifier.height(18.dp))
        Text(stringResource(R.string.community_support_header), style = MaterialTheme.typography.labelSmall, color = Bramble.TextFaint)
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            KofiButton()
            CoffeeButton()
        }
    }
}

/** Shown every [Community.REMINDER_EVERY] opens. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SupportReminder(onDismiss: () -> Unit) {
    val first = remember { FocusRequester() }
    Dialog(onDismiss) {
        Column(
            Modifier.widthIn(max = 520.dp).fillMaxWidth().clip(MaterialTheme.shapes.large)
                // Opaque first: the gradient alone lets the screen behind show through the text.
                .background(Bramble.Surface)
                .background(Brush.verticalGradient(listOf(Bramble.BerryDeep.copy(alpha = 0.55f), Bramble.Surface)))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(84.dp))
            Text(stringResource(R.string.community_reminder_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.community_reminder_body),
                style = MaterialTheme.typography.bodyMedium, color = Bramble.TextDim, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(18.dp))
            DiscordButton(Modifier.focusRequester(first))
            Spacer(Modifier.height(12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                KofiButton()
                CoffeeButton()
            }
            Spacer(Modifier.height(8.dp))
            TextButton(onDismiss) { Text(stringResource(R.string.community_not_now),color = Bramble.TextDim) }
        }
    }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
}
