package app.garage_manager.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import app.garage_manager.core.settings.ThemeMode

internal val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(20.dp),
)

/** Whether [mode] resolves to the dark theme right now. */
@Composable
fun ThemeMode.isDarkNow(): Boolean = isDark(isSystemInDarkTheme())

/** App-wide Material 3 theme ("Garage": dark and light). Dark applies for [ThemeMode.DARK], or [ThemeMode.SYSTEM] on a dark system. */
@Composable
fun AppTheme(mode: ThemeMode = ThemeMode.DEFAULT, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (mode.isDarkNow()) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
