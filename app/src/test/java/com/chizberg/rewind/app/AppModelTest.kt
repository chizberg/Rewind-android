package com.chizberg.rewind.app

import com.chizberg.rewind.core.redux.Property
import com.chizberg.rewind.core.redux.Variable
import com.chizberg.rewind.domain.Coordinate
import com.chizberg.rewind.domain.GradientScheme
import com.chizberg.rewind.domain.ImageSorting
import com.chizberg.rewind.features.imagelist.ImageListKind
import com.chizberg.rewind.features.imagelist.makeImageListModel
import com.chizberg.rewind.features.map.CameraFocus
import com.chizberg.rewind.features.settings.AppIcon
import com.chizberg.rewind.features.settings.SettingsState
import com.chizberg.rewind.features.settings.makeSettingsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class AppModelTest {
    @Test
    fun showOnMapSelectsMapPopsToRootAndFocuses() =
        runTest {
            val calls = mutableListOf<String>()
            val focused = mutableListOf<CameraFocus>()
            val model =
                appModel(
                    backgroundScope,
                    focusCamera = {
                        calls += "focus"
                        focused += it
                    },
                    popToRoot = { calls += "popToRoot" },
                )
            val coordinate = Coordinate(55.75, 37.62)

            model(AppAction.SelectTab(AppTab.Favorites))
            model(AppAction.ShowOnMap(coordinate))

            assertEquals(AppTab.Map, model.state.value.selectedTab)
            assertEquals(listOf("popToRoot", "focus"), calls)
            assertEquals(listOf(CameraFocus(coordinate, 17f)), focused)
        }

    @Test
    fun returningToTheRootRequestsReviewOnce() =
        runTest {
            val scope = CoroutineScope(StandardTestDispatcher(testScheduler))
            var reviewRequests = 0
            val model = appModel(scope, requestReview = { reviewRequests++ })
            val screen =
                Screen(
                    Screen.Value.List(
                        makeImageListModel(
                            title = 0,
                            kind = ImageListKind.CLUSTER,
                            source = null,
                            images = emptyList(),
                            listUpdates = emptyFlow(),
                            imageDetailsFactory = { _, _ -> error("unused") },
                            sorting = null,
                            pushScreen = {},
                            isLastScreen = Variable { true },
                            scope = scope,
                        ),
                    ),
                )

            model(AppAction.Navigation.StackChanged(listOf(screen)))
            model(AppAction.Navigation.StackChanged(emptyList()))
            model(AppAction.Navigation.StackChanged(emptyList()))
            advanceUntilIdle()

            assertEquals(1, reviewRequests)
            scope.cancel()
        }

    @Test
    fun reselectingSettingsKeepsItsModelAndComingBackRebuildsIt() =
        runTest {
            val model = appModel(backgroundScope)

            model(AppAction.SelectTab(AppTab.Settings))
            val first = model.state.value.settingsModel
            model(AppAction.SelectTab(AppTab.Settings))
            assertSame(first, model.state.value.settingsModel)

            model(AppAction.SelectTab(AppTab.Map))
            assertNull(model.state.value.settingsModel)
            model(AppAction.SelectTab(AppTab.Settings))
            assertNotNull(model.state.value.settingsModel)
            assertNotSame(first, model.state.value.settingsModel)
        }

    private fun appModel(
        scope: CoroutineScope,
        focusCamera: (CameraFocus) -> Unit = {},
        popToRoot: () -> Unit = {},
        requestReview: () -> Unit = {},
    ): AppModel {
        var sorting = ImageSorting.DateAscending
        return makeAppModel(
            imageDetailsFactory = { _, _ -> error("unused") },
            searchModelFactory = { error("unused") },
            settingsModelFactory = {
                makeSettingsViewModel(
                    Property({ SettingsState() }, {}),
                    {},
                    scope,
                    pushScreen = {},
                    isLastScreen = Variable { true },
                    appIcon = Property({ AppIcon.RewindSimple }, {}),
                )
            },
            onboardingModel = null,
            sorting = Property({ sorting }, { sorting = it }),
            focusCamera = focusCamera,
            requestReview = requestReview,
            initialGradientScheme = GradientScheme.Rewind,
            pushScreen = {},
            popToRoot = popToRoot,
            openedScreens = Variable { emptyList() },
            scope = scope,
        )
    }
}
