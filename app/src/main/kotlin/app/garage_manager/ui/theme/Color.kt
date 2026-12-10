package app.garage_manager.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// "Garage" palette: near-black or warm-grey ground, one amber accent.
// Amber (#FFB020) is a FILL in both themes (primaryContainer, always with dark text on it). On light
// surfaces amber text is unreadable, so the light theme's `primary` (text, icons, outlines) is a darker bronze.

private val Amber = Color(0xFFFFB020)
private val Ink = Color(0xFF15171A)

internal val DarkColors = darkColorScheme(
    primary = Amber,
    onPrimary = Color(0xFF0E0F11),
    primaryContainer = Amber,
    onPrimaryContainer = Color(0xFF0E0F11),
    inversePrimary = Color(0xFF9A5B00),
    secondary = Color(0xFFC2C7CF),
    onSecondary = Color(0xFF1C1F23),
    secondaryContainer = Color(0xFF3A2E14),
    onSecondaryContainer = Color(0xFFFFDDA6),
    tertiary = Color(0xFF9CCBFF),
    onTertiary = Color(0xFF0E0F11),
    tertiaryContainer = Color(0xFF1F3A57),
    onTertiaryContainer = Color(0xFFD1E4FF),
    background = Color(0xFF0E0F11),
    onBackground = Color(0xFFF2F2F2),
    surface = Color(0xFF0E0F11),
    onSurface = Color(0xFFF2F2F2),
    surfaceVariant = Color(0xFF1C1F23),
    onSurfaceVariant = Color(0xFFA3A8B0),
    surfaceTint = Color(0xFF0E0F11),
    surfaceBright = Color(0xFF2A2E34),
    surfaceDim = Color(0xFF0E0F11),
    surfaceContainerLowest = Color(0xFF0A0B0C),
    surfaceContainerLow = Color(0xFF131517),
    surfaceContainer = Color(0xFF17191C),
    surfaceContainerHigh = Color(0xFF1C1F23),
    surfaceContainerHighest = Color(0xFF23262B),
    inverseSurface = Color(0xFFF2F2F2),
    inverseOnSurface = Ink,
    outline = Color(0xFF7A7F86),
    outlineVariant = Color(0xFF2A2E34),
    error = Color(0xFFFF8A7A),
    onError = Color(0xFF0E0F11),
    errorContainer = Color(0xFF5C1A12),
    onErrorContainer = Color(0xFFFFDAD5),
    scrim = Color.Black,
)

internal val LightColors = lightColorScheme(
    primary = Color(0xFF9A5B00),
    onPrimary = Color.White,
    primaryContainer = Amber,
    onPrimaryContainer = Ink,
    inversePrimary = Amber,
    secondary = Color(0xFF5A5F66),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE7BF),
    onSecondaryContainer = Color(0xFF3A2500),
    tertiary = Color(0xFF1F5F99),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD1E4FF),
    onTertiaryContainer = Color(0xFF001D36),
    background = Color(0xFFF2F1EE),
    onBackground = Ink,
    surface = Color(0xFFF2F1EE),
    onSurface = Ink,
    surfaceVariant = Color(0xFFE6E4DF),
    onSurfaceVariant = Color(0xFF5A5F66),
    surfaceTint = Color(0xFFF2F1EE),
    surfaceBright = Color.White,
    surfaceDim = Color(0xFFDCDAD5),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8F7F5),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFECEAE6),
    surfaceContainerHighest = Color(0xFFE6E4DF),
    inverseSurface = Ink,
    inverseOnSurface = Color(0xFFF2F1EE),
    outline = Color(0xFF7A7F86),
    outlineVariant = Color(0xFFD9D7D2),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD5),
    onErrorContainer = Color(0xFF410E0B),
    scrim = Color.Black,
)
