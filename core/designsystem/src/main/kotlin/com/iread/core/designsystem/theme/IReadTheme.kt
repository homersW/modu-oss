package com.iread.core.designsystem.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Window
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.iread.core.designsystem.token.DarkIReadPalette
import com.iread.core.designsystem.token.IReadRawColor
import com.iread.core.designsystem.token.IReadShapes
import com.iread.core.designsystem.token.IReadTypography
import com.iread.core.designsystem.token.LightIReadPalette
import com.iread.core.designsystem.token.LocalIReadPalette

private val LightScheme = lightColorScheme(
    primary = IReadRawColor.Brand,
    onPrimary = Color.White,
    primaryContainer = IReadRawColor.BrandSoft,
    onPrimaryContainer = IReadRawColor.Brand,
    secondary = IReadRawColor.Brand,
    onSecondary = Color.White,

    secondaryContainer = IReadRawColor.BrandSoft,
    onSecondaryContainer = IReadRawColor.Brand,
    background = IReadRawColor.AppBackground,
    onBackground = IReadRawColor.TextPrimary,
    surface = IReadRawColor.ContentCard,
    onSurface = IReadRawColor.TextPrimary,
    surfaceVariant = IReadRawColor.AppBackground,
    onSurfaceVariant = IReadRawColor.TextSecondary,
    outline = IReadRawColor.Divider,
    outlineVariant = IReadRawColor.Divider,

    error = IReadRawColor.Danger,
    onError = Color.White,
    errorContainer = Color(0xFFFBE9E6),
    onErrorContainer = Color(0xFF8C3329),

    surfaceContainerLowest = IReadRawColor.ContentCard,
    surfaceContainerLow = IReadRawColor.ContentCard,
    surfaceContainer = IReadRawColor.ContentCard,
    surfaceContainerHigh = IReadRawColor.ContentCard,
    surfaceContainerHighest = IReadRawColor.ContentCard,
)

private val DarkScheme = darkColorScheme(
    primary = IReadRawColor.Brand,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3A2A1D),
    onPrimaryContainer = Color(0xFFFFD9BC),
    secondary = IReadRawColor.Brand,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF3A2A1D),
    onSecondaryContainer = Color(0xFFFFD9BC),
    background = DarkIReadPalette.appBackground,
    onBackground = DarkIReadPalette.textPrimary,
    surface = DarkIReadPalette.contentCard,
    onSurface = DarkIReadPalette.textPrimary,
    surfaceVariant = Color(0xFF24252A),
    onSurfaceVariant = DarkIReadPalette.textSecondary,
    outline = DarkIReadPalette.divider,
    outlineVariant = DarkIReadPalette.divider,
    error = IReadRawColor.DangerNight,
    onError = Color(0xFF2C2D31),
    errorContainer = Color(0xFF4A2B26),
    onErrorContainer = Color(0xFFFFDAD4),
    surfaceContainerLowest = Color(0xFF1B1C1F),
    surfaceContainerLow = Color(0xFF28292D),
    surfaceContainer = DarkIReadPalette.contentCard,
    surfaceContainerHigh = Color(0xFF34353B),
    surfaceContainerHighest = Color(0xFF3A3B40),
)

@Composable
fun IReadTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) DarkIReadPalette else LightIReadPalette
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivityWindow() ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {

                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalIReadPalette provides palette) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkScheme else LightScheme,
            typography = IReadTypography,

            shapes = IReadShapes,
            content = content,
        )
    }
}

private fun Context.findActivityWindow(): Window? {
    var context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context.window
        context = context.baseContext
    }
    return null
}
