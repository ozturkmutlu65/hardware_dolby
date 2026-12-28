/*
 * SPDX-FileCopyrightText: 2026 Mutlu
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.aura.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.android.aura.data.Settings

// Fallback palette without dynamic color: violet on near black
private val DarkColors = darkColorScheme(
    primary = Color(0xFFB9A7FF),
    onPrimary = Color(0xFF24115C),
    primaryContainer = Color(0xFF3B2A7A),
    onPrimaryContainer = Color(0xFFE6DEFF),
    secondary = Color(0xFFCAC3DC),
    onSecondary = Color(0xFF322E41),
    secondaryContainer = Color(0xFF494458),
    onSecondaryContainer = Color(0xFFE7DFF8),
    tertiary = Color(0xFF7FD6E8),
    background = Color(0xFF121212),
    onBackground = Color(0xFFE6E1E9),
    surface = Color(0xFF121212),
    onSurface = Color(0xFFE6E1E9),
    surfaceVariant = Color(0xFF2A2730),
    onSurfaceVariant = Color(0xFFCAC4CF),
    surfaceContainerLowest = Color(0xFF0C0C0C),
    surfaceContainerLow = Color(0xFF181818),
    surfaceContainer = Color(0xFF1E1E1E),
    surfaceContainerHigh = Color(0xFF282828),
    surfaceContainerHighest = Color(0xFF333333),
    outline = Color(0xFF948F99),
    outlineVariant = Color(0xFF49454E),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF5B46B0),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE6DEFF),
    onPrimaryContainer = Color(0xFF1A0063),
    secondary = Color(0xFF605B71),
    secondaryContainer = Color(0xFFE7DFF8),
    background = Color(0xFFFDF8FF),
    surface = Color(0xFFFDF8FF),
)

private val AuraTypography = Typography().let { base ->
    base.copy(
        displayMedium = base.displayMedium.copy(fontWeight = FontWeight.Bold),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    )
}

/**
 * Whether the app should be dark with these settings.
 */
@Composable
fun Settings.Values.isDark(): Boolean = when (themeMode) {
    Settings.ThemeMode.SYSTEM -> isSystemInDarkTheme()
    Settings.ThemeMode.DARK -> true
    Settings.ThemeMode.LIGHT -> false
}

@Composable
fun AuraTheme(
    settings: Settings.Values,
    content: @Composable () -> Unit,
) {
    val dark = settings.isDark()
    val context = LocalContext.current

    val base: ColorScheme = when {
        settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> when (dark) {
            true -> dynamicDarkColorScheme(context)
            false -> dynamicLightColorScheme(context)
        }

        dark -> DarkColors
        else -> LightColors
    }

    val colorScheme = when (dark && settings.pureBlack) {
        true -> base.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF0A0A0A),
        )

        false -> base
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AuraTypography,
        content = content,
    )
}
