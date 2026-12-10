package app.garage_manager.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A [Panel] whose rows are separate lazy items, so a long list (years of fill-ups) only composes the rows on screen.
 * Each row is one segment of the panel: the first has the top corners, the last the bottom ones, and the border
 * between two rows doubles as the divider.
 */
fun <T> LazyListScope.panelItems(
    items: List<T>,
    key: (T) -> Any,
    /** The list's spacing between items (its `Arrangement.spacedBy`), taken back so the segments touch. */
    listSpacing: Dp = 12.dp,
    row: @Composable (T) -> Unit,
) {
    // Keys must be unique in a lazy list: should two rows ever share one, fall back to positions rather than crash.
    val keys = items.map(key)
    val unique = keys.toSet().size == keys.size
    itemsIndexed(items, key = { index, _ -> if (unique) keys[index] else index }) { index, item ->
        PanelSegment(first = index == 0, last = index == items.lastIndex, listSpacing) { row(item) }
    }
}

@Composable
private fun PanelSegment(first: Boolean, last: Boolean, listSpacing: Dp, content: @Composable () -> Unit) {
    val none = CornerSize(0)
    val large = MaterialTheme.shapes.large
    val shape = large.copy(
        topStart = if (first) large.topStart else none,
        topEnd = if (first) large.topEnd else none,
        bottomStart = if (last) large.bottomStart else none,
        bottomEnd = if (last) large.bottomEnd else none,
    )
    val border = 1.dp
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(border, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().then(
            if (last) {
                Modifier
            } else {
                // Report less height than drawn: the list's spacing and the border's width, so the next row starts on
                // this row's bottom border and the two borders draw as one line.
                Modifier.layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    val overlap = listSpacing.roundToPx() + border.roundToPx()
                    layout(placeable.width, (placeable.height - overlap).coerceAtLeast(0)) { placeable.place(0, 0) }
                }
            },
        ),
        content = content,
    )
}
