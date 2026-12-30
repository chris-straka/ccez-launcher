package uk.ccez.launcher

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.core.graphics.ColorUtils
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

/** Keep the selected swatch or reading colour in the middle of the stroke. */
internal class BrushInk(val base: Int) {
    val deep: Int
    val light: Int
    val pearl: Int

    init {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(base, hsl)
        val (hue, saturation, lightness) = hsl
        deep = ColorUtils.HSLToColor(floatArrayOf(hue, saturation * .85f, lightness * .47f))
        light = ColorUtils.HSLToColor(floatArrayOf(hue, saturation, lightness + (1f - lightness) * .72f))
        pearl = ColorUtils.HSLToColor(floatArrayOf(hue, saturation * .2f, .48f))
    }
}

/** A pen stroke is a series of (x, y, width) knots in the artist's coordinates.
 * Follow the changing pressure with a band of paint and finer groups of bristles. */
internal class LetterBrush {
    private class Sample(val x: Float, val y: Float, val nx: Float, val ny: Float)
    private val strokes = mutableListOf<List<Sample>>()

    fun dot(x: Int, y: Int, size: Int) {
        val r = size / 2
        stroke(x - 1, y - r, 1, x, y, size, x + 1, y + r, 1)
    }

    fun stroke(vararg points: Int) {
        require(points.size >= 6 && points.size % 3 == 0)
        val last = points.size / 3 - 1
        val samples = mutableListOf<Sample>()
        // Catmull-Rom keeps the line through every knot, including small loops.
        for (i in 0 until last) {
            val a = (i - 1).coerceAtLeast(0) * 3
            val b = i * 3
            val c = b + 3
            val d = (i + 2).coerceAtMost(last) * 3
            val length = hypot((points[c] - points[b]).toFloat(), (points[c + 1] - points[b + 1]).toFloat())
            val steps = (length / 2).toInt().coerceAtLeast(4)
            for (j in (if (i == 0) 0 else 1)..steps) {
                val t = j.toFloat() / steps
                fun value(k: Int, slope: Boolean = false): Float {
                    val p = points[b + k]
                    val delta = points[c + k] - p
                    val left = (points[c + k] - points[a + k]) * .5f
                    val right = (points[d + k] - p) * .5f
                    val quad = 3 * delta - 2 * left - right
                    val cubic = left + right - 2 * delta
                    return if (slope) left + t * (2 * quad + t * 3 * cubic)
                        else p + t * (left + t * (quad + t * cubic))
                }
                val dx = value(0, true)
                val dy = value(1, true)
                val radius = value(2).coerceAtLeast(.2f) / (2 * hypot(dx, dy).coerceAtLeast(.01f))
                samples += Sample(value(0), value(1), -dy * radius, dx * radius)
            }
        }
        strokes += samples
    }

    fun draw(canvas: Canvas, x: Float, y: Float, unit: Float, colors: BrushInk) {
        val ink = strokes.flatten()
        val left = ink.minOf { it.x - abs(it.nx) }
        val right = ink.maxOf { it.x + abs(it.nx) }
        val top = ink.minOf { it.y - abs(it.ny) }
        val bottom = ink.maxOf { it.y + abs(it.ny) }
        val scale = unit * minOf(.43f / (right - left), .345f / (bottom - top), .0048f)
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(scale, scale)
        canvas.translate(-(left + right) / 2, -(top + bottom) / 2)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val path = Path()
        val accent = colors.base
        val deep = colors.deep and 0xffffff
        val light = colors.light and 0xffffff
        // The same brush on every wake. Each strand follows the normal to the
        // centre line and can run dry independently of its neighbours.
        val hairs = Random(strokes.first().first().x.toInt())
        for (line in strokes) {
            fun band(offset: Float, width: Float, color: Int, first: Int = 0, last: Int = line.lastIndex) {
                path.rewind()
                val drift = (hairs.nextFloat() - .5f) * .19f
                fun edge(i: Int, side: Float) {
                    val p = line[i]
                    val u = (i - first).toFloat() / (last - first)
                    val taper = if (width > .7f) 1f else 4 * u * (1 - u)
                    val noise = (hairs.nextFloat() - .5f) * minOf(width * 1.4f, .15f)
                    val distance = offset + drift * u + side * (width + noise) * taper
                    val px = p.x + distance * p.nx
                    val py = p.y + distance * p.ny
                    if (i == first && side < 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                for (i in first..last) edge(i, -1f)
                for (i in last downTo first) edge(i, 1f)
                path.close()
                paint.color = color
                canvas.drawPath(path, paint)
            }
            band(0f, .88f, accent)
            band(-.51f, .46f, (0x4b shl 24) or deep)
            band(.33f, .57f, (0x48 shl 24) or light)
            val span = line.size / 3
            repeat(35) { i ->
                val edge = i < 14
                val side = if (i % 2 == 0) 1 else -1
                val offset = side * if (edge) .79f + hairs.nextFloat() * .33f else hairs.nextFloat() * .83f
                val width = .017f + hairs.nextFloat() * if (edge) .063f else .12f
                val pigment = when {
                    edge -> accent
                    i % 6 == 0 -> 0
                    hairs.nextBoolean() -> light
                    else -> deep
                }
                val opacity = if (edge) hairs.nextInt(110, 255) else hairs.nextInt(46, 128)
                band(offset, width, (opacity shl 24) or (pigment and 0xffffff),
                    hairs.nextInt(span), line.lastIndex - hairs.nextInt(span * 2))
            }
        }
        canvas.restore()
    }
}
