package uk.ccez.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.text.StaticLayout
import android.util.LruCache
import androidx.core.graphics.ColorUtils
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.sin
import kotlin.random.Random

/** Paint along the contours of the shaped word. Working from the final ink lets
 * a bristle follow a join or a vowel sign even across a change of colour. */
internal class WordBrush {
    // Reuse painted runs on wake without retaining a whole screen or a deck.
    private data class Key(
        val text: String, val face: Typeface?, val size: Float, val color: Int,
        val highlight: String? = null, val layoutWidth: Int = 0,
    )
    private val stamps = object : LruCache<Key, Bitmap>(2 * 1024 * 1024) {
        override fun sizeOf(key: Key, value: Bitmap) = value.allocationByteCount
    }

    fun draw(canvas: Canvas, layout: StaticLayout, bounds: Rect, card: LockLetter, ink: BrushInk) {
        val size = layout.paint.textSize
        val pad = ceil(size * .08f).toInt() + 2
        val left = layout.getLineLeft(0).toInt() + minOf(0, bounds.left) - pad
        val top = layout.getLineBaseline(0) + bounds.top - pad
        val key = Key(card.word, layout.paint.typeface, size, ink.base, card.highlight, layout.width)
        val width = maxOf(bounds.right, ceil(layout.getLineWidth(0)).toInt()) - minOf(0, bounds.left) + 2 * pad
        val word = stamp(key, width, bounds.height() + 2 * pad, ink) {
            it.translate(-left.toFloat(), -top.toFloat())
            layout.draw(it)
        }
        canvas.drawBitmap(word, left.toFloat(), top.toFloat(), null)
    }

    /** Preserve grouped kanji and kana as shaped runs. Each has its own reading colour. */
    fun glyph(canvas: Canvas, text: String, paint: Paint, cx: Float, cy: Float) {
        val bounds = Rect()
        paint.getTextBounds(text, 0, text.length, bounds)
        if (bounds.isEmpty) return
        bounds.inset(-2, -2)
        val key = Key(text, paint.typeface, paint.textSize, paint.color)
        val glyph = stamp(key, bounds.width(), bounds.height()) {
            it.drawText(text, -bounds.left.toFloat(), -bounds.top.toFloat(), paint)
        }
        val left = cx - paint.measureText(text) / 2 + bounds.left
        canvas.drawBitmap(glyph, left, cy - bounds.height() / 2f, null)
    }

    private inline fun stamp(
        key: Key, width: Int, height: Int, ink: BrushInk? = null, draw: (Canvas) -> Unit,
    ): Bitmap {
        stamps.get(key)?.let { return it }
        val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        draw(Canvas(image))
        val pixels = IntArray(width * height)
        image.getPixels(pixels, 0, width, 0, 0, width, height)
        paint(pixels, width, key.size, ink ?: BrushInk(key.color), key.highlight == null)
        image.setPixels(pixels, 0, width, 0, 0, width, height)
        stamps.put(key, image)
        return image
    }

    private fun paint(pixels: IntArray, width: Int, size: Float, ink: BrushInk, compound: Boolean) {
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
        // Fine strokes in dense characters need a lighter touch, especially at the edges.
        val strength = if (compound) .76f else 1f
        val hair = (size / (if (compound) 188f else 148f)).coerceAtLeast(.95f)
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
                val coverage = (depth[i] + drift * .65f * strength).coerceIn(0f, 1f)
                pixels[i] = ColorUtils.setAlphaComponent(color, (255 * coverage).toInt())
                continue
            }
            val d = depth[i] / hair * (1f + .17f * spread) + drift
            val tone = .28f * sin(d * 2.7f + spread) + .24f * sin(d * 1.3f + flow * .04f) +
                .2f * spread - .12f
            if (abs(tone) <= .11f) continue
            val pigment = if (color == ink.base) {
                if (tone < 0) ink.deep else ink.light
            } else {
                if (tone < 0) ink.pearl else Color.WHITE
            }
            pixels[i] = ColorUtils.blendARGB(color, pigment, abs(tone) * strength)
        }
    }
}
