package com.decoapps.mealieapp.mobile.relay

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Makes an image small enough for one relay answer (Data Layer messages are
 * limited to about 100 KB): scaled down to a watch-sized side, then saved as
 * WebP at lower and lower quality until it fits.
 */
object ImageShrinker {

    const val CONTENT_TYPE = "image/webp"

    /** The image as WebP of at most [maxBytes], or null if it cannot be decoded or made that small. */
    fun shrink(bytes: ByteArray, maxBytes: Int, maxSide: Int = 480): ByteArray? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        // Decode at a power-of-two fraction first: a 12 MP photo is never held whole.
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return null

        var side = maxSide
        repeat(4) {
            val scaled = scale(decoded, side)
            try {
                for (quality in QUALITIES) {
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.WEBP_LOSSY, quality, out)
                    if (out.size() <= maxBytes) return out.toByteArray()
                }
            } finally {
                if (scaled !== decoded) scaled.recycle()
            }
            side = (side * 0.75f).roundToInt()
        }
        decoded.recycle()
        return null
    }

    private fun scale(bitmap: Bitmap, maxSide: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxSide) return bitmap
        val factor = maxSide.toFloat() / longest
        return Bitmap.createScaledBitmap(bitmap, (bitmap.width * factor).roundToInt().coerceAtLeast(1), (bitmap.height * factor).roundToInt().coerceAtLeast(1), true)
    }

    private val QUALITIES = intArrayOf(80, 65, 50, 35)
}
