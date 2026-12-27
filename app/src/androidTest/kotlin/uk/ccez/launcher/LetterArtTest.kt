package uk.ccez.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test

class LetterArtTest {
    @Test fun drawEveryExampleInsideTheLockScreen() {
        val image = Bitmap.createBitmap(360, 780, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        val pixels = IntArray(image.width * image.height)
        for (example in LetterExamples.decks.flatten()) {
            canvas.drawColor(Color.BLACK)
            LetterArt.draw(canvas, example)
            image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
            val ink = pixels.indices.filter { pixels[it] != Color.BLACK }
            val accent = example.style.accent
            val top = ink.minOrNull()!! / image.width
            val bottom = ink.maxOrNull()!! / image.width
            assertTrue("clock or fingerprint area: $example", top > 255 && bottom < 562)
            assertTrue("letter: $example", ink.any { it / image.width < 411 && pixels[it] == accent })
            assertTrue("highlight: $example", ink.any { it / image.width in 431..507 && pixels[it] == accent })
            assertTrue("reading: $example", ink.any { it / image.width > 519 })
            assertTrue("vertical spacing: $example", ink.none { it / image.width in 411..430 || it / image.width in 508..519 })
        }
    }
}
