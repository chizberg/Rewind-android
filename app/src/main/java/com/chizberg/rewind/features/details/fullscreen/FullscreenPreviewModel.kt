package com.chizberg.rewind.features.details.fullscreen

import com.chizberg.rewind.app.AlertParams
import com.chizberg.rewind.app.TransitionSource
import com.chizberg.rewind.app.errorAlert
import com.chizberg.rewind.colorization.image.ArgbImage
import com.chizberg.rewind.core.redux.AsyncEffect
import com.chizberg.rewind.core.redux.Reducer
import com.chizberg.rewind.core.redux.ViewStore
import com.chizberg.rewind.core.redux.viewStore
import com.chizberg.rewind.domain.ModelImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope

data class FullscreenPreviewState(
    val image: ModelImage,
    val colorized: ArgbImage?,
    val savesCount: Int,
    val source: TransitionSource,
    val alert: AlertParams? = null,
    val controlsHidden: Boolean = false,
)

sealed interface FullscreenPreviewAction {
    sealed interface UI : FullscreenPreviewAction {
        data object SaveImage : UI

        data object DismissAlert : UI

        data class SetControlsHidden(
            val hidden: Boolean,
        ) : UI
    }

    sealed interface Internal : FullscreenPreviewAction {
        data object ImageSaved : Internal

        data class SaveFailed(
            val error: Exception,
        ) : Internal
    }
}

typealias FullscreenPreviewModel = Reducer<FullscreenPreviewState, FullscreenPreviewAction>
typealias FullscreenPreviewStore = ViewStore<FullscreenPreviewState, FullscreenPreviewAction.UI>

@Suppress("TooGenericExceptionCaught")
fun makeFullscreenPreviewStore(
    image: ModelImage,
    colorized: ArgbImage?,
    savesCount: Int,
    saveImage: suspend () -> Unit,
    source: TransitionSource,
    scope: CoroutineScope,
): FullscreenPreviewStore {
    val model =
        FullscreenPreviewModel(
            initial =
                FullscreenPreviewState(
                    image = image,
                    colorized = colorized,
                    savesCount = savesCount,
                    source = source,
                ),
            scope = scope,
        ) { state, action, _, asyncEffect ->
            when (action) {
                FullscreenPreviewAction.UI.SaveImage -> {
                    asyncEffect(
                        AsyncEffect.perform { send ->
                            try {
                                saveImage()
                                send(FullscreenPreviewAction.Internal.ImageSaved)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                send(FullscreenPreviewAction.Internal.SaveFailed(e))
                            }
                        },
                    )
                    state
                }
                FullscreenPreviewAction.UI.DismissAlert -> state.copy(alert = null)
                is FullscreenPreviewAction.UI.SetControlsHidden ->
                    state.copy(controlsHidden = action.hidden)
                FullscreenPreviewAction.Internal.ImageSaved ->
                    state.copy(savesCount = state.savesCount + 1)
                is FullscreenPreviewAction.Internal.SaveFailed ->
                    state.copy(alert = errorAlert("Unable to save image", action.error))
            }
        }
    return model.viewStore.bimap(state = { it }, action = { it })
}
