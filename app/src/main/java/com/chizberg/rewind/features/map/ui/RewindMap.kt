package com.chizberg.rewind.features.map.ui

import android.graphics.Point
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.ImageLoader
import com.chizberg.rewind.R
import com.chizberg.rewind.core.redux.Reducer
import com.chizberg.rewind.domain.Coordinate
import com.chizberg.rewind.domain.GradientScheme
import com.chizberg.rewind.domain.ImageSorting
import com.chizberg.rewind.domain.ModelImage
import com.chizberg.rewind.domain.ModelLocalCluster
import com.chizberg.rewind.domain.Region
import com.chizberg.rewind.domain.Span
import com.chizberg.rewind.domain.zoom
import com.chizberg.rewind.features.imagelist.ui.EmptyListPlaceholder
import com.chizberg.rewind.features.map.AnnotationValue
import com.chizberg.rewind.features.map.CameraFocus
import com.chizberg.rewind.features.map.ListPosition
import com.chizberg.rewind.features.map.MapAction
import com.chizberg.rewind.features.map.MapAction.External.Ui.Sidebar
import com.chizberg.rewind.features.map.MapInsets
import com.chizberg.rewind.features.map.MapState
import com.chizberg.rewind.features.map.Mercator
import com.chizberg.rewind.features.map.PreviewsLayout
import com.chizberg.rewind.features.map.SidebarVisibility
import com.chizberg.rewind.features.map.ToolbarKind
import com.chizberg.rewind.features.map.coordinate
import com.chizberg.rewind.ui.LocalTabBarInset
import com.chizberg.rewind.ui.LocalTabBarSide
import com.chizberg.rewind.ui.isCompactHeight
import com.chizberg.rewind.ui.verticalHingeStart
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.Projection
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.maps.android.compose.ComposeMapColorScheme
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.GoogleMapComposable
import com.google.maps.android.compose.MapEffect
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.MapsComposeExperimentalApi
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

// Europe and Africa — mirrors the iOS RewindMap `initialRegion`.
private val InitialRegion =
    Region(
        center = Coordinate(latitude = 15.908556, longitude = 15.796728),
        span = Span(latitudeDelta = 76.225, longitudeDelta = 76.225),
    )

// A world-view start zoom for the initial region; the first camera idle replaces it (see Zoom.kt).
private const val INITIAL_ZOOM = 3f

// Server-cluster thumbnail render size in dp (mirrors AnnotationIconFactory's 60dp frame).
private const val SERVER_CLUSTER_DP = 60f

private val MapOverscan = 120.dp

// How much a cluster tap zooms in, centred on the cluster (iOS MapModel: `currentZoom + 1`).
private const val CLUSTER_ZOOM_STEP = 1f

/**
 * The map surface. Port of iOS `RewindMap`. Each camera idle hands the visible region + zoom to
 * [mapModel], which debounces, loads, clusters, and cancels in-flight loads; the map renders
 * `state.annotations` declaratively as SDK markers ([AnnotationMarkers]) that scale-pop in/out
 * like iOS via [AnnotationOverlay]. Models and the shared Coil [imageLoader] are owned by
 * [com.chizberg.rewind.app.AppGraph] and injected here; tapping an annotation or a sheet card is
 * routed up via [onAnnotationClick] / [onImageClick]. [focusRequests] recenters the camera (the
 * Android stand-in for iOS `focusOn`).
 *
 * [onMapLoaded] is passed in rather than dispatched here because iOS gates it: its equivalent lives
 * in `RootView` and is skipped entirely while the onboarding is up, so nothing asks for location
 * access over the welcome screen (see `RootView`).
 */
@Composable
fun RewindMap(
    mapModel: Reducer<MapState, MapAction>,
    imageLoader: ImageLoader,
    scheme: GradientScheme,
    focusRequests: Flow<CameraFocus>,
    openClusterPreviews: () -> Boolean,
    sorting: ImageSorting,
    onSortingChange: (ImageSorting) -> Unit,
    onImageClick: (ModelImage) -> Unit,
    onAnnotationClick: (AnnotationValue) -> Unit,
    onLocalClusterClick: (ModelLocalCluster) -> Unit,
    onSearchClick: () -> Unit,
    onShowList: (List<ModelImage>) -> Unit,
    onMapLoaded: () -> Unit,
    handlesBack: Boolean,
    modifier: Modifier = Modifier,
) {
    val cameraPositionState =
        rememberCameraPositionState {
            position = CameraPosition.fromLatLngZoom(InitialRegion.center.toLatLng(), INITIAL_ZOOM)
        }

    val state by mapModel.state.collectAsStateWithLifecycle()
    // Materialized once per data change: `MapState.annotations` is a computed getter building a
    // fresh list on every read, and state also emits for region/isLoading-only changes — the same
    // cached instance lets the overlay skip those entirely.
    val annotations =
        remember(state.clusters, state.clusteredImages) { state.annotations }

    val localDensity = LocalDensity.current
    val windowPx = LocalWindowInfo.current.containerSize
    val windowSize = with(localDensity) { windowPx.toSize().toDpSize() }
    val isCompactHeight = isCompactHeight()
    val showsSidebar = windowSize.width >= SidebarMinWidth
    LaunchedEffect(showsSidebar) { mapModel(MapAction.External.WindowSizeChanged(showsSidebar)) }
    val menuEndPadding = if (isCompactHeight) TopBarPadding else MenuPaddingH
    val density = localDensity.density
    val overscanPx = with(localDensity) { MapOverscan.roundToPx() }
    val context = LocalContext.current
    // All icon rasterization and delivery machinery (Android-only, see AnnotationIconPipeline).
    val iconPipeline =
        remember(imageLoader) {
            AnnotationIconPipeline(
                icons = AnnotationIconFactory(context, density),
                imageLoader = imageLoader,
                // Cluster thumbnails render at 60dp; decode to that (in px), not full resolution.
                thumbnailTargetPx = (SERVER_CLUSTER_DP * density).toInt(),
            )
        }
    val maxRange = state.filters.imageKind.maxRange
    val windowPxWidth by rememberUpdatedState(windowPx.width)
    val windowPxHeight by rememberUpdatedState(windowPx.height)
    val presenceWindow =
        remember {
            val empty = Region(state.region.center, Span(0.0, 0.0))
            mutableStateOf(PresenceWindow(empty, empty))
        }
    LaunchedEffect(cameraPositionState) {
        var windowZoom = Float.NEGATIVE_INFINITY
        var windowCenter = Coordinate(0.0, 0.0)
        snapshotFlow {
            Triple(
                cameraPositionState.position,
                cameraPositionState.projection != null && !cameraPositionState.isMoving,
                windowPxWidth,
            )
        }.collect { (position, settled, width) ->
            val center = Coordinate(position.target.latitude, position.target.longitude)
            if (settled ||
                abs(position.zoom - windowZoom) > WINDOW_ZOOM_STEP ||
                Region(windowCenter, presenceWindow.value.screen.span).spansTo(center) > WINDOW_STEP
            ) {
                val projection = cameraPositionState.projection ?: return@collect
                presenceWindow.value =
                    PresenceWindow(
                        projection.fullWidthBounds(width, overscanPx).toRegion(),
                        projection.screenBounds(width, windowPxHeight, overscanPx).toRegion(),
                    )
                windowZoom = position.zoom
                windowCenter = center
            }
        }
    }
    val presence = rememberAnnotationPresence(annotations, presenceWindow)

    // Camera idle (movement stopped + projection ready) → feed the region + zoom to the reducer.
    LaunchedEffect(mapModel, cameraPositionState) {
        snapshotFlow {
            // `position` is read for its subscription, not its value: `projection` is observable
            // only through the attached map (a `MutableState` in maps-compose 8.3.0, which the
            // presence window above relies on), not through camera moves. `isMoving` alone is not enough — a programmatic `move()` (the
            // first location fix, "show on map", search) flips it true and back inside one frame,
            // the flow never re-reads, and the reducer keeps loading photos for wherever the map
            // used to be. `position` is what the map writes on every camera idle.
            cameraPositionState.position
            if (cameraPositionState.isMoving) {
                null
            } else {
                cameraPositionState.projection?.fullWidthBounds(windowPxWidth, overscanPx)
            }
        }.filterNotNull()
            .distinctUntilChanged()
            .collect { bounds ->
                val cameraZoom = cameraPositionState.position.zoom
                mapModel(
                    MapAction.External.Map.RegionChanged(
                        region = bounds.toRegion(),
                        zoom = zoom(cameraZoom),
                        cameraZoom = cameraZoom,
                    ),
                )
            }
    }

    // "Show on map" / search / location focus: move the camera to the requested point + zoom,
    // flying there or cutting straight to it as the request asks (iOS `set(region:animated:)`).
    LaunchedEffect(focusRequests, cameraPositionState) {
        focusRequests.collect { focus ->
            val update =
                CameraUpdateFactory.newLatLngZoom(focus.coordinate.toLatLng(), focus.zoom)
            if (focus.animated) {
                cameraPositionState.animate(update)
            } else {
                cameraPositionState.move(update)
            }
        }
    }

    val cameraScope = rememberCoroutineScope()
    // What a tap on an annotation does. An image opens its details (routed up to
    // [onAnnotationClick]); a local cluster opens its images as the "Cluster" grid list (routed up
    // to [onLocalClusterClick], the iOS default for a local cluster); a server cluster either opens
    // its representative image or zooms the camera in toward it, exactly as iOS's
    // `annotationSelected` branches on `settings.value.openClusterPreviews`. The setting is read at
    // tap time, not observed — iOS reads it synchronously off the settings variable in the same
    // place.
    val onAnnotationTapped: (AnnotationValue) -> Unit = { annotation ->
        when (annotation) {
            is AnnotationValue.Image -> onAnnotationClick(annotation)
            is AnnotationValue.LocalCluster -> onLocalClusterClick(annotation.value)
            is AnnotationValue.Cluster ->
                if (openClusterPreviews()) {
                    onAnnotationClick(annotation)
                } else {
                    cameraScope.launch {
                        cameraPositionState.animate(
                            CameraUpdateFactory.newLatLngZoom(
                                annotation.coordinate().toLatLng(),
                                cameraPositionState.position.zoom + CLUSTER_ZOOM_STEP,
                            ),
                        )
                    }
                }
        }
    }

    val mapStartPadding = state.mapInsets.start.dp
    val tabBarInset by rememberUpdatedState(LocalTabBarInset.current)
    val mapBottomPadding = state.mapInsets.bottom.dp + tabBarInset
    val layoutDirection = LocalLayoutDirection.current
    var overlayStart by remember { mutableStateOf(mapStartPadding) }
    var paddedLayout by remember { mutableStateOf(state.previewsLayout) }
    LaunchedEffect(cameraPositionState) {
        snapshotFlow { state.mapInsets.bottom }
            .drop(1)
            .collect {
                cameraPositionState.move(
                    CameraUpdateFactory.newCameraPosition(cameraPositionState.position),
                )
            }
    }

    val startInset =
        WindowInsets.safeDrawing
            .asPaddingValues()
            .calculateStartPadding(LocalLayoutDirection.current)
    val showsColumn = showsSidebar || state.previewsLayout == PreviewsLayout.Sidebar
    val tabBarSide = LocalTabBarSide.current
    val menuBottomPadding =
        if (isCompactHeight &&
            showsColumn &&
            tabBarSide.width >= MenuPanelWidth + menuEndPadding + MenuGap
        ) {
            tabBarSide.bottom
        } else {
            mapBottomPadding + MenuGap
        }
    val gridState = rememberLazyStaggeredGridState()
    LaunchedEffect(gridState) {
        snapshotFlow {
            if (gridState.canScrollBackward) ListPosition.Scrolled else ListPosition.Top
        }.drop(1)
            .distinctUntilChanged()
            .collect { mapModel(MapAction.External.Ui.ListPositionChanged(it)) }
    }
    val foldWidth = verticalHingeStart()?.let { it - startInset }
    var dragWidth by remember { mutableStateOf<Dp?>(null) }
    val maxColumn = maxOf(SidebarMinColumn, windowSize.width * SIDEBAR_MAX_FRACTION)
    val restingWidth =
        foldWidth
            ?: (windowSize.width * state.sidebar.widthFraction).coerceIn(
                SidebarMinColumn,
                maxColumn,
            )
    val shownWidth = dragWidth?.coerceIn(SidebarMinColumn, maxColumn) ?: restingWidth
    val sidebarWidth = shownWidth + startInset
    val isSidebarShown = state.sidebar.visibility == SidebarVisibility.Shown
    val hidden = animateFloatAsState(if (isSidebarShown) 0f else 1f, SettleSpring)
    val isColumnGone by remember { derivedStateOf { hidden.value == 1f } }
    LaunchedEffect(foldWidth == null) { dragWidth = null }
    val insetStart = if (isSidebarShown) restingWidth + startInset else 0.dp
    LaunchedEffect(showsSidebar, insetStart) {
        if (showsSidebar) {
            mapModel(Sidebar.InsetsChanged(MapInsets(start = insetStart.value, bottom = 0f)))
        }
    }
    val titleStart = if (showsColumn && mapStartPadding == 0.dp) SidebarToolbarInset else 0.dp

    Box(modifier.fillMaxSize()) {
        GoogleMap(
            // Watch the pan without taking it, iOS's `shouldRecognizeSimultaneouslyWith: true` on a
            // recognizer added to the map view itself. The node sits in the map's own modifier
            // chain, outside its view-interop node: it sees every event in the Initial pass and
            // consumes none, so the map still pans. (The repo's rule against `pointerInput` over the
            // map still holds — that is about a *sibling* above it running a consuming drag
            // detector, which wins hit-testing outright and starves the map.) Touches on the
            // controls never arrive here at all, since they are siblings drawn above the map, which
            // is exactly the isolation iOS gets from attaching the recognizer to `MKMapView`.
            modifier =
                Modifier
                    .fillMaxSize()
                    .pointerInput(mapModel) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.pressed }
                                if (event.type == PointerEventType.Move && change != null) {
                                    mapModel(
                                        MapAction.External.Map.UserDragged(
                                            touchY =
                                                change.position.y
                                                    .toDp()
                                                    .value,
                                            viewportHeight =
                                                (size.height.toDp() - tabBarInset).value,
                                        ),
                                    )
                                }
                            }
                        }
                    }.overscan(MapOverscan),
            cameraPositionState = cameraPositionState,
            // Base map tiles follow the system theme, like MapKit on iOS. Driven off the same
            // `isSystemInDarkTheme()` signal as the Compose theme (rather than the SDK's own
            // FOLLOW_SYSTEM) so both switch on the exact same recomposition.
            mapColorScheme =
                if (isSystemInDarkTheme()) {
                    ComposeMapColorScheme.DARK
                } else {
                    ComposeMapColorScheme.LIGHT
                },
            // Keep the Google logo and any attribution above the region sheet. The same
            // inset is handed to the overlay so its marker placement matches the map's target.
            contentPadding =
                PaddingValues(
                    start = mapStartPadding + MapOverscan,
                    top = MapOverscan,
                    end = MapOverscan,
                    bottom = mapBottomPadding + MapOverscan,
                ),
            // The blue dot (iOS `showsUserLocation = true`). Strictly tied to the granted flag:
            // switching it on without the permission throws SecurityException. The base style comes
            // straight off the state (iOS pokes the live map view with `applyMapType` instead).
            properties =
                MapProperties(
                    isMyLocationEnabled = state.locationState.isAccessGranted,
                    mapType = state.mapType.toSdkMapType(),
                ),
            // Mirror iOS RewindMapView: rotation and pitch (tilt) disabled; no Android-only zoom
            // buttons or map toolbar (iOS MapKit has no such controls). The SDK's own my-location
            // button is off as well — ours lives in the floating menu, like iOS's.
            uiSettings =
                MapUiSettings(
                    myLocationButtonEnabled = false,
                    rotationGesturesEnabled = false,
                    tiltGesturesEnabled = false,
                    zoomControlsEnabled = false,
                    mapToolbarEnabled = false,
                ),
            // iOS `mapViewDidFinishLoadingMap` -> `.ui(.mapViewLoaded)`: the cue to ask for
            // location access and start tracking. Gated by the caller (see the KDoc).
            onMapLoaded = onMapLoaded,
        ) {
            @OptIn(MapsComposeExperimentalApi::class)
            MapEffect(mapStartPadding, state.previewsLayout) {
                val keepsMapContent =
                    paddedLayout == PreviewsLayout.Sidebar &&
                        state.previewsLayout == PreviewsLayout.Sidebar
                paddedLayout = state.previewsLayout
                if (mapStartPadding == overlayStart) return@MapEffect
                val shift = if (keepsMapContent) (mapStartPadding - overlayStart).value / 2 else 0f
                val position = cameraPositionState.position
                val before = position.target
                val direction = if (layoutDirection == LayoutDirection.Rtl) -1 else 1
                val longitude =
                    Mercator.longitudeDelta(shift * direction, position.zoom.toDouble())
                val target = LatLng(before.latitude, before.longitude + longitude)
                cameraPositionState.move(
                    CameraUpdateFactory.newCameraPosition(
                        CameraPosition.Builder(position).target(target).build(),
                    ),
                )
                if (shift != 0f) {
                    withTimeoutOrNull(CAMERA_SETTLE_MS) {
                        snapshotFlow { cameraPositionState.position.target }
                            .first { it != before }
                    }
                }
                overlayStart = mapStartPadding
            }
            AnnotationMarkers(presence = presence, onAnnotationClick = onAnnotationTapped)
        }
        // Annotations sit above the map surface, projected onto it (see AnnotationOverlay).
        AnnotationOverlay(
            presence = presence,
            cameraPositionState = cameraPositionState,
            scheme = scheme,
            maxRange = maxRange,
            iconPipeline = iconPipeline,
            contentPaddingStart = { overlayStart },
            contentPaddingBottom = mapBottomPadding,
        )
        AnimatedVisibility(
            visible = state.toolbarKind == ToolbarKind.Map,
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(start = mapStartPadding)
                    .consumeWindowInsets(PaddingValues(start = mapStartPadding)),
            enter = fadeIn(ChromeFade),
            exit = fadeOut(ChromeFade),
        ) {
            MapTopBar(
                locationAccessGranted = state.locationState.isAccessGranted,
                isCompactHeight = isCompactHeight,
                onSearchClick = onSearchClick,
                onLocationClick = { mapModel(MapAction.External.Ui.LocationButtonTapped) },
                titleStart = titleStart,
            )
        }
        AnimatedVisibility(
            visible = state.toolbarKind == ToolbarKind.Map,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(ChromeFade),
            exit = fadeOut(ChromeFade),
        ) {
            FloatingMenu(
                filters = state.filters,
                scheme = scheme,
                mapType = state.mapType,
                isTimePickerVisible = state.controls.isTimePickerVisible,
                onFiltersChanged = { mapModel(MapAction.External.Ui.FiltersChanged(it)) },
                onMapTypeChanged = { mapModel(MapAction.External.Ui.MapTypeSelected(it)) },
                onTimePickerVisibleChanged = {
                    mapModel(
                        MapAction.External.Ui.Controls
                            .SetTimePickerVisible(it),
                    )
                },
                modifier =
                    Modifier
                        .consumeWindowInsets(PaddingValues(start = mapStartPadding))
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
                        ).padding(
                            start = MenuPaddingH + mapStartPadding,
                            end = menuEndPadding,
                            bottom = menuBottomPadding,
                        ),
            )
        }
        val placeholders =
            if (state.filters.isRangeModified) {
                EmptyListPlaceholder.map
            } else {
                EmptyListPlaceholder.general
            }
        if (showsColumn) {
            RegionImagesColumn(
                width = sidebarWidth,
                images = state.currentRegionImages,
                isLoading = state.isLoading,
                sorting = sorting,
                emptyResultCount = state.emptyResultCount,
                placeholders = placeholders,
                hint = state.emptyHint,
                scheme = scheme,
                maxRange = maxRange,
                onImageClick = onImageClick,
                onSortingChange = onSortingChange,
                gridState = gridState,
                modifier =
                    Modifier
                        .offset { IntOffset((-sidebarWidth * hidden.value).roundToPx(), 0) }
                        .focusProperties { onEnter = { if (isColumnGone) cancelFocusChange() } }
                        .focusGroup(),
            )
            if (!isColumnGone && foldWidth == null) {
                SidebarHandle(
                    fraction = shownWidth / windowSize.width,
                    range = SidebarMinColumn / windowSize.width..maxColumn / windowSize.width,
                    onDrag = {
                        dragWidth =
                            (dragWidth ?: shownWidth) + with(localDensity) { it.toDp() }
                    },
                    onDragStopped = {
                        if (isSidebarShown) {
                            val width =
                                (dragWidth ?: shownWidth).coerceIn(SidebarMinColumn, maxColumn)
                            mapModel(Sidebar.Resized(width / windowSize.width))
                        }
                        dragWidth = null
                    },
                    onResize = { mapModel(Sidebar.Resized(it)) },
                    enabled = isSidebarShown,
                    modifier =
                        Modifier.align(Alignment.CenterStart).offset {
                            val edge = sidebarWidth * (1 - hidden.value)
                            IntOffset((edge - SidebarHandleWidth / 2).roundToPx(), 0)
                        },
                )
            }
            SidebarToolbar(
                visibility = state.sidebar.visibility,
                onVisibilityChange = { mapModel(Sidebar.SetVisibility(it)) },
                onShowList = { onShowList(state.currentRegionImages) },
            )
        } else {
            val sheetImages by produceState(state.currentRegionImages, state.currentRegionImages) {
                withFrameMillis {}
                val wave = presence.entries.filter { it.animating && !it.onMap }
                snapshotFlow {
                    wave.none { it.animating && !it.onMap && it in presence.entries }
                }.first { it }
                value = state.currentRegionImages
            }
            RegionImagesSheet(
                detent = state.sheetDetent,
                images = sheetImages,
                showsMapChrome = state.toolbarKind == ToolbarKind.Map,
                isLoading = state.isLoading,
                sorting = sorting,
                emptyResultCount = state.emptyResultCount,
                placeholders = placeholders,
                hint = state.emptyHint,
                scheme = scheme,
                maxRange = maxRange,
                onStateChanged = { detent, visibleHeight, showsSheetToolbar ->
                    mapModel(
                        MapAction.External.Ui.Sheet.StateChanged(
                            detent,
                            visibleHeight,
                            showsSheetToolbar,
                        ),
                    )
                },
                onSetDetent = {
                    mapModel(
                        MapAction.External.Ui.Sheet
                            .SetDetent(it),
                    )
                },
                onImageClick = onImageClick,
                onSortingChange = onSortingChange,
                handlesBack = handlesBack,
                gridState = gridState,
            )
        }
    }
}

private val MapState.emptyHint: Int?
    get() =
        when {
            filters.isRangeModified -> R.string.hint_widen_years
            filters.imageKind.isPainting -> R.string.hint_switch_to_photos
            region.span.latitudeDelta <= ZOOMED_OUT_LATITUDE_SPAN -> R.string.hint_move_or_zoom_out
            else -> null
        }

private const val ZOOMED_OUT_LATITUDE_SPAN = 60.0
private val MenuPaddingH = 25.dp
private val MenuGap = 10.dp
private val SidebarMinWidth = 600.dp
private const val CAMERA_SETTLE_MS = 100L
private const val WINDOW_STEP = 0.25
private const val WINDOW_ZOOM_STEP = 0.5f
private val SidebarMinColumn = 200.dp
private const val SIDEBAR_MAX_FRACTION = 0.6f

private fun Modifier.overscan(margin: Dp): Modifier =
    layout { measurable, constraints ->
        val px = margin.roundToPx()
        val placeable =
            measurable.measure(
                Constraints.fixed(constraints.maxWidth + 2 * px, constraints.maxHeight + 2 * px),
            )
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeable.place(-px, -px)
        }
    }

private fun Projection.screenBounds(
    width: Int,
    height: Int,
    inset: Int,
): LatLngBounds =
    LatLngBounds(
        fromScreenLocation(Point(inset, inset + height)),
        fromScreenLocation(Point(inset + width, inset)),
    )

private fun Projection.fullWidthBounds(
    width: Int,
    inset: Int,
): LatLngBounds {
    val visible = visibleRegion.latLngBounds
    val top = toScreenLocation(visible.northeast).y
    val bottom = toScreenLocation(visible.southwest).y
    return LatLngBounds(
        fromScreenLocation(Point(inset, bottom)),
        fromScreenLocation(Point(inset + width, top)),
    )
}

/**
 * One SDK marker per annotation, showing the icon its overlay view produced (see
 * [AnnotationOverlay]). The SDK owns hit-testing (bounds + z-order) and fires [onAnnotationClick]
 * on a tap; a drag begun on a marker is never claimed, so the map still pans. An annotation has a
 * marker only from the end of its pop-in until its exit starts, so a tap during either animation
 * reaches whatever lies beneath.
 */
@Composable
@GoogleMapComposable
private fun AnnotationMarkers(
    presence: AnnotationPresence,
    onAnnotationClick: (AnnotationValue) -> Unit,
) {
    val clusterLabel = stringResource(R.string.cluster)
    presence.entries.forEach { entry ->
        key(entry.key) {
            AnnotationMapMarker(entry, clusterLabel, onAnnotationClick)
        }
    }
}

@Composable
@GoogleMapComposable
private fun AnnotationMapMarker(
    entry: PresenceEntry,
    clusterLabel: String,
    onAnnotationClick: (AnnotationValue) -> Unit,
) {
    if (!entry.onMap) return
    val icon = entry.icon ?: return
    val annotation = entry.value
    Marker(
        state = rememberUpdatedMarkerState(annotation.coordinate().toLatLng()),
        contentDescription = annotation.image?.title ?: clusterLabel,
        anchor = Offset(0.5f, 0.5f),
        icon = icon.descriptor,
        rotation = annotation.image?.dir?.angleDegrees ?: 0f,
        zIndex = -annotation.coordinate().latitude.toFloat(),
        onClick = {
            onAnnotationClick(annotation)
            true
        },
    )
}
