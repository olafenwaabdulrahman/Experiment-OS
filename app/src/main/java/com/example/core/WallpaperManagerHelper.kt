package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

/**
 * Saves a user-picked Home wallpaper from Android's zero-permission Photo Picker into
 * app-private storage with safe downsampling so large camera photos never cause OOM crashes.
 */
object WallpaperManagerHelper {
    private const val FILE_NAME = "custom_wallpaper.jpg"
    private const val MAX_DIM_PX = 1920

    fun saveFromUri(context: Context, uri: Uri): Result<String> {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, boundsOpts)
            } ?: return Result.failure(IllegalStateException("Unable to read selected image."))

            var sample = 1
            val maxSide = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
            while (maxSide / sample > MAX_DIM_PX) {
                sample *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bitmap = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return Result.failure(IllegalStateException("Could not decode image file."))

            val target = File(context.filesDir, FILE_NAME)
            val tmp = File(context.filesDir, "$FILE_NAME.tmp")
            FileOutputStream(tmp).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            bitmap.recycle()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            Result.success(target.absolutePath)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun clear(context: Context) {
        try {
            File(context.filesDir, FILE_NAME).delete()
        } catch (_: Exception) {
        }
    }

    fun existingPath(context: Context): String {
        val f = File(context.filesDir, FILE_NAME)
        return if (f.exists() && f.length() > 0L) f.absolutePath else ""
    }
}
