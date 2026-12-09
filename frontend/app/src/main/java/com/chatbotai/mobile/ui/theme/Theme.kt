package com.chatbotai.mobile.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

enum class ThemeMode { Light, Dark, System }

private val LightScheme = lightColorScheme(
    primary = Azure,
    onPrimary = OnAzure,
    secondary = AzureDeep,
    onSecondary = PaperWhite,
    background = SkyCanvas,
    onBackground = InkNavy,
    surface = PaperWhite,
    onSurface = InkNavy,
    surfaceVariant = AzureWash,
    onSurfaceVariant = SlateMuted,
    outline = Hairline,
    outlineVariant = Hairline,
    error = ClayError,
    onError = PaperWhite,
)

private val DarkScheme = darkColorScheme(
    primary = Azure,
    onPrimary = OnAzure,
    secondary = SkyAccent,
    onSecondary = NightCanvas,
    background = NightCanvas,
    onBackground = NightInk,
    surface = NightSurface,
    onSurface = NightInk,
    surfaceVariant = NightWash,
    onSurfaceVariant = NightMuted,
    outline = NightHairline,
    outlineVariant = NightHairline,
    error = ClayError,
    onError = NightInk,
)

@Composable
fun NetbotTheme(
    themeMode: ThemeMode = ThemeMode.System,
    content: @Composable () -> Unit,
) {
    val isDark = when (themeMode) {
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
        ThemeMode.System -> isSystemInDarkTheme()
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !isDark
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !isDark
        }
    }

    MaterialTheme(
        colorScheme = if (isDark) DarkScheme else LightScheme,
        typography = AppTypography,
        content = content,
    )
}
