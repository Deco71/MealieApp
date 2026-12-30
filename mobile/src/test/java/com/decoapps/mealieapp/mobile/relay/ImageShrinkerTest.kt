package com.decoapps.mealieapp.mobile.relay

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [31, 36])
class ImageShrinkerTest {

    /** A photo-like image that does not compress well: noise over a gradient. */
    private fun photo(width: Int, height: Int): ByteArray {
        val random = Random(1)
        val pixels = IntArray(width * height) { i ->
            val x = i % width
            val y = i / width
            val n = random.nextInt(60)
            val r = (x * 255 / width + n).coerceAtMost(255)
            val g = (y * 255 / height + n).coerceAtMost(255)
            (0xFF shl 24) or (r shl 16) or (g shl 8) or (128 + n)
        }
        val bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }.toByteArray()
    }

    @Test
    fun `a large photo fits one relay answer`() {
        val original = photo(2400, 1600)
        val limit = 88 * 1024
        assertTrue("test photo should be too large", original.size > limit)
        val small = ImageShrinker.shrink(original, limit)!!
        assertTrue("${small.size} bytes", small.size <= limit)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(small, 0, small.size, bounds)
        assertTrue(bounds.outWidth in 1..480 && bounds.outHeight in 1..480)
        // Proportions kept.
        assertTrue(bounds.outWidth > bounds.outHeight)
    }

    @Test
    fun `not an image`() {
        assertNull(ImageShrinker.shrink("<svg/>".toByteArray(), 1000))
    }
}
