package com.chizberg.rewind.app

import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chizberg.rewind.domain.GradientScheme
import com.chizberg.rewind.features.colorization.ColorizationPickerModel
import com.chizberg.rewind.features.colorization.ui.ColorizationPickerScreen
import com.chizberg.rewind.features.comparison.ComparisonViewDeps
import com.chizberg.rewind.features.comparison.ui.ComparisonScreen
import com.chizberg.rewind.features.details.ImageDetailsAction
import com.chizberg.rewind.features.details.ImageDetailsModel
import com.chizberg.rewind.features.details.fullscreen.FullscreenPreview
import com.chizberg.rewind.features.details.fullscreen.FullscreenPreviewStore
import com.chizberg.rewind.features.details.ui.ImageDetailsView
import com.chizberg.rewind.features.imagelist.ImageListAction
import com.chizberg.rewind.features.imagelist.ImageListModel
import com.chizberg.rewind.features.imagelist.ui.ImageListView
import java.util.UUID

class Screen(
    val value: Value,
    val id: UUID = UUID.randomUUID(),
) {
    sealed interface Value {
        data class Image(
            val model: ImageDetailsModel,
        ) : Value

        data class List(
            val model: ImageListModel,
        ) : Value

        data class Comparison(
            val deps: ComparisonViewDeps,
        ) : Value

        data class FullscreenPreview(
            val store: FullscreenPreviewStore,
        ) : Value

        data class ColorizationPicker(
            val model: ColorizationPickerModel,
        ) : Value
    }

    override fun equals(other: Any?): Boolean = other is Screen && other.id == id

    override fun hashCode(): Int = id.hashCode()

    val transitionSource: TransitionSource?
        get() =
            when (value) {
                is Value.Image -> value.model.state.value.source
                is Value.List -> value.model.state.value.source
                is Value.Comparison -> value.deps.model.state.value.source
                is Value.FullscreenPreview -> value.store.current.source
                is Value.ColorizationPicker -> null
            }

    fun close() {
        when (value) {
            is Value.Image -> value.model(ImageDetailsAction.Closed)
            is Value.List, is Value.FullscreenPreview, is Value.ColorizationPicker -> Unit
            is Value.Comparison -> value.deps.close()
        }
    }
}

@Composable
fun Screen.statusBarHidden(): Boolean =
    when (value) {
        is Screen.Value.Image, is Screen.Value.List, is Screen.Value.ColorizationPicker -> false
        is Screen.Value.Comparison -> true
        is Screen.Value.FullscreenPreview ->
            value.store.state
                .collectAsStateWithLifecycle()
                .value.controlsHidden
    }

@Composable
fun Screen.View(
    scheme: GradientScheme,
    maxRange: IntRange,
    onBack: () -> Unit,
) {
    when (value) {
        is Screen.Value.Image ->
            ImageDetailsView(
                model = value.model,
                scheme = scheme,
                maxRange = maxRange,
                onDismiss = onBack,
            )
        is Screen.Value.List ->
            ImageListView(
                model = value.model,
                scheme = scheme,
                maxRange = maxRange,
                onDismiss = onBack,
                onImageClick = { value.model(ImageListAction.PresentImage(it)) },
            )
        is Screen.Value.Comparison -> ComparisonScreen(deps = value.deps, onDismiss = onBack)
        is Screen.Value.FullscreenPreview -> FullscreenPreview(store = value.store, onBack = onBack)
        is Screen.Value.ColorizationPicker ->
            ColorizationPickerScreen(model = value.model, onDismiss = onBack)
    }
}
