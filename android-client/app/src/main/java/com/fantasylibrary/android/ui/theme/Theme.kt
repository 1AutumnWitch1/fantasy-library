package com.fantasylibrary.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.fantasylibrary.android.data.settings.ThemePreference

private val LibraryColorScheme = darkColorScheme(
    primary = Brass,
    onPrimary = WalnutDeep,
    primaryContainer = BrassDim,
    onPrimaryContainer = Parchment,
    secondary = InkGreenSoft,
    onSecondary = Parchment,
    secondaryContainer = InkGreen,
    onSecondaryContainer = Parchment,
    tertiary = ParchmentDim,
    onTertiary = WalnutDeep,
    background = WalnutDeep,
    onBackground = Parchment,
    surface = Walnut,
    onSurface = Parchment,
    surfaceVariant = WalnutLight,
    onSurfaceVariant = ParchmentSoft,
    surfaceContainer = Walnut,
    surfaceContainerHigh = WalnutLight,
    surfaceContainerHighest = WalnutLight,
    surfaceContainerLow = WalnutDeep,
    surfaceContainerLowest = WalnutDeep,
    outline = BrassDim,
    outlineVariant = WalnutEdge,
    error = DangerRose,
    onError = WalnutDeep,
    scrim = WalnutDeep,
)

private val LibraryShapes = Shapes(
    extraSmall = RoundedCornerShape(3.dp),
    small = RoundedCornerShape(5.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(18.dp),
)

val LocalLibraryDark = staticCompositionLocalOf { false }

private val LibraryLightScheme = lightColorScheme(
    primary = InkGreen, onPrimary = Parchment, secondary = InkGreenSoft, onSecondary = Parchment,
    background = Color(0xFFF0DEB6), onBackground = WalnutDeep,
    surface = Color(0xFFF9EAC9), onSurface = WalnutDeep, outline = BrassDim,
)

@Composable
fun LibraryTheme(preference: ThemePreference, content: @Composable () -> Unit) {
    val dark = when (preference) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }
    CompositionLocalProvider(LocalLibraryDark provides dark) {
        MaterialTheme(colorScheme = if (dark) LibraryColorScheme else LibraryLightScheme,
            typography = LibraryTypography, shapes = LibraryShapes, content = content)
    }
}
