package app.garage_manager.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box
import app.garage_manager.R
import app.garage_manager.core.settings.ThemeMode
import app.garage_manager.core.settings.UnitSystem

/** Theme pills (System / Light / Dark), as in docs/APP_STANDARDS.md. One tap applies the mode. */
@Composable
fun ThemeModeSelector(selected: ThemeMode, onSelect: (ThemeMode) -> Unit, modifier: Modifier = Modifier) =
    PillSelector(ThemeMode.entries, selected, { it.label }, onSelect, modifier)

/** Unit pills (Metric / US), in the same style as the theme. */
@Composable
fun UnitSystemSelector(selected: UnitSystem, onSelect: (UnitSystem) -> Unit, modifier: Modifier = Modifier) =
    PillSelector(UnitSystem.entries, selected, { if (it == UnitSystem.US) R.string.units_us else R.string.units_metric }, onSelect, modifier)

/** A row of equal pills, one selected. One tap applies the choice. */
@Composable
private fun <T> PillSelector(
    options: List<T>,
    selected: T,
    label: (T) -> Int,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            val colors = MaterialTheme.colorScheme
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (isSelected) colors.secondaryContainer else colors.surface,
                contentColor = if (isSelected) colors.primary else colors.onSurface,
                // Selected also gets a thicker border and bold text, so colour is not the only cue.
                border = BorderStroke(
                    if (isSelected) 2.dp else 1.dp,
                    if (isSelected) colors.primary else colors.outlineVariant,
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp)
                    .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(option) }),
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(
                        stringResource(label(option)),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

private val ThemeMode.label: Int
    get() = when (this) {
        ThemeMode.SYSTEM -> R.string.theme_system
        ThemeMode.LIGHT -> R.string.theme_light
        ThemeMode.DARK -> R.string.theme_dark
    }
