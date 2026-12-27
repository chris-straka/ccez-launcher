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
import androidx.annotation.FontRes
import java.util.Locale
import kotlin.math.min

// Match the apparent size of the ink across fonts with very different em boxes.
internal enum class LetterStyle(@FontRes val font: Int, val accent: Int, val size: Float, val wordSize: Float) {
    Arabic(R.font.lateef, 0xffffbe98.toInt(), .54f, .18f),
    Hindi(R.font.hind, 0xff9ddcd2.toInt(), .39f, .147f),
    Chinese(R.font.mashanzheng, 0xffffd889.toInt(), .35f, .145f),
    Japanese(R.font.yujisyuku, 0xffffaec1.toInt(), .35f, .145f);

    val face by lazy { App.instance.resources.getFont(font) }
}

internal val LockLetter.style: LetterStyle
    get() = when (lang) {
        "ar" -> LetterStyle.Arabic
        "hi" -> LetterStyle.Hindi
        "zh" -> LetterStyle.Chinese
        "ja" -> LetterStyle.Japanese
        else -> error("No lock screen font for $lang")
    }

/** Centre the ink, not the font metrics. This keeps ب and ا in the same space.
 * Shape the word in a single layout so joined Arabic and reordered Hindi vowels survive. */
internal object LetterArt {
    fun draw(canvas: Canvas, example: LockLetter) {
        val w = canvas.width.toFloat()
        val h = canvas.height.toFloat()
        // Keep the art between the clock and the fingerprint reader.
        val unit = min(w, h * .46f)
        val style = example.style
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
        val bounds = Rect()

        fun line(text: CharSequence, y: Float, size: Float, maxHeight: Float, color: Int, lang: String) {
            val plain = text.toString()
            paint.textLocale = Locale.forLanguageTag(lang)
            paint.typeface = if (lang == "en") null else style.face
            paint.textSize = size * unit
            paint.color = color
            paint.getTextBounds(plain, 0, plain.length, bounds)
            val scale = min(w * .82f / paint.measureText(plain), maxHeight * unit / bounds.height().coerceAtLeast(1))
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

        val center = h * .5f
        line(example.letter, center - unit * .145f, style.size, .35f, style.accent, example.lang)
        val start = example.word.indexOf(example.highlight)
        val word = SpannableString(example.word).apply {
            setSpan(ForegroundColorSpan(style.accent), start, start + example.highlight.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        line(word, center + unit * .225f, style.wordSize, .18f, 0xfff4f4f5.toInt(), example.lang)
        line("${example.reading}  ·  ${example.meaning}", center + unit * .417f, .064f, .078f, 0xffccccd1.toInt(), "en")
    }
}
