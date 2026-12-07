package com.example.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.example.data.preferences.AppColorTheme

@Composable
fun DocMindTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    colorTheme: AppColorTheme = AppColorTheme.DOCMIND,
    content: @Composable () -> Unit,
) {
    val swissPalette = swissPaletteFor(colorTheme = colorTheme, dark = darkTheme)
    val baseScheme = colorSchemeFor(colorTheme, darkTheme)

    // Preserve the Swiss Archival paper & ink surfaces out of the box on DOCMIND;
    // when dynamicColor is active on other configurations, blend wallpaper primary while
    // keeping archival canvas/paper/hairline harmony.
    val colorScheme = when {
        dynamicColor && colorTheme != AppColorTheme.DOCMIND && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            val dyn = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            baseScheme.copy(
                primary = dyn.primary,
                onPrimary = dyn.onPrimary,
                primaryContainer = dyn.primaryContainer,
                onPrimaryContainer = dyn.onPrimaryContainer,
            )
        }
        else -> baseScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(
        LocalSpacing provides Spacing(),
        LocalSwissPalette provides swissPalette
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = Shapes,
            content = content
        )
    }
}
