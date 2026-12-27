package com.chizberg.rewind.app

import com.chizberg.rewind.features.imagelist.ImageListKind
import java.util.UUID

sealed interface TransitionSource {
    sealed interface Image : TransitionSource {
        data class Annotation(
            val cid: Int,
        ) : Image

        data class ListRow(
            val kind: ImageListKind,
            val cid: Int,
        ) : Image

        data object Link : Image
    }

    sealed interface ImageList : TransitionSource {
        data object ViewAsListButton : ImageList

        data object ClusterAnnotation : ImageList

        data class LocalCluster(
            val id: UUID,
        ) : ImageList
    }

    data object FullscreenPreview : TransitionSource

    data object CompareCamera : TransitionSource

    data object SearchButton : TransitionSource

    data object ColorizeButton : TransitionSource
}
