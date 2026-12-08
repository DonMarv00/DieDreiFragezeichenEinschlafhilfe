package de.msdevs.einschlafhilfe.ui


import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import de.msdevs.einschlafhilfe.R

@Composable
fun AppThemeNoToolbar(content: @Composable () -> Unit) {
    val onDark   = Color(0xFFFFFFFF)
    val primary  = colorResource(R.color.colorPrimary) // #004C6D
    val darkGrey = colorResource(R.color.black)

    val colorScheme = darkColorScheme(
        primary = primary,
        onPrimary = onDark,
        primaryContainer = primary,
        onPrimaryContainer = onDark,
        inversePrimary = primary,

        secondary = primary,
        onSecondary = onDark,
        secondaryContainer = primary,
        onSecondaryContainer = onDark,

        tertiary = primary,
        onTertiary = onDark,
        tertiaryContainer = primary,
        onTertiaryContainer = onDark,

        background = darkGrey,
        onBackground = onDark,

        surface = darkGrey,
        onSurface = onDark,
        surfaceVariant = Color(0xFF1E1E1E),
        onSurfaceVariant = Color(0xFFCCCCCC),
        surfaceTint = primary,

        surfaceBright = Color(0xFF1E1E1E),
        surfaceDim = darkGrey,
        surfaceContainerLowest = darkGrey,
        surfaceContainerLow = darkGrey,
        surfaceContainer = darkGrey,
        surfaceContainerHigh = Color(0xFF141414),
        surfaceContainerHighest = Color(0xFF1A1A1A),

        inverseSurface = onDark,
        inverseOnSurface = darkGrey,

        error = Color(0xFFFF5252),
        onError = Color(0xFF000000),
        errorContainer = Color(0xFFB00020),
        onErrorContainer = onDark,

        outline = Color(0xFF3A3A3A),
        outlineVariant = Color(0xFF2A2A2A),
        scrim = Color(0xFF000000)
    )

    MaterialTheme(colorScheme = colorScheme, content = content)
}