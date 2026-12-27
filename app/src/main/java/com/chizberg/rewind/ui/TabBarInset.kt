package com.chizberg.rewind.ui

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val LocalTabBarInset = compositionLocalOf { 0.dp }

data class TabBarSide(
    val width: Dp = 0.dp,
    val bottom: Dp = 0.dp,
)

val LocalTabBarSide = compositionLocalOf { TabBarSide() }
