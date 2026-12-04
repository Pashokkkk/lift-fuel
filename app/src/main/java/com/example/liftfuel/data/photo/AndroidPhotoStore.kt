package com.example.liftfuel.data.photo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max

/** Photos live in filesDir/photos: private to the app, removed with it. */
class AndroidPhotoStore(context: Context) : PhotoStore {

    private val context = context.applicationContext
    private val dir = File(this.context.filesDir, "photos")

    override suspend fun importImage(uri: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val source = Uri.parse(uri)
            val resolver = context.contentResolver

            // 1. Size only, to pick a cheap down-sampling factor.
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE_PX) sample *= 2

            // 2. Decode, scale to at most MAX_SIDE_PX and turn upright (camera photos store rotation in EXIF).
            val decoded = resolver.openInputStream(source)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return@runCatching null
            val scale = MAX_SIDE_PX.toFloat() / max(decoded.width, decoded.height)
            val matrix = Matrix()
            if (scale < 1f) matrix.postScale(scale, scale)
            val degrees = rotationOf(source)
            if (degrees != 0f) matrix.postRotate(degrees)
            val photo = if (matrix.isIdentity) decoded else Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)

            // 3. Save as JPEG.
            dir.mkdirs()
            val file = File(dir, "${UUID.randomUUID()}.jpg")
            FileOutputStream(file).use { photo.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
            file.absolutePath
        }.getOrNull()
    }

    override suspend fun read(path: String): ByteArray? = withContext(Dispatchers.IO) {
        File(path).takeIf { it.isFile }?.readBytes()
    }

    override suspend fun delete(path: String) {
        withContext(Dispatchers.IO) { File(path).takeIf { it.isFile && it.parentFile == dir }?.delete() }
    }

    private fun rotationOf(source: Uri): Float = runCatching {
        context.contentResolver.openInputStream(source)?.use { stream ->
            when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
    }.getOrDefault(0f)

    private companion object {
        /** Enough for the AI to recognise food, small enough to send quickly (~100–200 KB). */
        const val MAX_SIDE_PX = 1024
        const val JPEG_QUALITY = 85
    }
}
