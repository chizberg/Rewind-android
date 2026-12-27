package com.chizberg.rewind.features.imagelist

import androidx.annotation.StringRes
import com.chizberg.rewind.app.ImageDetailsFactory
import com.chizberg.rewind.app.Screen
import com.chizberg.rewind.app.TransitionSource
import com.chizberg.rewind.core.redux.Property
import com.chizberg.rewind.core.redux.Reducer
import com.chizberg.rewind.core.redux.Variable
import com.chizberg.rewind.domain.ImageSorting
import com.chizberg.rewind.domain.ModelImage
import com.chizberg.rewind.domain.sorted
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import java.util.UUID

/** The grid-list reducer. Port of iOS `ImageListModel`. */
typealias ImageListModel = Reducer<ImageListState, ImageListAction>

enum class ImageListKind {
    REGION,
    FAVORITES,
    CLUSTER,
    REGION_FULLSCREEN_SNAPSHOT,
}

/**
 * One image-grid screen. Port of iOS `ImageListState`.
 *
 * Divergences from iOS:
 * - **`title` is a string resource id**, not a `LocalizedStringKey`; the view resolves it. A plain
 *   Int keeps this reducer JVM-only.
 * - **[sorting] `null`** means the sort menu is hidden entirely (the Favorites list).
 */
data class ImageListState(
    @StringRes val title: Int,
    val kind: ImageListKind,
    val source: TransitionSource?,
    val images: List<ModelImage>,
    val sorting: ImageSorting? = null,
)

sealed interface ImageListAction {
    data class PresentImage(
        val image: ModelImage,
    ) : ImageListAction

    data class UpdateImages(
        val images: List<ModelImage>,
    ) : ImageListAction

    data class SetSorting(
        val sorting: ImageSorting,
    ) : ImageListAction
}

@Suppress("LongParameterList")
fun makeImageListScreen(
    @StringRes title: Int,
    kind: ImageListKind,
    source: TransitionSource?,
    images: List<ModelImage>,
    listUpdates: Flow<List<ModelImage>>,
    imageDetailsFactory: ImageDetailsFactory,
    sorting: Property<ImageSorting>?,
    pushScreen: (Screen) -> Unit,
    openedScreens: Variable<List<Screen>>,
    scope: CoroutineScope,
): Screen {
    val id = UUID.randomUUID()
    val model =
        makeImageListModel(
            title = title,
            kind = kind,
            source = source,
            images = images,
            listUpdates = listUpdates,
            imageDetailsFactory = imageDetailsFactory,
            sorting = sorting,
            pushScreen = pushScreen,
            isLastScreen = openedScreens.map { it.lastOrNull()?.id == id },
            scope = scope,
        )
    return Screen(Screen.Value.List(model), id = id)
}

/**
 * Builds an image-list reducer. Port of iOS `makeImageListModel`.
 *
 * [listUpdates] feeds later images in (the Favorites and region lists are live; a pushed list
 * passes `emptyFlow()`). Important: it must NOT replay its current value — iOS uses VGSL `newValues`, which
 * delivers only emissions *after* subscription. A `StateFlow` replays its current value to every new
 * collector, so the Favorites caller passes `favoritesModel.state.drop(1)`; without the `drop(1)`
 * the first (unreversed) replay would immediately clobber the reversed initial [images] snapshot.
 * `UpdateImages` deliberately does NOT re-apply the current [sorting] (mirrors iOS): Favorites has
 * no sorting, and the region list's updates arrive already sorted by the map in the same order.
 *
 * Divergence from iOS: the **initial** [images] ARE sorted by the current [sorting] (when non-null).
 * iOS leaves them raw, which is fine for the current-region list (the map already hands it a sorted
 * array) but leaves the local-cluster list — whose `cluster.images` arrive in set/insertion order —
 * out of order under a menu that claims the current sorting is active. Re-selecting that active
 * sorting is then a no-op (the `SetSorting` equality guard), so it could never be corrected. Sorting
 * up front makes the shown order always match the checked menu item; it is idempotent for the
 * already-sorted current-region list and skipped entirely for Favorites (`sorting == null`).
 */
@Suppress("LongParameterList")
fun makeImageListModel(
    @StringRes title: Int,
    kind: ImageListKind,
    source: TransitionSource?,
    images: List<ModelImage>,
    listUpdates: Flow<List<ModelImage>>,
    imageDetailsFactory: ImageDetailsFactory,
    sorting: Property<ImageSorting>?,
    pushScreen: (Screen) -> Unit,
    isLastScreen: Variable<Boolean>,
    scope: CoroutineScope,
): ImageListModel =
    // Type args are explicit: the trailing `.adding(...)` otherwise leaves the reduce lambda's
    // parameter types un-inferable.
    Reducer<ImageListState, ImageListAction>(
        initial =
            ImageListState(
                title = title,
                kind = kind,
                source = source,
                images = sorting?.let { images.sorted(it.value) } ?: images,
                sorting = sorting?.value,
            ),
        scope = scope,
    ) { state, action, effect, _ ->
        when (action) {
            is ImageListAction.PresentImage -> {
                if (isLastScreen.value) {
                    effect {
                        pushScreen(
                            imageDetailsFactory(
                                action.image,
                                TransitionSource.Image.ListRow(kind, action.image.cid),
                            ),
                        )
                    }
                }
                state
            }

            is ImageListAction.UpdateImages -> state.copy(images = action.images)

            is ImageListAction.SetSorting ->
                if (state.sorting == action.sorting) {
                    state
                } else {
                    // Persist only when a sorting Property was supplied (Favorites has none).
                    effect { sorting?.value = action.sorting }
                    state.copy(
                        sorting = action.sorting,
                        images = state.images.sorted(action.sorting),
                    )
                }
        }
    }.adding(listUpdates) { ImageListAction.UpdateImages(it) }
