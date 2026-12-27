package com.chizberg.rewind.app

import androidx.annotation.StringRes
import com.chizberg.rewind.core.redux.AsyncEffect
import com.chizberg.rewind.core.redux.Property
import com.chizberg.rewind.core.redux.Reducer
import com.chizberg.rewind.core.redux.Variable
import com.chizberg.rewind.domain.Coordinate
import com.chizberg.rewind.domain.GradientScheme
import com.chizberg.rewind.domain.ImageSorting
import com.chizberg.rewind.domain.ModelImage
import com.chizberg.rewind.features.imagelist.ImageListKind
import com.chizberg.rewind.features.imagelist.makeImageListScreen
import com.chizberg.rewind.features.map.CameraFocus
import com.chizberg.rewind.features.onboarding.OnboardingModel
import com.chizberg.rewind.features.search.SearchModel
import com.chizberg.rewind.features.settings.SettingsModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.emptyFlow

/** The app-level navigation reducer. Port of iOS `AppModel`. */
typealias AppModel = Reducer<AppState, AppAction>

private const val SHOW_ON_MAP_ZOOM = 17f

enum class AppTab { Map, Favorites, Settings }

/**
 * State-managed overlays over the map. Port of iOS `AppState`: the first-run onboarding, the place
 * search, an app-level alert, the active tint scheme, and the screens pushed over the map.
 *
 * Divergence: no `Identified` wrapper — Compose keys overlays off content presence, so a nullable
 * child model is enough.
 *
 * [onboardingModel] is the odd one: it is seeded non-null at construction (and only then) when the
 * "already shown" flag says so — iOS does the same, `makeOnboardingViewModel` returning nil being
 * the gate — so it has no `present` action, only a dismiss.
 */
data class AppState(
    val gradientScheme: GradientScheme,
    val selectedTab: AppTab = AppTab.Map,
    val settingsModel: SettingsModel? = null,
    val onboardingModel: OnboardingModel? = null,
    val searchModel: SearchModel? = null,
    val alert: AlertParams? = null,
    val navigationPath: List<Screen> = emptyList(),
)

sealed interface AppAction {
    sealed interface ImageDetails : AppAction {
        data class Present(
            val image: ModelImage,
            val source: TransitionSource,
        ) : ImageDetails
    }

    /**
     * The image-list overlay. Port of iOS `AppAction.ImageList`. [Present] carries a resolved title
     * resource (the local-cluster "Cluster" list).
     */
    sealed interface ImageList : AppAction {
        data class Present(
            val images: List<ModelImage>,
            val kind: ImageListKind,
            val source: TransitionSource?,
            @StringRes val title: Int,
        ) : ImageList
    }

    /**
     * The place-search overlay. Port of iOS `AppAction.Search`: [Present] builds a *fresh* model
     * every time (the typed query and its suggests do not survive a close), [Dismiss] drops it.
     */
    sealed interface Search : AppAction {
        data object Present : Search

        data object Dismiss : Search
    }

    data class SelectTab(
        val tab: AppTab,
    ) : AppAction

    data class ShowOnMap(
        val coordinate: Coordinate,
    ) : AppAction

    /** The onboarding overlay. Port of iOS `AppAction.Onboarding`: dismiss only (see [AppState]). */
    sealed interface Onboarding : AppAction {
        data object Dismiss : Onboarding
    }

    sealed interface Alert : AppAction {
        data class Present(
            val params: AlertParams?,
        ) : Alert

        data object Dismiss : Alert
    }

    data class SetGradientScheme(
        val scheme: GradientScheme,
    ) : AppAction

    sealed interface Navigation : AppAction {
        data class StackChanged(
            val path: List<Screen>,
        ) : Navigation

        data object PopToRoot : Navigation
    }

    sealed interface Internal : AppAction {
        data object NavigatedToRoot : Internal
    }
}

/** Builds the details screen for a tapped image. Port of iOS `ImageDetailsFactory`. */
typealias ImageDetailsFactory = (ModelImage, TransitionSource) -> Screen

/** Builds a [SearchModel] for one opening of the search screen. Port of iOS `searchModelFactory`. */
typealias SearchModelFactory = () -> SearchModel

/** Builds a [SettingsModel] for one opening of the settings screen (iOS's own factory param). */
typealias SettingsModelFactory = () -> SettingsModel

/**
 * Builds the app reducer. Port of iOS `makeAppModel`.
 *
 * Divergence: iOS `navigatedToRoot` also fires `performMapAction(.previewClosed)` to deselect the
 * tapped MapKit annotation. Our annotations aren't a MapKit selection (a tap is a transient gesture,
 * no selection state to clear), so it only pokes [requestReview] — the store-review counter
 * (`ReviewPrompter`).
 *
 * [onboardingModel] is passed in already built — or null when the flag says it has been seen (iOS
 * hands `makeAppModel` the same optional) — and simply seeds the initial state.
 */
@Suppress("LongParameterList")
fun makeAppModel(
    imageDetailsFactory: ImageDetailsFactory,
    searchModelFactory: SearchModelFactory,
    settingsModelFactory: SettingsModelFactory,
    onboardingModel: OnboardingModel?,
    sorting: Property<ImageSorting>,
    focusCamera: (CameraFocus) -> Unit,
    requestReview: () -> Unit,
    initialGradientScheme: GradientScheme,
    pushScreen: (Screen) -> Unit,
    popToRoot: () -> Unit,
    openedScreens: Variable<List<Screen>>,
    scope: CoroutineScope,
): AppModel =
    Reducer(
        initial =
            AppState(
                gradientScheme = initialGradientScheme,
                onboardingModel = onboardingModel,
            ),
        scope = scope,
    ) { state, action, effect, asyncEffect ->
        when (action) {
            is AppAction.ImageDetails.Present -> {
                if (openedScreens.value.isEmpty()) {
                    val screen = imageDetailsFactory(action.image, action.source)
                    effect { pushScreen(screen) }
                }
                state
            }

            is AppAction.ImageList.Present -> {
                if (openedScreens.value.isEmpty()) {
                    val screen =
                        makeImageListScreen(
                            title = action.title,
                            kind = action.kind,
                            source = action.source,
                            images = action.images,
                            listUpdates = emptyFlow(),
                            imageDetailsFactory = imageDetailsFactory,
                            sorting = sorting,
                            pushScreen = pushScreen,
                            openedScreens = openedScreens,
                            scope = scope,
                        )
                    effect { pushScreen(screen) }
                }
                state
            }

            AppAction.Search.Present -> state.copy(searchModel = searchModelFactory())

            AppAction.Search.Dismiss -> state.copy(searchModel = null)

            is AppAction.SelectTab ->
                when (action.tab) {
                    state.selectedTab -> state
                    AppTab.Settings ->
                        state.copy(selectedTab = action.tab, settingsModel = settingsModelFactory())
                    else -> state.copy(selectedTab = action.tab, settingsModel = null)
                }

            is AppAction.ShowOnMap -> {
                effect {
                    popToRoot()
                    focusCamera(CameraFocus(action.coordinate, SHOW_ON_MAP_ZOOM))
                }
                state.copy(selectedTab = AppTab.Map, settingsModel = null)
            }

            AppAction.Onboarding.Dismiss -> state.copy(onboardingModel = null)

            is AppAction.Alert.Present -> action.params?.let { state.copy(alert = it) } ?: state

            AppAction.Alert.Dismiss -> state.copy(alert = null)

            is AppAction.SetGradientScheme -> state.copy(gradientScheme = action.scheme)

            is AppAction.Navigation.StackChanged -> {
                if (state.navigationPath.isNotEmpty() && action.path.isEmpty()) {
                    asyncEffect(
                        AsyncEffect.anotherAction(action = AppAction.Internal.NavigatedToRoot),
                    )
                }
                state.copy(navigationPath = action.path)
            }

            AppAction.Navigation.PopToRoot -> {
                effect { popToRoot() }
                state
            }

            AppAction.Internal.NavigatedToRoot -> {
                effect { requestReview() }
                state
            }
        }
    }
