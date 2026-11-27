// SPDX-FileCopyrightText: 2026 Bramble Project
// SPDX-License-Identifier: LicenseRef-PolyForm-Shield-1.0.0

package dev.bramble.frontend.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape

object Bramble {
    val Bg = Color(0xFF0E0B14)
    val Surface = Color(0xFF17121F)
    val SurfaceHigh = Color(0xFF221A2E)
    val SurfaceHigher = Color(0xFF2D2339)
    val Outline = Color(0xFF3A2F48)

    /** The accent the user picked (Ajustes → Apariencia). State, so changing it repaints the app. */
    var accent by mutableStateOf(Color(0xFFD946EF))
    val Berry: Color get() = accent
    val BerryDeep: Color get() = Color(accent.red * 0.55f, accent.green * 0.55f, accent.blue * 0.55f)
    val Leaf = Color(0xFF4ADE80)
    val Text = Color(0xFFF5EEFA)
    val TextDim = Color(0xFFB4A8C2)
    val TextFaint = Color(0xFF7D7190)
    val Danger = Color(0xFFF87171)
}

private fun scheme() = darkColorScheme(
    primary = Bramble.Berry,
    onPrimary = Color.White,
    primaryContainer = Bramble.BerryDeep,
    onPrimaryContainer = Color.White,
    secondary = Bramble.Leaf,
    onSecondary = Color(0xFF052E14),
    secondaryContainer = Color(0xFF14532D),
    onSecondaryContainer = Color(0xFFDCFCE7),
    background = Bramble.Bg,
    onBackground = Bramble.Text,
    surface = Bramble.Surface,
    onSurface = Bramble.Text,
    surfaceVariant = Bramble.SurfaceHigh,
    onSurfaceVariant = Bramble.TextDim,
    surfaceContainerLowest = Bramble.Bg,
    surfaceContainerLow = Bramble.Surface,
    surfaceContainer = Bramble.Surface,
    surfaceContainerHigh = Bramble.SurfaceHigh,
    surfaceContainerHighest = Bramble.SurfaceHigher,
    outline = Bramble.Outline,
    outlineVariant = Bramble.Outline,
    error = Bramble.Danger,
)

private val type = Typography(
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Black, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp),
    bodyMedium = TextStyle(fontSize = 13.sp),
    bodySmall = TextStyle(fontSize = 12.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
    labelSmall = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
)

private val shapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
)

@Composable
fun BrambleTheme(accent: Long? = null, content: @Composable () -> Unit) {
    if (accent != null) Bramble.accent = Color(accent)
    MaterialTheme(colorScheme = scheme(), typography = type, shapes = shapes) {
        // No Surface at the root, so set the default text colour here.
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides Bramble.Text,
            content = content,
        )
    }
}
