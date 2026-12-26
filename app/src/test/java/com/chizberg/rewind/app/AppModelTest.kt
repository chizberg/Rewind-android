package com.chizberg.rewind.app

import com.chizberg.rewind.R
import com.chizberg.rewind.core.redux.Property
import com.chizberg.rewind.domain.Coordinate
import com.chizberg.rewind.domain.GradientScheme
import com.chizberg.rewind.domain.ImageSorting
import com.chizberg.rewind.features.map.CameraFocus
import com.chizberg.rewind.features.settings.SettingsState
import com.chizberg.rewind.features.settings.makeSettingsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class AppModelTest {
    @Test
    fun showOnMapSelectsMapClosesOverlaysAndFocuses() =
        runTest {
            val focused = mutableListOf<CameraFocus>()
            val model = appModel(backgroundScope, focusCamera = { focused += it })
            val coordinate = Coordinate(55.75, 37.62)

            model(AppAction.SelectTab(AppTab.Favorites))
            model(AppAction.ImageList.Present(emptyList(), R.string.cluster))
            model(AppAction.ShowOnMap(coordinate))

            assertEquals(AppTab.Map, model.state.value.selectedTab)
            assertNull(model.state.value.previewedList)
            assertEquals(listOf(CameraFocus(coordinate, 17f)), focused)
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
    ): AppModel {
        var sorting = ImageSorting.DateAscending
        return makeAppModel(
            imageDetailsFactory = { _, _ -> error("unused") },
            searchModelFactory = { error("unused") },
            settingsModelFactory = {
                makeSettingsViewModel(Property({ SettingsState() }, {}), {}, scope)
            },
            onboardingModel = null,
            sorting = Property({ sorting }, { sorting = it }),
            focusCamera = focusCamera,
            requestReview = {},
            initialGradientScheme = GradientScheme.Rewind,
            scope = scope,
        )
    }
}
