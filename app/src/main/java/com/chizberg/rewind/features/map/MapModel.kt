package com.chizberg.rewind.features.map

import com.chizberg.rewind.app.AlertParams
import com.chizberg.rewind.core.redux.AsyncEffect
import com.chizberg.rewind.core.redux.DebouncedActionId
import com.chizberg.rewind.core.redux.Reducer
import com.chizberg.rewind.domain.ImageSorting
import com.chizberg.rewind.domain.ModelCluster
import com.chizberg.rewind.domain.ModelImage
import com.chizberg.rewind.network.AnnotationLoadingParams
import com.chizberg.rewind.network.Remote
import kotlinx.coroutines.CoroutineScope
import kotlin.coroutines.cancellation.CancellationException

/** Fixed async-effect id: a fresh load cancels the in-flight one for free. Same id as iOS. */
private const val LOAD_ANNOTATIONS_ID = "load_annotations"
private const val MILLIS_PER_SECOND = 1000.0

/** Zoom the location button settles at, unless the camera is already closer in (iOS `locationZoom`). */
private const val LOCATION_ZOOM = 17

/** Zoom the one-off recenter on the first fix lands at (iOS `newLocationState`'s `zoom: 15`). */
private const val FIRST_FIX_ZOOM = 15f

/** The map screen's annotations remote. */
typealias AnnotationsRemote =
    Remote<AnnotationLoadingParams, Pair<List<ModelImage>, List<ModelCluster>>>

/**
 * Builds the map reducer. Port of iOS `makeMapModel`, scoped to M6. Divergences:
 * - **declarative render:** `.loaded` folds the clustering diff into state (`clusters`/
 *   `clusteredImages`) instead of imperative map add/remove; the render layer draws from state.
 * - **no map-view dependency:** the region and its [MapState.zoom] arrive via `regionChanged`, so
 *   the reducer is a pure function of state + injected [annotationsRemote] (cleanly unit-testable).
 * - **cancellation:** the load effect rethrows [CancellationException] instead of dispatching
 *   `loadingFailed`, so a cancelled load is silent (iOS dispatches `loadingFailed` and suppresses
 *   the alert via a nil `nonCancelledError`; same observable result).
 *
 * [onLoadFailed] stands in for the M9 `performAppAction(.alert(...))`; [now] supplies the request's
 * `startAt` cursor, injected so tests stay deterministic. [sorting] is read fresh on each preview
 * pass (iOS reads `sorting.value`, a `Variable` fed from settings); until settings land it defaults
 * to iOS's `SettingsState.default.sorting`.
 *
 * M13.5 adds the location trio, all injected as lambdas (iOS holds the `LocationModel` itself, plus
 * `performAppAction`/`urlOpener`): [locationModel] receives the two manager commands, [presentAlert]
 * raises the two location alerts, [openAppSettings] is the handler behind "Go to Settings" (iOS
 * `urlOpener(UIApplication.openSettingsURLString)`), and [focusCamera] carries every recenter.
 */
@Suppress("TooGenericExceptionCaught")
fun makeMapModel(
    annotationsRemote: AnnotationsRemote,
    onLoadFailed: (Throwable) -> Unit,
    scope: CoroutineScope,
    now: () -> Double = { System.currentTimeMillis() / MILLIS_PER_SECOND },
    sorting: () -> ImageSorting = { ImageSorting.DateAscending },
    // Emits a camera recenter request — the Android stand-in for iOS's direct
    // `map.value.set(region:animated:)` call inside `locationButtonTapped`/`newLocationState`,
    // since the camera lives in Compose, not the reducer (same channel as `AppGraph.focusRequests`).
    focusCamera: (CameraFocus) -> Unit = {},
    locationModel: (LocationAction) -> Unit = {},
    presentAlert: (AlertParams) -> Unit = {},
    openAppSettings: () -> Unit = {},
): Reducer<MapState, MapAction> =
    Reducer(
        initial = MapState.initial,
        scope = scope,
    ) { state, action, effect, asyncEffect ->
        when (action) {
            is MapAction.External.Map.RegionChanged -> {
                val internal =
                    MapAction.Internal.RegionChanged(action.region, action.zoom, action.cameraZoom)
                asyncEffect(
                    AsyncEffect.debounced(
                        id = DebouncedActionId.RegionChanged,
                        anotherAction = internal,
                    ),
                )
                state
            }

            is MapAction.External.Ui.FiltersChanged -> {
                // Switching photos <-> paintings resets the year range to the kind's full range.
                val imageKindChanged = state.filters.imageKind != action.filters.imageKind
                val newFilters =
                    if (imageKindChanged) {
                        action.filters.copy(yearRange = action.filters.imageKind.maxRange)
                    } else {
                        action.filters
                    }
                asyncEffect(
                    AsyncEffect.debounced(DebouncedActionId.FiltersChanged) { send ->
                        send(MapAction.Internal.ClearAnnotations)
                        send(MapAction.Internal.LoadAnnotations)
                    },
                )
                state.copy(filters = newFilters)
            }

            // iOS also fires `applyMapType(mapType)` here, an imperative poke at the live
            // `MKMapView`; ours is declarative — `RewindMap` reads the field off the state — so the
            // state change is the whole branch.
            is MapAction.External.Ui.MapTypeSelected -> state.copy(mapType = action.mapType)

            is MapAction.External.Ui.Controls.SetTimePickerVisible ->
                state.copy(controls = state.controls.copy(isTimePickerVisible = action.isVisible))

            is MapAction.External.Ui.Sheet if state.previewsLayout != PreviewsLayout.Sheet -> state

            is MapAction.External.Ui.Sidebar if state.previewsLayout != PreviewsLayout.Sidebar ->
                state

            is MapAction.External.Ui.Sidebar.InsetsChanged -> state.copy(mapInsets = action.insets)

            is MapAction.External.Ui.Sidebar.SetVisibility ->
                state.copy(sidebar = state.sidebar.copy(visibility = action.visibility))

            is MapAction.External.Ui.Sidebar.Resized ->
                state.copy(sidebar = state.sidebar.copy(widthFraction = action.widthFraction))

            is MapAction.External.WindowSizeChanged ->
                when {
                    action.showsSidebar == (state.previewsLayout == PreviewsLayout.Sidebar) -> state
                    action.showsSidebar -> {
                        state.deferredRegion?.let {
                            asyncEffect(AsyncEffect.anotherAction(action = it))
                        }
                        resetSheet(state).copy(
                            previewsLayout = PreviewsLayout.Sidebar,
                            mapInsets = MapInsets(start = 0f, bottom = 0f),
                            deferredRegion = null,
                        )
                    }
                    else -> {
                        val sheet =
                            resetSheet(state).copy(
                                previewsLayout = PreviewsLayout.Sheet,
                                mapInsets = MapInsets(),
                            )
                        val detent =
                            if (state.sidebar.visibility == SidebarVisibility.Shown &&
                                state.listPosition == ListPosition.Scrolled
                            ) {
                                SheetDetent.Fullscreen
                            } else {
                                SheetDetent.Normal
                            }
                        if (detent == SheetDetent.Fullscreen) {
                            deferLoading(
                                sheet.copy(sheetDetent = detent, toolbarKind = ToolbarKind.Sheet),
                                asyncEffect,
                            )
                        } else {
                            sheet
                        }
                    }
                }

            is MapAction.External.Ui.ListPositionChanged ->
                state.copy(listPosition = action.position)

            is MapAction.External.Ui.Sheet.StateChanged -> {
                val leavesFullscreen = action.detent != SheetDetent.Fullscreen
                val deferred = state.deferredRegion.takeIf { leavesFullscreen }
                deferred?.let { asyncEffect(AsyncEffect.anotherAction(action = it)) }
                val minimization =
                    if (state.sheetDetent != action.detent) {
                        minimization(action.detent)
                    } else {
                        state.controls.minimization
                    }
                state.copy(
                    deferredRegion = if (deferred != null) null else state.deferredRegion,
                    sheetDetent = action.detent,
                    controls = state.controls.copy(minimization = minimization),
                    mapInsets =
                        MapInsets(
                            bottom = minOf(action.visibleHeight, SHEET_NORMAL_HEIGHT),
                        ),
                    toolbarKind =
                        if (action.showsSheetToolbar) ToolbarKind.Sheet else ToolbarKind.Map,
                )
            }

            is MapAction.External.Ui.Sheet.SetDetent ->
                state.copy(
                    controls = state.controls.copy(minimization = minimization(action.detent)),
                    sheetDetent = action.detent,
                )

            is MapAction.External.Map.UserDragged ->
                when {
                    state.previewsLayout != PreviewsLayout.Sheet -> state

                    state.controls.minimization.isMinimizedByUser -> {
                        asyncEffect(AsyncEffect.cancel(DebouncedActionId.UnfoldSheetBack))
                        state
                    }

                    action.touchY > sheetNormalTop(action.viewportHeight) -> {
                        asyncEffect(
                            AsyncEffect.debounced(
                                id = DebouncedActionId.UnfoldSheetBack,
                                anotherAction = MapAction.Internal.UnfoldSheetBack,
                            ),
                        )
                        state.copy(
                            controls =
                                state.controls.copy(
                                    minimization = Minimization.Minimized(byUser = false),
                                ),
                            sheetDetent = SheetDetent.Minimized,
                        )
                    }

                    else -> state
                }

            MapAction.External.Ui.MapViewLoaded -> {
                effect {
                    locationModel(LocationAction.RequestAccess)
                    locationModel(LocationAction.TryStartUpdatingLocation)
                }
                state
            }

            MapAction.External.Ui.LocationButtonTapped -> {
                val location = state.locationState.location
                when {
                    // Recenter, raising the zoom to LOCATION_ZOOM only when the camera is further
                    // out — never pulling it back (iOS's commented-out one-liner:
                    // `region.zoom = max(region.zoom, locationZoom)`). iOS measures the live map's
                    // span; our camera lives in Compose, so the reducer decides from its own mirror
                    // of it: the rounded zoom gates the raise (as iOS's integer
                    // `zoom(region:mapSize:)` does) and the raw camera zoom is what survives
                    // untouched when the camera is already closer in.
                    location != null ->
                        effect {
                            val zoom =
                                if (state.zoom < LOCATION_ZOOM) {
                                    LOCATION_ZOOM.toFloat()
                                } else {
                                    state.cameraZoom
                                }
                            focusCamera(CameraFocus(location, zoom))
                        }
                    // As on iOS, "not determined" and "denied" share one alert — the way out of
                    // both is the system settings page.
                    !state.locationState.isAccessGranted ->
                        effect { presentAlert(locationAccessDenied(openAppSettings)) }

                    else -> effect { presentAlert(unableToDetermineLocation) }
                }
                state
            }

            is MapAction.External.NewLocationState -> {
                val knownLocation = state.locationState.location
                val newLocation = action.locationState.location
                // The *first* fix recenters, once: the check reads the pre-mutation state, so it
                // must stay ahead of the copy below (iOS relies on the same ordering).
                if (newLocation != null && knownLocation == null) {
                    // Not animated, as on iOS: the user did not ask for this move, so it lands
                    // rather than flies.
                    effect {
                        focusCamera(CameraFocus(newLocation, FIRST_FIX_ZOOM, animated = false))
                    }
                }
                // A fix-less update (a provider hiccup, or an authorization-only change) must not
                // erase the last known location — iOS `$0.location = $0.location ?? state...`.
                state.copy(
                    locationState =
                        action.locationState.copy(location = newLocation ?: knownLocation),
                )
            }

            is MapAction.Internal.RegionChanged ->
                if (state.sheetDetent == SheetDetent.Fullscreen) {
                    state.copy(deferredRegion = action)
                } else {
                    applyRegion(state, action, asyncEffect)
                }

            MapAction.Internal.LoadAnnotations -> {
                val params =
                    AnnotationLoadingParams(
                        region = state.region,
                        zoom = state.zoom,
                        startAt = now(),
                        filters = state.filters,
                    )
                asyncEffect(
                    AsyncEffect.perform(id = LOAD_ANNOTATIONS_ID) { send ->
                        try {
                            val (images, clusters) = annotationsRemote.load(params)
                            send(MapAction.Internal.Loaded(params, images, clusters))
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            send(MapAction.Internal.LoadingFailed(e))
                        }
                    },
                )
                state.copy(isLoading = true)
            }

            is MapAction.Internal.Loaded -> {
                val diff =
                    makeDiffAfterReceived(action.images, action.clusters, action.params, state)
                asyncEffect(
                    AsyncEffect.anotherAction(
                        action = MapAction.Internal.UpdateRegionImages(afterLoad = true),
                    ),
                )
                diff.state.copy(isLoading = false, lastLoadedParams = action.params)
            }

            is MapAction.Internal.LoadingFailed -> {
                effect { onLoadFailed(action.error) }
                state.copy(isLoading = false)
            }

            is MapAction.Internal.UpdateRegionImages -> {
                // Skip entirely while a load is in flight, so the sheet never flashes a half-loaded
                // region (iOS `guard !state.isLoading`); the load's `.Loaded` re-dispatches this.
                if (state.isLoading) {
                    state
                } else {
                    val images = regionImages(state.annotations, state.region, sorting())
                    val endedEmpty = action.afterLoad && images.isEmpty()
                    state.copy(
                        currentRegionImages = images,
                        emptyResultCount = state.emptyResultCount + if (endedEmpty) 1 else 0,
                    )
                }
            }

            MapAction.Internal.UnfoldSheetBack ->
                if (state.controls.minimization == Minimization.Minimized(byUser = false)) {
                    state.copy(
                        controls = state.controls.copy(minimization = Minimization.Normal),
                        sheetDetent = SheetDetent.Normal,
                    )
                } else {
                    state
                }

            MapAction.Internal.ClearAnnotations -> {
                // Debounced with the same id as regionChanged's updateRegionImages, so a clear
                // followed quickly by a region change coalesces into one pass (mirrors iOS).
                asyncEffect(
                    AsyncEffect.debounced(
                        id = DebouncedActionId.UpdateRegionImages,
                        anotherAction = MapAction.Internal.UpdateRegionImages(afterLoad = false),
                    ),
                )
                state.copy(clusters = emptySet(), clusteredImages = emptyMap())
            }
        }
    }

private fun applyRegion(
    state: MapState,
    action: MapAction.Internal.RegionChanged,
    asyncEffect: (AsyncEffect<MapAction>) -> Unit,
): MapState {
    asyncEffect(AsyncEffect.anotherAction(action = MapAction.Internal.LoadAnnotations))
    asyncEffect(
        AsyncEffect.debounced(
            id = DebouncedActionId.UpdateRegionImages,
            anotherAction = MapAction.Internal.UpdateRegionImages(afterLoad = false),
        ),
    )
    return state
        .copy(region = action.region, zoom = action.zoom, cameraZoom = action.cameraZoom)
        .evictingFarAnnotations()
}

private fun deferLoading(
    state: MapState,
    asyncEffect: (AsyncEffect<MapAction>) -> Unit,
): MapState {
    if (!state.isLoading) return state
    asyncEffect(AsyncEffect.cancel(LOAD_ANNOTATIONS_ID))
    asyncEffect(AsyncEffect.cancel(DebouncedActionId.UpdateRegionImages))
    return state.copy(
        isLoading = false,
        deferredRegion =
            MapAction.Internal.RegionChanged(
                state.region,
                state.zoom,
                state.cameraZoom,
            ),
    )
}

private fun resetSheet(state: MapState): MapState =
    state.copy(
        sheetDetent = SheetDetent.Normal,
        toolbarKind = ToolbarKind.Map,
        controls = state.controls.copy(minimization = Minimization.Normal),
    )

private fun minimization(userSetDetent: SheetDetent): Minimization =
    if (userSetDetent == SheetDetent.Minimized) {
        Minimization.Minimized(byUser = true)
    } else {
        Minimization.Normal
    }

/**
 * iOS `AlertParams.locationAccessDenied(openSettings:)`, kept next to its only caller as there.
 * Both alerts are plain info (iOS attaches "Copy to clipboard" only to `.error`), and their copy
 * stays an English literal like every other reducer-raised alert — see M12 on why localising them
 * is a task of its own. The path in the message is iOS's wording; Android's own is close enough
 * ("Allow only while using the app"), and the button gets there in one tap anyway.
 */
private fun locationAccessDenied(openSettings: () -> Unit): AlertParams =
    AlertParams(
        title = "The app has no access to your location",
        message =
            "You can change it in Settings.\n" +
                "Go to Apps -> Rewind -> Location -> While Using the App",
        isError = false,
        action = AlertParams.Action(AlertParams.Action.Kind.OpenSettings, openSettings),
    )

/** iOS `AlertParams.unableToDetermineLocation`: access is there, a fix is not (yet). */
private val unableToDetermineLocation =
    AlertParams(
        title = "Unable to Determine Location",
        message = "Please try again later",
        isError = false,
    )
