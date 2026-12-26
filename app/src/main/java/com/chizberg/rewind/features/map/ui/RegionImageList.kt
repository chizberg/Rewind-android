package com.chizberg.rewind.features.map.ui

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.chizberg.rewind.R
import com.chizberg.rewind.domain.GradientScheme
import com.chizberg.rewind.domain.ImageSorting
import com.chizberg.rewind.domain.ModelImage
import com.chizberg.rewind.features.imagelist.ui.EmptyList
import com.chizberg.rewind.features.imagelist.ui.EmptyListPlaceholder
import com.chizberg.rewind.features.imagelist.ui.ImageGrid
import com.chizberg.rewind.features.imagelist.ui.SortMenu
import com.chizberg.rewind.ui.LocalTabBarInset
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop

@Composable
fun RegionImageList(
    images: List<ModelImage>,
    sorting: ImageSorting,
    emptyResultCount: Int,
    placeholders: List<EmptyListPlaceholder>,
    @StringRes hint: Int?,
    scheme: GradientScheme,
    maxRange: IntRange,
    onImageClick: (ModelImage) -> Unit,
    cardBackground: () -> Color,
    state: LazyStaggeredGridState,
    topInset: Dp,
    emptyHeight: Dp?,
    modifier: Modifier = Modifier,
    titleTextStyle: TextStyle = MaterialTheme.typography.bodyLarge,
) {
    val currentSorting by rememberUpdatedState(sorting)
    LaunchedEffect(state) {
        snapshotFlow { currentSorting }
            .drop(1)
            .collectLatest { state.animateScrollToItem(0) }
    }
    val ids = remember(images) { images.mapTo(HashSet()) { it.cid } }
    val currentIds by rememberUpdatedState(ids)
    LaunchedEffect(state) {
        snapshotFlow { currentIds }
            .distinctUntilChanged()
            .drop(1)
            .collectLatest { state.animateScrollToItem(0) }
    }
    if (images.isEmpty()) {
        EmptyList(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(top = topInset)
                    .then(emptyHeight?.let { Modifier.height(it) } ?: Modifier.fillMaxHeight())
                    .wrapContentSize(),
            placeholders = placeholders,
            placeholderChange = emptyResultCount,
            hint = hint,
        )
    } else {
        ImageGrid(
            images = images,
            scheme = scheme,
            maxRange = maxRange,
            onImageClick = onImageClick,
            cardBackground = cardBackground,
            state = state,
            contentPadding = PaddingValues(top = topInset, bottom = LocalTabBarInset.current),
            padding = ListGridPadding,
            modifier = modifier,
            titleTextStyle = titleTextStyle,
        )
    }
}

@Composable
fun SortCapsule(
    isLoading: Boolean,
    sorting: ImageSorting,
    onSortingChange: (ImageSorting) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedVisibility(isLoading, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
            }
        }
        ControlsPanel {
            SortMenu(current = sorting, onSelect = onSortingChange)
        }
    }
}

@Composable
fun RegionImagesColumn(
    width: Dp,
    images: List<ModelImage>,
    isLoading: Boolean,
    sorting: ImageSorting,
    emptyResultCount: Int,
    placeholders: List<EmptyListPlaceholder>,
    @StringRes hint: Int?,
    scheme: GradientScheme,
    maxRange: IntRange,
    onImageClick: (ModelImage) -> Unit,
    onSortingChange: (ImageSorting) -> Unit,
    gridState: LazyStaggeredGridState,
    modifier: Modifier = Modifier,
) {
    val card = restingCardColor()
    Box(
        modifier
            .fillMaxHeight()
            .width(width)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start)),
    ) {
        RegionImageList(
            images = images,
            sorting = sorting,
            emptyResultCount = emptyResultCount,
            placeholders = placeholders,
            hint = hint,
            scheme = scheme,
            maxRange = maxRange,
            onImageClick = onImageClick,
            cardBackground = { card },
            state = gridState,
            topInset =
                WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + ListToolbarHeight,
            emptyHeight = null,
            modifier = Modifier.fillMaxSize(),
            titleTextStyle =
                MaterialTheme.typography.bodyLarge.copy(
                    hyphens = Hyphens.Auto,
                    localeList = LocaleList("ru"),
                ),
        )
        SortCapsule(
            isLoading = isLoading,
            sorting = sorting,
            onSortingChange = onSortingChange,
            modifier =
                Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                    .height(TopBarHeight)
                    .padding(end = TopBarPadding),
        )
    }
}

@Composable
fun SidebarHandle(
    fraction: Float,
    range: ClosedFloatingPointRange<Float>,
    onDrag: (Float) -> Unit,
    onDragStopped: () -> Unit,
    onResize: (Float) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(R.string.sidebar)
    Box(
        modifier
            .size(SidebarHandleWidth, SidebarHandleHeight)
            .draggable(
                state = rememberDraggableState(onDrag),
                orientation = Orientation.Horizontal,
                enabled = enabled,
                reverseDirection = LocalLayoutDirection.current == LayoutDirection.Rtl,
                onDragStopped = { onDragStopped() },
            ).semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(fraction, range)
                setProgress {
                    onResize(it.coerceIn(range))
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(width = 4.dp, height = 32.dp)
                .background(MaterialTheme.colorScheme.outline, CircleShape),
        )
    }
}

internal val SidebarHandleWidth = 48.dp
private val SidebarHandleHeight = 120.dp

@Composable
internal fun restingCardColor(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) LightCard else DarkCard

internal val ListGridPadding = 13.dp
internal val ListCapsulePadding = 15.dp
internal val ListToolbarHeight = 64.dp
private val LightCard = Color.White.copy(alpha = 0.6f)
private val DarkCard = Color.Black.copy(alpha = 0.3f)
