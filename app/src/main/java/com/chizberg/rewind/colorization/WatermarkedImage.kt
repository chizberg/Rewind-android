package com.chizberg.rewind.colorization

import com.chizberg.rewind.colorization.image.ArgbImage
import com.chizberg.rewind.colorization.image.GrayPlane
import com.chizberg.rewind.colorization.image.PlaneSize
import com.chizberg.rewind.colorization.image.resized

/**
 * A PastVu original cut into the photo and the "uploaded by" strip PastVu burns under it, so only
 * the photo goes through the model and the strip comes back unchanged. Port of iOS
 * `WatermarkedImage`, on pixels rather than `UIImage`s.
 */
class WatermarkedImage(
    val content: ArgbImage,
    val watermark: ArgbImage?,
) {
    /** The strip back under [content], scaled to its width — the colorized photo comes back at
     *  the pipeline's working size, which is not the original's — and the [mark] strip of the
     *  same height under it. */
    fun stitched(mark: (width: Int, height: Int) -> ArgbImage): ArgbImage {
        val stripHeight = roundAway(stripPixelHeight).toInt()
        val parts =
            listOfNotNull(
                content,
                watermark?.resized(PlaneSize(content.width, stripHeight)),
                mark(content.width, stripHeight),
            )
        val pixels = IntArray(parts.sumOf { it.pixels.size })
        var offset = 0
        parts.forEach {
            it.pixels.copyInto(pixels, offset)
            offset += it.pixels.size
        }
        return ArgbImage(content.width, pixels.size / content.width, pixels)
    }

    private val stripPixelHeight: Double
        get() =
            watermark?.let { content.width.toDouble() * it.height / it.width }
                ?: maxOf(MIN_MARK_HEIGHT, content.height * MIN_MARK_HEIGHT / ARCHIVE_HEIGHT)

    /** With [content] swapped for another photo of the same frame — the colorized one. */
    fun withContent(content: ArgbImage): WatermarkedImage = WatermarkedImage(content, watermark)
}

private const val MIN_MARK_HEIGHT = 14.0
private const val ARCHIVE_HEIGHT = 600.0

/**
 * Cuts the strip off the bottom of [image]. PastVu reports both heights for the original; a smaller
 * file is the original scaled down on decoding and is cut in the same proportion, a taller one or a
 * photo with no strip comes back whole, with no watermark.
 * Port of iOS `splitWatermark(from:watermarkHeight:contentHeight:)`.
 */
fun splitWatermark(
    image: ArgbImage,
    watermarkHeight: Int,
    contentHeight: Int,
): WatermarkedImage {
    val fullHeight = contentHeight + watermarkHeight
    val height =
        if (watermarkHeight > 0) (contentHeight.toLong() * image.height / fullHeight).toInt() else 0
    if (image.height > fullHeight || height !in 1 until image.height) {
        return WatermarkedImage(image, null)
    }
    return WatermarkedImage(
        image.rows(0, height),
        image.rows(height, image.height - height),
    )
}

/**
 * Each channel through the gray frame's area resize. iOS lets Core Graphics draw the strip into
 * its rectangle at the default interpolation; this is the pipeline's own resampler instead, the
 * strip being plain text on a flat ground either way.
 */
private fun ArgbImage.resized(target: PlaneSize): ArgbImage {
    if (target == size) return this

    fun channel(read: (Int) -> Int): GrayPlane =
        GrayPlane
            .of(
                size,
                IntArray(pixels.size) {
                    read(pixels[it])
                },
            ).resized(target)
    val r = channel(ArgbImage::red)
    val g = channel(ArgbImage::green)
    val b = channel(ArgbImage::blue)
    return ArgbImage(
        target.width,
        target.height,
        IntArray(target.pixelCount) {
            ArgbImage.argb(r[it], g[it], b[it])
        },
    )
}
