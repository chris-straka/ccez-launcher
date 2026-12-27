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
        for (example in LetterExamples.arabic + LetterExamples.hindi) {
            canvas.drawColor(Color.BLACK)
            LetterArt.draw(canvas, example)
            image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
            val ink = pixels.indices.filter { pixels[it] != Color.BLACK }
            val accent = if (example.lang == "ar") 0xffffbe98.toInt() else 0xff9ddcd2.toInt()
            val top = ink.minOrNull()!! / image.width
            val bottom = ink.maxOrNull()!! / image.width
            assertTrue("clock or fingerprint area: $example", top > 235 && bottom < 517)
            assertTrue("letter: $example", ink.any { it / image.width < 393 && pixels[it] == accent })
            assertTrue("highlight: $example", ink.any { it / image.width in 396..478 && pixels[it] == accent })
            assertTrue("reading: $example", ink.any { it / image.width > 478 })
        }
    }
}
