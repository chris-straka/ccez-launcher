package uk.ccez.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test

class LetterArtTest {
    @Test fun renderAllScriptsForTheScreenshotCheck() {
        val wallpaper = Bitmap.createBitmap(720, 1560, Bitmap.Config.ARGB_8888)
        val examples = listOf(
            "كَوْكَب" to "arabic-art.png", "कमल" to "hindi-art.png",
            "花园" to "letter-art.png", "花火" to "kanji-art.png",
        )
        for ((word, name) in examples) {
            wallpaper.eraseColor(Color.BLACK)
            LetterArt.draw(Canvas(wallpaper), LetterExamples.decks.flatten().single { it.word == word })
            App.instance.filesDir.resolve(name).outputStream().use {
                assertTrue(wallpaper.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        }
    }

    @Test fun brushCoversBothAlphabetsAndRedrawsTheSameLetterConsistently() {
        for (card in LetterExamples.arabic) assertTrue(card.letter, LetterBrush().arabic(card.letter))
        for (card in LetterExamples.hindi) assertTrue(card.letter, LetterBrush().hindi(card.letter))

        val brush = WordBrush()
        fun render(card: LockLetter) = Bitmap.createBitmap(360, 780, Bitmap.Config.ARGB_8888).also {
            it.eraseColor(Color.BLACK)
            LetterArt.draw(Canvas(it), card, brush)
        }
        for (card in listOf(LetterExamples.arabic.first(), LetterExamples.hindi.first())) {
            val first = render(card)
            assertTrue(first.sameAs(render(card)))
            // Repaint after a different highlight has replaced the cached word.
            assertTrue(!first.sameAs(render(card.copy(highlight = card.word.takeLast(1)))))
            assertTrue(first.sameAs(render(card)))
            // The brush leaves shades within the stroke, beyond antialiasing against black.
            val accent = requireNotNull(card.style.accent)
            val pixels = IntArray(360 * 150)
            first.getPixels(pixels, 0, 360, 0, 232, 360, 150)
            assertTrue(pixels.any { Color.red(it) > Color.red(accent) || Color.green(it) > Color.green(accent) })
        }
    }

    @Test fun drawEveryExampleInsideTheLockScreen() {
        val image = Bitmap.createBitmap(360, 780, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        val pixels = IntArray(image.width * image.height)
        for (example in LetterExamples.decks.flatten()) {
            canvas.drawColor(Color.BLACK)
            LetterArt.draw(canvas, example)
            image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
            val ink = pixels.indices.filter { pixels[it] != Color.BLACK }
            val top = ink.first() / image.width
            val bottom = ink.last() / image.width
            val accent = example.parts.firstOrNull()?.ink ?: example.style.accent
            assertTrue("clock or fingerprint area: $example", top > 217 && bottom < 514)
            assertTrue("letter: $example", ink.any { it / image.width < 375 && pixels[it] == accent })
            assertTrue("meaning: $example", ink.any { it / image.width > 481 })
            assertTrue("vertical spacing: $example", ink.none { it / image.width in 375..380 || it / image.width in 473..475 })
            if (example.parts.isEmpty()) {
                assertTrue("highlight: $example", ink.any { it / image.width in 397..470 && pixels[it] == accent })
            }
            if (example.trailingKana.isNotEmpty()) {
                assertTrue("unannotated kana: $example", ink.any { it % image.width > 224 && it / image.width in 416..471 && pixels[it] == 0xfff4f4f5.toInt() })
            }
            example.parts.forEachIndexed { i, part ->
                val half = if (example.trailingKana.isEmpty()) 180 else 144
                val column = ink.filter { (it % image.width < half) == (i == 0) && pixels[it] == part.ink }
                assertTrue("reading: $part", column.any { it / image.width in 382..410 })
                assertTrue("character: $part", column.any { it / image.width in 416..471 })
            }
        }
    }
}
