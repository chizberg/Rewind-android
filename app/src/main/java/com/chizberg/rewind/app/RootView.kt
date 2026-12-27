package com.chizberg.rewind.app

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.chizberg.rewind.R
import com.chizberg.rewind.features.details.ui.ImageDetailsView
import com.chizberg.rewind.features.imagelist.ImageListAction
import com.chizberg.rewind.features.imagelist.ui.ImageListView
import com.chizberg.rewind.features.map.AnnotationValue
import com.chizberg.rewind.features.map.LocationAction
import com.chizberg.rewind.features.map.MapAction
import com.chizberg.rewind.features.map.ui.LocalRewindImageLoader
import com.chizberg.rewind.features.map.ui.RewindMap
import com.chizberg.rewind.features.onboarding.ui.OnboardingView
import com.chizberg.rewind.features.search.ui.SearchView
import com.chizberg.rewind.features.settings.ui.SettingsView
import com.chizberg.rewind.ui.FloatingSurface
import com.chizberg.rewind.ui.LocalTabBarInset
import com.chizberg.rewind.ui.Overlay
import com.chizberg.rewind.ui.OverlayHost
import com.chizberg.rewind.ui.isCompactHeight
import com.chizberg.rewind.ui.verticalHingeStart
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** iOS `RootView.TransitionSource.thumbnail`: opening details from a sheet card or a pin. */
private const val THUMBNAIL_SOURCE = "thumbnail"

/**
 * The app's root. Port of iOS `RootView`: the map with its controls, plus state-managed overlays on
 * top (image details, the image list, the place search, the first-run onboarding, alerts). The
 * [AppGraph] is held by [RewindViewModel], so it — and all the loaded map state — survives
 * activity recreation (rotation, or a recreate while the process lives) instead of being rebuilt.
 * The camera restores separately from saved instance state (maps-compose's
 * `rememberCameraPositionState` is `rememberSaveable`).
 *
 * [RewindMap] is composed here permanently, never as a navigation destination, and overlays are
 * declared through [OverlayHost]/[Overlay] on top of it (the host owns their animation, the receding
 * of the layer below, and the system back gesture). This is deliberate and was paid for once:
 * hosting the map as the root entry of a
 * `NavDisplay` back stack looks equivalent but is not — the default single-pane scene treats only
 * the top entry as current, so the map's `MapView` was destroyed and rebuilt on every details open.
 * That re-requested tiles, re-ran clustering and icon rasterisation, and re-played every pin's
 * entrance animation. Do not move the map into a navigation stack without first proving the entry
 * below the top survives, on a map panned AWAY from its initial region (at the initial region a
 * reset is indistinguishable from a survival).
 *
 * Only [AppState] is collected here (navigation events, rare), so per-frame map churn — which lives
 * in the map reducer's state — never recomposes this level.
 */
@Composable
fun RootView(modifier: Modifier = Modifier) {
    // Held by a ViewModel so it outlives activity recreation; its reducers run on viewModelScope.
    val graph = viewModel<RewindViewModel>().graph

    val appState by graph.appModel.state.collectAsStateWithLifecycle()
    // The year-tint range tracks the selected image kind; collected distinctly so a photo/painting
    // switch (rare) recomposes the overlay, but per-frame annotation churn does not. The seed is read
    // once inside `remember` (a non-`@Composable` lambda, so off-composition) — reading `state.value`
    // directly in composition would be an unsubscribed read (Compose lint), and this level must NOT
    // subscribe to the full map state.
    val initialMaxRange = remember(graph) { graph.mapModel.state.value.filters.imageKind.maxRange }
    val maxRange by
        remember(graph) {
            graph.mapModel.state
                .map { it.filters.imageKind.maxRange }
                .distinctUntilChanged()
        }.collectAsStateWithLifecycle(initialValue = initialMaxRange)

    val sorting by graph.sortingChanges.collectAsStateWithLifecycle(
        initialValue = graph.imageSorting.value,
    )

    // The system permission dialog can only be launched from composition, so the map's
    // `requestAccess` lands here and the verdict goes back into the location reducer.
    LocationPermissionHost(
        requests = graph.locationPermissionRequests,
        onAccessChanged = { granted ->
            graph.locationModel(
                LocationAction.LocationEvent.DidChangeAuthorizationStatus(granted),
            )
        },
    )

    // Play's review card, like the permission dialog, needs an Activity to launch from.
    ReviewPromptHost(graph.reviewPromptRequests)

    // Lends the graph's haptics facade this composition's view: reducers ask for a tap, the view
    // plays it (see AndroidHaptics).
    HapticsHost(graph.haptics)

    CompositionLocalProvider(LocalRewindImageLoader provides graph.imageLoader) {
        // The map is the permanent base of the overlay stack: always composed (never a navigation
        // destination, so its MapView is never torn down), receded behind whatever opens over it.
        // Every overlay is declared through [OverlayHost]/[Overlay], so the receding of the layer
        // below (map behind list/details, list behind its own details) and the back gesture are the
        // host's job — there is no per-overlay background slot left to forget.
        OverlayHost(
            modifier = modifier,
            base = {
                val tabStates = rememberSaveableStateHolder()
                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets(0),
                    bottomBar = {
                        TabBar(
                            selected = appState.selectedTab,
                            onSelect = { graph.appModel(AppAction.SelectTab(it)) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    },
                ) { padding ->
                    Box(
                        Modifier
                            .fillMaxSize()
                            .consumeWindowInsets(
                                WindowInsets.systemBars.only(WindowInsetsSides.Bottom),
                            ),
                    ) {
                        CompositionLocalProvider(
                            LocalTabBarInset provides padding.calculateBottomPadding(),
                        ) {
                            RewindMap(
                                mapModel = graph.mapModel,
                                imageLoader = graph.imageLoader,
                                scheme = appState.gradientScheme,
                                focusRequests = graph.focusRequests,
                                openClusterPreviews = graph.openClusterPreviews,
                                sorting = sorting,
                                onSortingChange = { graph.imageSorting.value = it },
                                onImageClick = {
                                    graph.appModel(
                                        AppAction.ImageDetails.Present(it, THUMBNAIL_SOURCE),
                                    )
                                },
                                onAnnotationClick = { annotation ->
                                    presentAnnotation(annotation) { graph.appModel(it) }
                                },
                                onLocalClusterClick = { cluster ->
                                    graph.appModel(
                                        AppAction.ImageList.Present(
                                            cluster.images,
                                            R.string.cluster,
                                        ),
                                    )
                                },
                                onSearchClick = { graph.appModel(AppAction.Search.Present) },
                                onShowList = {
                                    graph.appModel(
                                        AppAction.ImageList.Present(it, R.string.on_the_map),
                                    )
                                },
                                // Port of iOS's `.task { if appStore.onboardingStore == nil { … } }`: while
                                // the onboarding is up the map must NOT announce itself, or the system
                                // location dialog would pop over the welcome screen — something iOS never
                                // does. Finishing the onboarding sends the action by hand instead (see
                                // `AppGraph.onFinish`).
                                onMapLoaded = {
                                    if (appState.onboardingModel == null) {
                                        graph.mapModel(MapAction.External.Ui.MapViewLoaded)
                                    }
                                },
                                handlesBack = appState.selectedTab == AppTab.Map,
                                modifier = Modifier.fillMaxSize(),
                            )
                            when (appState.selectedTab) {
                                AppTab.Map -> Unit
                                AppTab.Favorites ->
                                    tabStates.SaveableStateProvider(AppTab.Favorites) {
                                        ImageListView(
                                            model = graph.favoritesList,
                                            scheme = appState.gradientScheme,
                                            maxRange = maxRange,
                                            onDismiss = null,
                                            onImageClick = {
                                                graph.appModel(
                                                    AppAction.ImageDetails.Present(
                                                        it,
                                                        THUMBNAIL_SOURCE,
                                                    ),
                                                )
                                            },
                                        )
                                    }
                                AppTab.Settings -> appState.settingsModel?.let { SettingsView(it) }
                            }
                        }
                    }
                }
                BackHandler(enabled = appState.selectedTab != AppTab.Map) {
                    graph.appModel(AppAction.SelectTab(AppTab.Map))
                }
            },
            overlays = {
                // Pin-opened details and the list are mutually-exclusive layers over the map; each
                // recedes the map automatically. Details opened from inside the list stack one higher
                // still (declared inside [ImageListView]).
                Overlay(
                    target = appState.previewedImage,
                    onBack = { graph.appModel(AppAction.ImageDetails.Dismiss) },
                ) { details ->
                    ImageDetailsView(
                        model = details,
                        scheme = appState.gradientScheme,
                        maxRange = maxRange,
                        onDismiss = { graph.appModel(AppAction.ImageDetails.Dismiss) },
                    )
                }

                Overlay(
                    target = appState.previewedList,
                    onBack = { graph.appModel(AppAction.ImageList.Dismiss) },
                ) { listModel ->
                    ImageListView(
                        model = listModel,
                        scheme = appState.gradientScheme,
                        maxRange = maxRange,
                        onDismiss = { graph.appModel(AppAction.ImageList.Dismiss) },
                        onImageClick = { listModel(ImageListAction.PresentImage(it)) },
                    )
                }

                // The place search is a peer of those two (iOS presents it as a sheet over the map;
                // here it is one more layer in the same stack, so back closes it the same way).
                Overlay(
                    target = appState.searchModel,
                    onBack = { graph.appModel(AppAction.Search.Dismiss) },
                ) { searchModel ->
                    SearchView(
                        model = searchModel,
                        onDismiss = { graph.appModel(AppAction.Search.Dismiss) },
                    )
                }

                // Declared last, so it is the topmost layer on a first launch. Like iOS's
                // `.fullScreenCover`, it cannot be backed out of — the only way on is the final
                // button, because a wizard the user skipped by reflex is a wizard they never saw.
                // A null `onBack` (rather than an empty one) takes the layer out of the gesture
                // altogether, so back falls through to the activity and minimises the app the way
                // the home gesture does on iOS; the wizard is still there on the way back.
                Overlay(
                    target = appState.onboardingModel,
                    onBack = null,
                ) { onboardingModel ->
                    OnboardingView(
                        model = onboardingModel,
                        scheme = appState.gradientScheme,
                    )
                }
            },
        )

        appState.alert?.let { params ->
            RewindAlert(params = params, onDismiss = { graph.appModel(AppAction.Alert.Dismiss) })
        }
    }
}

/**
 * Routes a tapped annotation to a details screen. An image opens itself; a server cluster opens the
 * representative image it was drawn from — but only reaches here when the "open cluster previews"
 * setting is on, since otherwise [RewindMap] zooms the map in instead. A local cluster never
 * arrives here at all (it opens the "Cluster" list through `onLocalClusterClick`).
 */
private fun presentAnnotation(
    annotation: AnnotationValue,
    dispatch: (AppAction) -> Unit,
) {
    val image =
        when (annotation) {
            is AnnotationValue.Image -> annotation.value
            is AnnotationValue.Cluster -> annotation.value.preview
            is AnnotationValue.LocalCluster -> null
        }
    image?.let { dispatch(AppAction.ImageDetails.Present(it, THUMBNAIL_SOURCE)) }
}

@get:StringRes
private val AppTab.label: Int
    get() =
        when (this) {
            AppTab.Map -> R.string.map
            AppTab.Favorites -> R.string.list_favorites
            AppTab.Settings -> R.string.settings
        }

private fun AppTab.icon(selected: Boolean): ImageVector =
    when (this) {
        AppTab.Map -> if (selected) Icons.Rounded.Map else Icons.Outlined.Map
        AppTab.Favorites -> if (selected) Icons.Rounded.Star else Icons.Rounded.StarOutline
        AppTab.Settings -> if (selected) Icons.Rounded.Settings else Icons.Outlined.Settings
    }

@Composable
private fun TabBar(
    selected: AppTab,
    onSelect: (AppTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val compactHeight = isCompactHeight()
    val insets =
        WindowInsets.systemBars
            .union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
    val startInset = insets.asPaddingValues().calculateStartPadding(LocalLayoutDirection.current)
    val mapStart = verticalHingeStart()?.let { (it - startInset).coerceAtLeast(0.dp) } ?: 0.dp
    FloatingSurface(
        shape = CircleShape,
        modifier =
            modifier
                .windowInsetsPadding(insets)
                .padding(start = mapStart)
                .wrapContentWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                .widthIn(
                    max =
                        (if (compactHeight) StartItemWidth else ItemWidth) * AppTab.entries.size,
                ),
    ) {
        Row(Modifier.padding(4.dp).fillMaxWidth().selectableGroup()) {
            val colors = ShortNavigationBarItemDefaults.colors()
            AppTab.entries.forEach { tab ->
                val isSelected = tab == selected
                val fraction by animateFloatAsState(if (isSelected) 1f else 0f)

                fun mix(
                    from: Color,
                    to: Color,
                ) = lerp(from, to, fraction)
                val interactionSource = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .weight(1f)
                        .selectable(
                            selected = isSelected,
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Tab,
                            onClick = { onSelect(tab) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .clip(CircleShape)
                            .background(mix(Color.Transparent, colors.selectedIndicatorColor))
                            .indication(interactionSource, ripple()),
                    )
                    val content = @Composable {
                        val tint = mix(colors.unselectedIconColor, colors.selectedIconColor)
                        Icon(tab.icon(isSelected), null, Modifier.size(28.dp), tint)
                        Text(
                            stringResource(tab.label),
                            modifier = Modifier.padding(horizontal = 2.dp),
                            color = mix(colors.unselectedTextColor, colors.selectedTextColor),
                            maxLines = 1,
                            style = MaterialTheme.typography.labelMedium,
                            lineHeight = 12.sp,
                            autoSize = TextAutoSize.StepBased(5.sp, 10.sp),
                        )
                    }
                    if (compactHeight) {
                        Row(
                            Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) { content() }
                    } else {
                        Column(
                            Modifier.padding(vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) { content() }
                    }
                }
            }
        }
    }
}

private val ItemWidth = 96.dp
private val StartItemWidth = 136.dp
