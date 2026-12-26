package com.chizberg.rewind.features.map

const val SHEET_NORMAL_HEIGHT = 235.5f
const val SHEET_MINIMIZED_HEIGHT = 58f
private const val SHEET_NORMAL_FRACTION = 0.47f

fun sheetNormalHeight(containerHeight: Float): Float =
    minOf(SHEET_NORMAL_HEIGHT, containerHeight * SHEET_NORMAL_FRACTION)

fun sheetNormalTop(containerHeight: Float): Float =
    containerHeight - sheetNormalHeight(containerHeight)

enum class SheetDetent { Minimized, Normal, Fullscreen }

enum class ToolbarKind { Map, Sheet }

enum class PreviewsLayout { Sheet, Sidebar }

enum class SidebarVisibility { Shown, Hidden }

enum class ListPosition { Top, Scrolled }

data class SidebarState(
    val widthFraction: Float = 0.35f,
    val visibility: SidebarVisibility = SidebarVisibility.Shown,
)

data class MapInsets(
    val start: Float = 0f,
    val bottom: Float = SHEET_NORMAL_HEIGHT,
)
