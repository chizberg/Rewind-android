package com.chizberg.rewind.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/** Hides the status bar while [hidden]; a swipe from the edge brings it back transiently, and
 *  leaving the composition always restores it. */
@Composable
fun HideStatusBar(hidden: Boolean = true) {
    val window = LocalActivity.current?.window
    val view = LocalView.current
    DisposableEffect(window, view, hidden) {
        val insets = window?.let { WindowCompat.getInsetsController(it, view) }
        insets?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hidden) {
            insets?.hide(WindowInsetsCompat.Type.statusBars())
        } else {
            insets?.show(WindowInsetsCompat.Type.statusBars())
        }
        onDispose { insets?.show(WindowInsetsCompat.Type.statusBars()) }
    }
}
