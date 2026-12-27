package com.chizberg.rewind.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.graphics.createBitmap
import com.chizberg.rewind.colorization.image.ArgbImage
import com.chizberg.rewind.colorization.image.gammaDecode
import com.chizberg.rewind.colorization.image.gammaEncode
import com.chizberg.rewind.ui.toArgbImage
import kotlin.math.pow

fun drawColorizationMark(
    typeface: Typeface?,
    width: Int,
    height: Int,
): ArgbImage {
    val bitmap = createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.BLACK)
    val h = height.toFloat()
    val indent = h * INDENT_RATIO
    val emojiSide = h * GLYPH_RATIO
    val emojiLeft = width - indent - emojiSide
    drawEmoji(canvas, emojiLeft + emojiSide / 2, h / 2, emojiSide)

    val paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            fontVariationSettings = "'wght' $SEMIBOLD"
            textSize = h * GLYPH_RATIO
            color = Color.WHITE
        }
    val available = emojiLeft - 2 * indent
    val full = paint.measureText(PLAIN) + paint.measureText(PAINTED)
    if (full > available) paint.textSize *= available / full
    val baseline = h * GLYPH_RATIO
    canvas.drawText(PLAIN, indent, baseline, paint)
    val paintedLeft = indent + paint.measureText(PLAIN)
    paint.shader =
        LinearGradient(
            paintedLeft,
            0f,
            paintedLeft + paint.measureText(PAINTED),
            0f,
            RAINBOW.map(::lighter).toIntArray(),
            RAINBOW_STOPS,
            Shader.TileMode.CLAMP,
        )
    canvas.drawText(PAINTED, paintedLeft, baseline, paint)
    return bitmap.toArgbImage().also { bitmap.recycle() }
}

private fun drawEmoji(
    canvas: Canvas,
    centerX: Float,
    centerY: Float,
    side: Float,
) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = side }
    val bounds = Rect().also { paint.getTextBounds(EMOJI, 0, EMOJI.length, it) }
    canvas.drawText(
        EMOJI,
        centerX - paint.measureText(EMOJI) / 2,
        centerY - bounds.exactCenterY(),
        paint,
    )
}

private fun lighter(rgb: Int): Int {
    fun lifted(channel: Int): Int {
        val linear = gammaDecode(channel / BYTE.toFloat()) * 2f.pow(LIGHTER_STOPS)
        return (gammaEncode(linear.coerceAtMost(1f)) * BYTE).toInt()
    }
    return Color.rgb(lifted(Color.red(rgb)), lifted(Color.green(rgb)), lifted(Color.blue(rgb)))
}

private const val PLAIN = "colorized with "
private const val PAINTED = "rewind: history on a map"
private const val EMOJI = "🌈"
private const val INDENT_RATIO = 17f / 14
private const val GLYPH_RATIO = 36f / 46
private const val SEMIBOLD = 600
private const val LIGHTER_STOPS = 1.5f
private const val BYTE = 0xFF
private val RAINBOW = listOf(0xFF383C, 0xFF8D28, 0xFFCC00, 0x34C759, 0x0088FF, 0xCB30E0)
private val RAINBOW_STOPS = floatArrayOf(0.096f, 0.26f, 0.394f, 0.553f, 0.736f, 0.904f)
