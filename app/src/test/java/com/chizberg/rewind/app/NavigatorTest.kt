package com.chizberg.rewind.app

import com.chizberg.rewind.core.redux.Variable
import com.chizberg.rewind.features.imagelist.ImageListKind
import com.chizberg.rewind.features.imagelist.makeImageListModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class NavigatorTest {
    private val closed = mutableListOf<Screen>()
    private val navigator = Navigator(close = { closed += it })

    @Test
    fun screenPoppedBeforeItWasShownClosesImmediately() =
        runTest {
            val screen = screen(backgroundScope)

            navigator.push(screen)
            navigator.pop(screen.id)

            assertEquals(listOf(screen), closed)
            assertEquals(emptyList<Screen>(), navigator.layers.value.leaving)
        }

    @Test
    fun poppedScreenClosesOnlyAfterItsExitIsConfirmed() =
        runTest {
            val screen = screen(backgroundScope)
            navigator.push(screen)
            navigator.didAppear(screen.id)

            navigator.pop(screen.id)
            assertEquals(emptyList<Screen>(), closed)
            assertEquals(listOf(screen), navigator.layers.value.leaving)

            navigator.didHide(screen.id)
            assertEquals(listOf(screen), closed)
            assertEquals(emptyList<Screen>(), navigator.layers.value.leaving)
        }

    @Test
    fun backForAScreenNoLongerOnTopIsIgnored() =
        runTest {
            val bottom = screen(backgroundScope)
            val top = screen(backgroundScope)
            navigator.push(bottom)
            navigator.push(top)

            navigator.pop(top.id)
            navigator.pop(top.id)

            assertEquals(listOf(bottom), navigator.screens)
        }

    @Test
    fun popToRootClosesBuriedScreensAtOnceAndKeepsOnlyTheTopLeaving() =
        runTest {
            val first = screen(backgroundScope)
            val second = screen(backgroundScope)
            val third = screen(backgroundScope)
            listOf(first, second, third).forEach {
                navigator.push(it)
                navigator.didAppear(it.id)
            }

            navigator.popToRoot()

            assertEquals(listOf(first, second), closed)
            assertEquals(emptyList<Screen>(), navigator.screens)
            assertEquals(listOf(third), navigator.layers.value.leaving)
        }

    @Test
    fun listenerSeesEveryStackChangeSynchronously() =
        runTest {
            val seen = mutableListOf<List<Screen>>()
            navigator.addListener { seen += it }
            val screen = screen(backgroundScope)

            navigator.push(screen)
            navigator.pop(screen.id)

            assertEquals(listOf(listOf(screen), emptyList()), seen)
        }

    @Test
    fun flushClosesScreensStillLeaving() =
        runTest {
            val screen = screen(backgroundScope)
            navigator.push(screen)
            navigator.didAppear(screen.id)
            navigator.pop(screen.id)

            navigator.flushLeaving()

            assertEquals(listOf(screen), closed)
            assertEquals(emptyList<Screen>(), navigator.layers.value.leaving)
        }

    private fun screen(scope: CoroutineScope): Screen =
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
}
