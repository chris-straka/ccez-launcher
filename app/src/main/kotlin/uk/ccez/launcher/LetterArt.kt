package uk.ccez.launcher

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import java.util.Locale
import kotlin.math.min

/** Centre the ink, not the font metrics. This keeps ب and ا in the same space.
 * Shape the word in a single layout so joined Arabic and reordered Hindi vowels survive. */
internal object LetterArt {
    fun draw(canvas: Canvas, example: LockLetter) {
        val w = canvas.width.toFloat()
        val h = canvas.height.toFloat()
        val portrait = h > w
        // Keep portrait text between the top clock and the prompt above the sensor.
        val unit = min(w, h * .43f)
        val arabic = example.lang == "ar"
        val accent = if (arabic) 0xffffbe98.toInt() else 0xff9ddcd2.toInt()
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
        val bounds = Rect()

        fun line(text: CharSequence, y: Float, size: Float, maxHeight: Float, color: Int, lang: String) {
            val plain = text.toString()
            paint.textLocale = Locale.forLanguageTag(lang)
            paint.textSize = size * unit
            paint.color = color
            paint.getTextBounds(plain, 0, plain.length, bounds)
            val scale = min(w * .80f / paint.measureText(plain), maxHeight * unit / bounds.height().coerceAtLeast(1))
            if (scale < 1) {
                paint.textSize *= scale
                paint.getTextBounds(plain, 0, plain.length, bounds)
            }
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, canvas.width)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setTextDirection(if (lang == "ar") TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR)
                .setIncludePad(false)
                .build()
            canvas.save()
            canvas.translate(0f, y - bounds.exactCenterY() - layout.getLineBaseline(0))
            layout.draw(canvas)
            canvas.restore()
        }

        val center = if (portrait) h * .50f else h * .56f
        line(example.letter, center - unit * .17f, if (arabic) .40f else .36f, .35f, accent, example.lang)
        val start = example.word.indexOf(example.highlight)
        val word = SpannableString(example.word).apply {
            setSpan(ForegroundColorSpan(accent), start, start + example.highlight.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        line(word, center + unit * .15f, .146f, .19f, 0xfff4f4f5.toInt(), example.lang)
        line("${example.reading}  ·  ${example.meaning}", center + unit * .33f, .063f, .08f, 0xffccccd1.toInt(), "en")
    }
}
