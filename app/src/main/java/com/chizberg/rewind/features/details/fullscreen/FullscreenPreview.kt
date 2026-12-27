package com.chizberg.rewind.features.details.fullscreen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chizberg.rewind.R
import com.chizberg.rewind.app.RewindAlert
import com.chizberg.rewind.features.details.ui.saveIcon
import com.chizberg.rewind.features.map.ui.LocalRewindImageLoader
import com.chizberg.rewind.features.map.ui.rememberRewindImageRequest
import com.chizberg.rewind.network.ImageQuality
import com.chizberg.rewind.ui.FloatingTopBar
import com.chizberg.rewind.ui.OverlayButton
import com.chizberg.rewind.ui.SavedBanner
import com.chizberg.rewind.ui.rememberImageBitmap
import me.saket.telephoto.zoomable.ZoomSpec
import me.saket.telephoto.zoomable.coil3.ZoomableAsyncImage
import me.saket.telephoto.zoomable.rememberZoomableImageState
import me.saket.telephoto.zoomable.rememberZoomableState

/**
 * The full-screen photo viewer. Port of iOS `ZoomableImageScreen`, whose feel comes from a
 * `UIScrollView`: the pan is bounded by the photo's own edges, it flings and settles, a double tap
 * zooms, and the chrome hides while zoomed. A `Modifier.transformable` gives none of that — the
 * earlier one panned into empty black and stopped dead on release — so the gestures come from
 * telephoto (the option M9 left open), which models exactly that scroll view.
 *
 * It is a layer of this composition, not a `Dialog`: a dialog gets its own window, which neither
 * inherits our edge-to-edge flags nor the activity's cutout mode, and left a band of untouched
 * screen under the status bar. As a layer it also joins the app's overlay stack — the same
 * enter/exit and predictive-back as the details screen it opens from.
 */
@Composable
fun FullscreenPreview(
    store: FullscreenPreviewStore,
    onBack: () -> Unit,
) {
    val state by store.state.collectAsStateWithLifecycle()
    val image = state.image
    val savesCount = state.savesCount
    // How deep the zoom goes. iOS stops at `max(image.size / frame.size)` — and `UIImage.size` is
    // in POINTS for a network-decoded image (scale 1), so its limit is one image pixel per point:
    // on a 3× screen, three device pixels per image pixel. telephoto's factor is against the
    // photo's own pixels, and Android's point is the dp, so the same limit is exactly the density.
    // (iOS also floors its cap at 1.2× the fitted size, which telephoto can't express — it floors
    // at the fitted size itself — so a scan smaller than the screen simply doesn't zoom here.)
    val maxZoom = LocalDensity.current.density
    val zoomable = rememberZoomableState(ZoomSpec(maxZoomFactor = maxZoom))
    val imageState = rememberZoomableImageState(zoomable)
    val controlsHidden = state.controlsHidden

    // iOS: leaving 1× hides the chrome, returning to 1× brings it back; a tap toggles it either way.
    val zoomed = (zoomable.zoomFraction ?: 0f) > 0f
    LaunchedEffect(zoomed) { store(FullscreenPreviewAction.UI.SetControlsHidden(zoomed)) }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val request =
            rememberRewindImageRequest(
                path = image.imagePath,
                quality = ImageQuality.High,
                placeholderQuality = ImageQuality.Medium,
            )
        // iOS opens the viewer on `displayedImage`: the colorized photo while it is on screen.
        val colorizedBitmap = rememberImageBitmap(state.colorized)?.asAndroidBitmap()
        ZoomableAsyncImage(
            model = colorizedBitmap ?: request,
            contentDescription = image.title,
            modifier = Modifier.fillMaxSize(),
            state = imageState,
            imageLoader = LocalRewindImageLoader.current,
            onClick = { store(FullscreenPreviewAction.UI.SetControlsHidden(!controlsHidden)) },
        )
        if (!imageState.isImageDisplayed && !imageState.isPlaceholderDisplayed) {
            CircularProgressIndicator(Modifier.align(Alignment.Center))
        }
        // iOS `HStack { BackButton(); Spacer(); OverlayButton(save) }` over the photo.
        AnimatedVisibility(
            visible = !controlsHidden,
            modifier = Modifier.align(Alignment.TopCenter),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            FloatingTopBar(onBack = onBack) {
                OverlayButton(
                    icon = saveIcon(isImageSaved = savesCount > 0),
                    contentDescription = stringResource(R.string.action_save_image),
                    onClick = { store(FullscreenPreviewAction.UI.SaveImage) },
                )
            }
        }
        // iOS `ZoomableImageScreen`: the banner sits outside the controls' fade, so it shows even
        // when a zoomed-in photo has hidden them.
        SavedBanner(
            savesCount = savesCount,
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .safeDrawingPadding()
                    .padding(top = 5.dp),
        )
    }

    state.alert?.let { params ->
        RewindAlert(params = params, onDismiss = { store(FullscreenPreviewAction.UI.DismissAlert) })
    }
}
