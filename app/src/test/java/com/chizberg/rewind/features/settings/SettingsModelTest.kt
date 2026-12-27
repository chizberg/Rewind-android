@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.chizberg.rewind.features.settings

import com.chizberg.rewind.core.redux.Property
import com.chizberg.rewind.core.redux.Variable
import com.chizberg.rewind.core.util.Haptics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsModelTest {
    @Test
    fun initialIconComesFromTheProperty() =
        reducerTest { scope ->
            val model = settingsModel(scope, Property({ AppIcon.PhotoPlenka }, {}))

            assertEquals(AppIcon.PhotoPlenka, model.state.value.icon)
        }

    @Test
    fun iconSelectedAppliesTheIconAndPlaysSelection() =
        reducerTest { scope ->
            var applied = AppIcon.RewindSimple
            val haptics = HapticsSpy()
            val model = settingsModel(scope, Property({ applied }, { applied = it }), haptics)

            model(SettingsAction.IconSelected(AppIcon.CameraRoll))
            advanceUntilIdle()

            assertEquals(AppIcon.CameraRoll, applied)
            assertEquals(AppIcon.CameraRoll, model.state.value.icon)
            assertEquals(1, haptics.selections)
        }

    @Test
    fun failureShowsAnAlertAndKeepsTheIcon() =
        reducerTest { scope ->
            val model =
                settingsModel(
                    scope,
                    Property({ AppIcon.RewindMap }, { error("Component not found") }),
                )

            model(SettingsAction.IconSelected(AppIcon.CameraRoll))
            advanceUntilIdle()

            assertEquals(AppIcon.RewindMap, model.state.value.icon)
            assertEquals(
                "Unable to set icon",
                model.state.value.alert
                    ?.title,
            )
            assertEquals(
                "IllegalStateException: Component not found",
                model.state.value.alert
                    ?.message,
            )
        }

    @Test
    fun dismissClearsTheAlert() =
        reducerTest { scope ->
            val model =
                settingsModel(scope, Property({ AppIcon.RewindSimple }, { error("Failed") }))
            model(SettingsAction.IconSelected(AppIcon.RewindMap))
            advanceUntilIdle()

            model(SettingsAction.Alert.Dismiss)

            assertNull(model.state.value.alert)
        }

    private fun settingsModel(
        scope: CoroutineScope,
        appIcon: Property<AppIcon>,
        haptics: Haptics = Haptics.None,
    ): SettingsModel =
        makeSettingsViewModel(
            settings = Property({ SettingsState() }, {}),
            urlOpener = {},
            scope = scope,
            haptics = haptics,
            pushScreen = {},
            isLastScreen = Variable { true },
            appIcon = appIcon,
        )

    private class HapticsSpy : Haptics {
        var selections = 0

        override fun success() = Unit

        override fun error() = Unit

        override fun selection() {
            selections++
        }

        override fun impactLight() = Unit
    }
}

private fun reducerTest(body: suspend TestScope.(scope: CoroutineScope) -> Unit) =
    runTest {
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler))
        try {
            body(scope)
        } finally {
            scope.cancel()
        }
    }
