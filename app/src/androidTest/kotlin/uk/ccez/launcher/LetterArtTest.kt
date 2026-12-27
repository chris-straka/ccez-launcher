package uk.ccez.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test

class LetterArtTest {
    @Test fun renderGardenForTheScreenshotCheck() {
        val wallpaper = Bitmap.createBitmap(720, 1560, Bitmap.Config.ARGB_8888)
        wallpaper.eraseColor(Color.BLACK)
        LetterArt.draw(Canvas(wallpaper), LetterExamples.chinese.single { it.word == "花园" })
        App.instance.filesDir.resolve("letter-art.png").outputStream().use {
            assertTrue(wallpaper.compress(Bitmap.CompressFormat.PNG, 100, it))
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
            val accent = example.hanzi.firstOrNull()?.tone?.ink ?: example.style.accent
            assertTrue("clock or fingerprint area: $example", top > 217 && bottom < 514)
            assertTrue("letter: $example", ink.any { it / image.width < 375 && pixels[it] == accent })
            assertTrue("meaning: $example", ink.any { it / image.width > 481 })
            assertTrue("vertical spacing: $example", ink.none { it / image.width in 375..380 || it / image.width in 473..475 })
            if (example.hanzi.isEmpty()) {
                assertTrue("highlight: $example", ink.any { it / image.width in 397..470 && pixels[it] == accent })
            }
            example.hanzi.forEachIndexed { i, part ->
                val column = ink.filter { it % image.width / (image.width / 2) == i && pixels[it] == part.tone.ink }
                assertTrue("pinyin: $part", column.any { it / image.width in 382..410 })
                assertTrue("character: $part", column.any { it / image.width in 416..471 })
            }
        }
    }
}
