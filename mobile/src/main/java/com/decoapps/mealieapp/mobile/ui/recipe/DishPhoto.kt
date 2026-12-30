package com.decoapps.mealieapp.mobile.ui.recipe

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max

private const val MAX_SIDE = 2048

/**
 * The picture at [uri] as an upright JPEG of a size worth uploading. Encoding it anew
 * also leaves out what the camera wrote in it, like the place.
 */
suspend fun readPhoto(context: Context, uri: Uri): ByteArray = withContext(Dispatchers.IO) {
    val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val scale = MAX_SIDE.toFloat() / max(info.size.width, info.size.height)
        if (scale < 1) {
            decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
        }
    }
    try {
        ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }.toByteArray()
    } finally {
        bitmap.recycle()
    }
}

/** The one file the camera app writes to; the next photo takes its place. */
fun cameraFile(context: Context) = File(context.cacheDir, "photos/dish.jpg").apply { parentFile?.mkdirs() }

/** An address of [cameraFile] that the camera app may write to. */
fun cameraUri(context: Context): Uri = FileProvider.getUriForFile(context, "${context.packageName}.photos", cameraFile(context))
