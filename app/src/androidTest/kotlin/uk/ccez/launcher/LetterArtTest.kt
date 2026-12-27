package uk.ccez.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test

class LetterArtTest {
    @Test fun renderGardenAndFireworksForTheScreenshotCheck() {
        val wallpaper = Bitmap.createBitmap(720, 1560, Bitmap.Config.ARGB_8888)
        for ((word, name) in listOf("花园" to "letter-art.png", "花火" to "kanji-art.png")) {
            wallpaper.eraseColor(Color.BLACK)
            LetterArt.draw(Canvas(wallpaper), LetterExamples.decks.flatten().single { it.word == word })
            App.instance.filesDir.resolve(name).outputStream().use {
                assertTrue(wallpaper.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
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
