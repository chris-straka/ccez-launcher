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
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import androidx.annotation.FontRes
import androidx.compose.ui.graphics.toArgb
import java.util.Locale
import kotlin.math.min

// Match the apparent size of the ink across fonts with very different em boxes.
internal enum class LetterStyle(@FontRes val font: Int, val size: Float, val wordSize: Float) {
    Arabic(R.font.lateef, .54f, .212f),
    Hindi(R.font.tillana, .39f, .164f),
    Chinese(R.font.mashanzheng, .388f, .152f),
    Japanese(R.font.yujisyuku, .388f, .152f);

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
    fun draw(canvas: Canvas, example: LockLetter, wordBrush: WordBrush = WordBrush(), accentName: String? = null) {
        val w = canvas.width.toFloat()
        val h = canvas.height.toFloat()
        // Keep the art between the clock and the fingerprint reader.
        val unit = min(w, h * .46f)
        val style = example.style
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
        val bounds = Rect()
        val center = h * .5f
        if (example.parts.isNotEmpty()) {
            drawCompound(canvas, example, center, unit, paint, wordBrush)
            return
        }
        val accent = (accentName?.let { Palette.accents[it] } ?: Palette.accent).toArgb()
        val ink = BrushInk(accent)

        fun line(text: CharSequence, y: Float, size: Float, maxHeight: Float, color: Int, lang: String, brushWord: Boolean = false) {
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
            if (brushWord && layout.lineCount == 1) wordBrush.draw(canvas, layout, bounds, example, ink)
            else layout.draw(canvas)
            canvas.restore()
        }

        // The large letter has its own brushwork. Keep the word in one
        // shaped run, including the selected letter and any vowel signs.
        val letterY = center - unit * .23f
        val brush = LetterBrush()
        val painted = when (style) {
            LetterStyle.Arabic -> brush.arabic(example.letter)
            LetterStyle.Hindi -> brush.hindi(example.letter)
            else -> false
        }
        if (painted) brush.draw(canvas, w / 2, letterY, unit, ink)
        else line(example.letter, letterY, style.size, .35f, accent, example.lang)

        val start = example.word.indexOf(example.highlight)
        val word = SpannableString(example.word).apply {
            setSpan(ForegroundColorSpan(accent), start, start + example.highlight.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        line(word, center + unit * .125f, style.wordSize, .18f, 0xfff4f4f5.toInt(), example.lang, brushWord = true)
        val caption = listOf(example.reading, example.meaning).filter { it.isNotBlank() }
            .joinToString("  ·  ").ifBlank { example.sound }
        if (caption.isNotBlank()) {
            paint.typeface = null
            paint.textSize = unit * .046f
            val colored = SpannableString(caption).apply {
                val range = example.readingHighlight
                if (!range.isEmpty()) {
                    setSpan(ForegroundColorSpan(accent), range.first, range.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }
            val visible = TextUtils.ellipsize(colored, paint, w * .82f, TextUtils.TruncateAt.END)
            line(visible, center + unit * .285f, .064f, .078f, 0xffccccd1.toInt(), "en")
        }
    }

    /** Pinyin and furigana sit over the characters they pronounce. Leave room for
     * longer readings like xiōng and for any unannotated kana after the kanji. */
    private fun drawCompound(
        canvas: Canvas, example: LockLetter, center: Float, unit: Float, paint: TextPaint, brush: WordBrush,
    ) {
        val x = canvas.width / 2f
        val style = example.style

        fun glyph(text: String, ink: Int, cx: Float, cy: Float, size: Float) {
            paint.typeface = style.face
            paint.color = ink
            paint.textSize = size * unit
            paint.textAlign = Paint.Align.LEFT
            brush.glyph(canvas, text, paint, cx, cy)
            paint.textAlign = Paint.Align.CENTER
        }

        glyph(example.letter, requireNotNull(example.focusInk), x, center - unit * .268f, style.size)
        val parts = if (example.trailingKana.isEmpty()) example.parts else
            example.parts + LetterPart(example.trailingKana, "", 0xfff4f4f5.toInt(), "")
        val widths = parts.map { part ->
            paint.typeface = style.face
            paint.textSize = unit * style.wordSize
            val base = paint.measureText(part.glyph) + unit * .025f
            paint.typeface = null
            paint.textSize = unit * .055f
            maxOf(base, paint.measureText(part.reading) + unit * .032f, unit * .208f)
        }
        val total = widths.sum()
        val scale = min(1f, canvas.width * .84f / total)
        var left = x - total * scale / 2
        parts.forEachIndexed { i, part ->
            val width = widths[i] * scale
            val cx = left + width / 2
            paint.typeface = null
            paint.textSize = unit * .055f * scale
            paint.color = part.ink
            canvas.drawText(part.reading, cx, center + unit * (.15f - .109f * scale), paint)
            glyph(part.glyph, part.ink, cx, center + unit * .15f, style.wordSize * scale)
            left += width
        }
        paint.typeface = null
        paint.textSize = unit * .059f
        paint.color = 0xffd1d1d4.toInt()
        val allowed = canvas.width * .82f
        if (paint.measureText(example.meaning) > allowed) {
            paint.textSize *= (allowed / paint.measureText(example.meaning)).coerceAtLeast(.72f)
        }
        val caption = TextUtils.ellipsize(example.meaning, paint, allowed, TextUtils.TruncateAt.END)
        canvas.drawText(caption.toString(), x, center + unit * .309f, paint)
    }
}
