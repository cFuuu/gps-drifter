package io.github.cfuuu.gpsdrifter.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import io.github.cfuuu.gpsdrifter.data.settings.ThemeMode

private fun c(rgb: Int) = Color(0xFF000000.toInt() or rgb)

private fun Palette.toLight(): ColorScheme = lightColorScheme(
    primary = c(primary), onPrimary = c(onPrimary),
    primaryContainer = c(primaryContainer), onPrimaryContainer = c(onPrimaryContainer),
    secondary = c(secondary), secondaryContainer = c(secondaryContainer), onSecondaryContainer = c(onSecondaryContainer),
    background = c(background), onBackground = c(onSurface),
    surface = c(surface), onSurface = c(onSurface), surfaceVariant = c(surfaceContainerHighest), onSurfaceVariant = c(onSurfaceVariant),
    surfaceTint = c(primary),
    surfaceContainerLowest = c(surfaceContainerLowest), surfaceContainerLow = c(surfaceContainerLow),
    surfaceContainer = c(surfaceContainer), surfaceContainerHigh = c(surfaceContainerHigh),
    surfaceContainerHighest = c(surfaceContainerHighest),
    outline = c(outline), outlineVariant = c(outlineVariant),
    error = c(error), onError = c(onError),
)

private fun Palette.toDark(): ColorScheme = darkColorScheme(
    primary = c(primary), onPrimary = c(onPrimary),
    primaryContainer = c(primaryContainer), onPrimaryContainer = c(onPrimaryContainer),
    secondary = c(secondary), secondaryContainer = c(secondaryContainer), onSecondaryContainer = c(onSecondaryContainer),
    background = c(background), onBackground = c(onSurface),
    surface = c(surface), onSurface = c(onSurface), surfaceVariant = c(surfaceContainerHighest), onSurfaceVariant = c(onSurfaceVariant),
    surfaceTint = c(primary),
    surfaceContainerLowest = c(surfaceContainerLowest), surfaceContainerLow = c(surfaceContainerLow),
    surfaceContainer = c(surfaceContainer), surfaceContainerHigh = c(surfaceContainerHigh),
    surfaceContainerHighest = c(surfaceContainerHighest),
    outline = c(outline), outlineVariant = c(outlineVariant),
    error = c(error), onError = c(onError),
)

/** True when the app should currently be drawn dark, given the user's choice and the system setting. */
@Composable
fun isAppDark(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun GpsDrifterTheme(dark: Boolean, content: @Composable () -> Unit) {
    val view = LocalView.current
    // Keep status and navigation bar icons readable when the user's choice differs from the system's.
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !dark
        controller.isAppearanceLightNavigationBars = !dark
    }
    MaterialTheme(colorScheme = if (dark) Palettes.DARK.toDark() else Palettes.LIGHT.toLight(), content = content)
}
