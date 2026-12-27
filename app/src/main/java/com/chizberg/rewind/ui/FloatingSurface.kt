package com.chizberg.rewind.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

@Composable
fun FloatingSurface(
    shape: Shape,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = floatingBorder(),
        content = content,
    )
}

@Composable
fun FloatingSurface(
    onClick: () -> Unit,
    shape: Shape,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = floatingBorder(),
        content = content,
    )
}

@Composable
fun floatingBorder() =
    BorderStroke(
        Hairline,
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = HAIRLINE_ALPHA),
    )

// The one outline the chrome uses — panels and thumbs alike — instead of the canon's elevation
// level 2 (see [ControlsPanel]); nothing here carries a shadow now, so nothing needs a second one
// either. `outlineVariant` is already M3's quietest outline, and at full strength it still drew the
// eye over a busy map, so it runs at half: enough to state an edge, not enough to be read as one
// more thing on screen.
private val Hairline = 1.dp
private const val HAIRLINE_ALPHA = 0.5f
