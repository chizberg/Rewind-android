package com.chizberg.rewind.ui

import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection

@Composable
fun verticalHingeStart(): Dp? {
    val width = LocalWindowInfo.current.containerSize.width
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val center =
        currentWindowAdaptiveInfo()
            .windowPosture.hingeList
            .firstOrNull { it.isVertical && !it.isFlat }
            ?.bounds
            ?.center
            ?.x ?: return null
    return with(LocalDensity.current) { (if (rtl) width - center else center).toDp() }
}
