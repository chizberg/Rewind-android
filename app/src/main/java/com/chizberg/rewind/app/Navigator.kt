package com.chizberg.rewind.app

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID

class Navigator(
    private val close: (Screen) -> Unit,
) {
    data class Layers(
        val screens: List<Screen> = emptyList(),
        val leaving: List<Screen> = emptyList(),
    )

    private val stack = MutableStateFlow(Layers())
    val layers: StateFlow<Layers> = stack
    val screens: List<Screen> get() = stack.value.screens

    private val appeared = HashSet<UUID>()
    private val listeners = ArrayList<(List<Screen>) -> Unit>()

    fun addListener(listener: (List<Screen>) -> Unit) {
        listeners += listener
    }

    fun push(screen: Screen) {
        val layers = stack.value
        require(screen !in layers.screens && screen !in layers.leaving)
        updateStack(layers.copy(screens = layers.screens + screen))
    }

    fun pop(id: UUID) {
        val layers = stack.value
        val top = layers.screens.lastOrNull()
        if (top?.id != id) return
        updateStack(leave(top, layers.copy(screens = layers.screens.dropLast(1))))
    }

    fun popToRoot() {
        val layers = stack.value
        val top = layers.screens.lastOrNull() ?: return
        layers.screens.dropLast(1).forEach(::closeNow)
        updateStack(leave(top, layers.copy(screens = emptyList())))
    }

    fun didAppear(id: UUID) {
        if (stack.value.screens.any { it.id == id }) appeared += id
    }

    fun didHide(id: UUID) {
        val layers = stack.value
        val screen = layers.leaving.find { it.id == id } ?: return
        stack.value = layers.copy(leaving = layers.leaving - screen)
        closeNow(screen)
    }

    fun flushLeaving() {
        val leaving = stack.value.leaving
        stack.value = stack.value.copy(leaving = emptyList())
        leaving.forEach(::closeNow)
    }

    private fun leave(
        screen: Screen,
        layers: Layers,
    ): Layers =
        if (screen.id in appeared) {
            layers.copy(leaving = layers.leaving + screen)
        } else {
            closeNow(screen)
            layers
        }

    private fun closeNow(screen: Screen) {
        appeared -= screen.id
        close(screen)
    }

    private fun updateStack(layers: Layers) {
        stack.value = layers
        listeners.forEach { it(layers.screens) }
    }
}
