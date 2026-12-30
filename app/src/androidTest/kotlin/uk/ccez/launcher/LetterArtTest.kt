package uk.ccez.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.ui.graphics.toArgb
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
            // A different highlight on the same word must use its own painted run.
            assertTrue(!first.sameAs(render(card.copy(highlight = card.word.takeLast(1)))))
            assertTrue(first.sameAs(render(card)))
            // The brush leaves shades within the stroke, beyond antialiasing against black.
            val accent = Palette.accent.toArgb()
            val pixels = IntArray(360 * 150)
            first.getPixels(pixels, 0, 360, 0, 232, 360, 150)
            assertTrue(pixels.any { Color.red(it) > Color.red(accent) || Color.green(it) > Color.green(accent) })
        }
    }

    @Test fun switchingAccentsRepaintsTheSameLetterWordAndReading() {
        val settings = App.instance.settings
        val previous = settings.getJson(SettingDefs.ACCENT)
        val brush = WordBrush()
        val image = Bitmap.createBitmap(360, 780, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(image.width * image.height)
        try {
            for (card in listOf(LetterExamples.arabic.first(), LetterExamples.hindi.first())) {
                for ((name, color) in Palette.accents) {
                    settings.set(SettingDefs.ACCENT, name)
                    image.eraseColor(Color.BLACK)
                    LetterArt.draw(Canvas(image), card, brush)
                    image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
                    for (rows in listOf(232..374, 397..470, 481..514)) {
                        assertTrue("$name ${card.word} at $rows", rows.any { row ->
                            val start = row * image.width
                            (start until start + image.width).any { pixels[it] == color.toArgb() }
                        })
                    }
                }
            }
        } finally {
            settings.set(SettingDefs.ACCENT, previous)
        }
    }

    @Test fun paintBothCharacterSizesWithoutRecoloringTheReadings() {
        val cards = listOf(LetterExamples.chinese.first(), LetterExamples.japanese.first())
        val image = Bitmap.createBitmap(720, 1560, Bitmap.Config.ARGB_8888)
        for (card in cards) {
            image.eraseColor(Color.BLACK)
            LetterArt.draw(Canvas(image), card)
            val ink = card.parts.first().ink
            // Antialiasing over black cannot make a flat colour brighter.
            fun hasHighlights(top: Int, bottom: Int, width: Int): Boolean {
                val pixels = IntArray(width * (bottom - top))
                image.getPixels(pixels, 0, width, 0, top, width, bottom - top)
                return pixels.any { Color.blue(it) > Color.blue(ink) }
            }
            assertTrue(card.letter, hasHighlights(430, 750, 720))
            assertTrue(card.word, hasHighlights(838, 940, 360))
            assertTrue(card.reading, !hasHighlights(755, 818, 360))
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
            val accent = example.parts.firstOrNull()?.ink ?: Palette.accent.toArgb()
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
