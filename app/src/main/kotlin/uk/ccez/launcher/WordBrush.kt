package uk.ccez.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.text.StaticLayout
import androidx.core.graphics.ColorUtils
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.sin
import kotlin.random.Random

/** Paint along the contours of the shaped word. Working from the final ink lets
 * a bristle follow a join or a vowel sign even across a change of colour. */
internal class WordBrush {
    // Android can request several redraws on wake. Keep just the last word
    // for this wallpaper surface, including its highlight and fitted size.
    private data class Key(val card: LockLetter, val width: Int, val size: Float)
    private var last: Pair<Key, Bitmap>? = null

    fun draw(canvas: Canvas, layout: StaticLayout, bounds: Rect, card: LockLetter) {
        val pad = ceil(layout.paint.textSize * .08f).toInt() + 2
        val left = layout.getLineLeft(0).toInt() + minOf(0, bounds.left) - pad
        val top = layout.getLineBaseline(0) + bounds.top - pad
        val key = Key(card, layout.width, layout.paint.textSize)
        val cached = last
        if (cached?.first == key) {
            canvas.drawBitmap(cached.second, left.toFloat(), top.toFloat(), null)
            return
        }
        val width = maxOf(bounds.right, ceil(layout.getLineWidth(0)).toInt()) - minOf(0, bounds.left) + 2 * pad
        val height = bounds.height() + 2 * pad
        val word = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val brush = Canvas(word)
        brush.translate(-left.toFloat(), -top.toFloat())
        layout.draw(brush)
        val pixels = IntArray(width * height)
        word.getPixels(pixels, 0, width, 0, 0, width, height)
        paint(pixels, width, layout.paint.textSize, card.style)
        word.setPixels(pixels, 0, width, 0, 0, width, height)
        last = key to word
        canvas.drawBitmap(word, left.toFloat(), top.toFloat(), null)
    }

    private fun paint(pixels: IntArray, width: Int, size: Float, style: LetterStyle) {
        // Two distance sweeps find both edges of each stroke. Start with
        // fractional coverage so the strands glide around diagonal curves.
        val depth = FloatArray(pixels.size)
        val range = width + 1 until pixels.size - width - 1
        for (i in range) {
            val alpha = Color.alpha(pixels[i])
            depth[i] = if (alpha < 255) alpha / 255f
                else minOf(minOf(depth[i - 1], depth[i - width]) + 1f,
                    minOf(depth[i - width - 1], depth[i - width + 1]) + 1.414f)
        }
        val accent = requireNotNull(style.accent)
        val warm = style == LetterStyle.Arabic
        val shade = if (warm) 0xffb94b26.toInt() else 0xff126482.toInt()
        val light = if (warm) 0xfffff4bf.toInt() else 0xffe7ffdf.toInt()
        val pearl = if (warm) 0xff927065.toInt() else 0xff5d819a.toInt()
        val hair = (size / 148f).coerceAtLeast(.95f)
        val grain = Random(58)
        for (i in range.reversed()) {
            if (depth[i] == 0f) continue
            depth[i] = minOf(depth[i], minOf(depth[i + 1], depth[i + width]) + 1f,
                minOf(depth[i + width - 1], depth[i + width + 1]) + 1.414f)
            // Vary the spread and ink load independently. Fine strands
            // bunch together in one part of a curve and fan out in another.
            val x = (i % width) / hair
            val y = (i / width) / hair
            val flow = x + 1.6f * y
            val spread = sin(.063f * x - .081f * y)
            val drift = .62f * sin(flow * .085f) + .32f * (grain.nextFloat() - .5f)
            val color = pixels[i]
            if (depth[i] < 1f) {
                val coverage = (depth[i] + drift * .65f).coerceIn(0f, 1f)
                pixels[i] = ColorUtils.setAlphaComponent(color, (255 * coverage).toInt())
                continue
            }
            val d = depth[i] / hair * (1f + .17f * spread) + drift
            val tone = .28f * sin(d * 2.7f + spread) + .24f * sin(d * 1.3f + flow * .04f) +
                .2f * spread - .12f
            if (abs(tone) <= .11f) continue
            val pigment = if (color == accent) {
                if (tone < 0) shade else light
            } else {
                if (tone < 0) pearl else Color.WHITE
            }
            pixels[i] = ColorUtils.blendARGB(color, pigment, abs(tone))
        }
    }
}
