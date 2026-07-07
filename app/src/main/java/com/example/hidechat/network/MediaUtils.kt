package com.example.hidechat.network

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.File

object MediaUtils {
    private const val MAX_IMAGE_DIMENSION = 1280
    private const val IMAGE_JPEG_QUALITY = 80
    const  val MAX_VIDEO_MB: Int = 10
    private val MAX_VIDEO_BYTES: Long = MAX_VIDEO_MB.toLong() * 1024 * 1024
    private const val CACHE_DIR_NAME = "hidechat_media"
    private const val FILES_DIR_NAME = "hidechat_media"

    fun encodeImage(context: Context, uri: Uri): Pair<String, String>? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            val scale = maxOf(
                bounds.outWidth  / MAX_IMAGE_DIMENSION,
                bounds.outHeight / MAX_IMAGE_DIMENSION,
                1
            )

            val opts = BitmapFactory.Options().apply { inSampleSize = scale }
            val bitmap = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return null

            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, IMAGE_JPEG_QUALITY, out)
            val base64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            bitmap.recycle()
            Pair(base64, "image/jpeg")
        } catch (e: Exception) {
            Log.e("HideChat", "encodeImage błąd: ${e.message}")
            null
        }
    }

    fun encodeVideo(context: Context, uri: Uri): Pair<String, String>? {
        return try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return null
            if (bytes.size.toLong() > MAX_VIDEO_BYTES) {
                Log.w("HideChat", "encodeVideo: plik za duży (${bytes.size / 1024 / 1024} MB)")
                return null
            }
            val mime  = context.contentResolver.getType(uri) ?: "video/mp4"
            val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            Pair(base64, mime)
        } catch (e: Exception) {
            Log.e("HideChat", "encodeVideo błąd: ${e.message}")
            null
        }
    }

    fun decodeToCacheFile(
        context: Context,
        id: String,
        base64Data: String,
        mime: String
    ): File {
        val ext  = extensionFromMime(mime)
        val dir  = File(context.cacheDir, CACHE_DIR_NAME).also { it.mkdirs() }
        val file = File(dir, "$id.$ext")
        if (!file.exists()) {
            val bytes = Base64.decode(base64Data, Base64.NO_WRAP)
            file.writeBytes(bytes)
        }
        return file
    }

    fun saveToInternalFile(
        context: Context,
        id: String,
        base64Data: String,
        mime: String
    ): String? {
        return try {
            val ext  = extensionFromMime(mime)
            val dir  = File(context.filesDir, FILES_DIR_NAME).also { it.mkdirs() }
            val file = File(dir, "$id.$ext")
            if (!file.exists()) {
                val bytes = Base64.decode(base64Data, Base64.NO_WRAP)
                file.writeBytes(bytes)
            }
            file.absolutePath
        } catch (e: Exception) {
            Log.e("HideChat", "saveToInternalFile błąd: ${e.message}")
            null
        }
    }

    fun clearMediaCache(context: Context) {
        try {
            File(context.cacheDir, CACHE_DIR_NAME).deleteRecursively()
            File(context.filesDir, FILES_DIR_NAME).deleteRecursively()
            Log.d("HideChat", "Pliki mediów wyczyszczone.")
        } catch (e: Exception) {
            Log.e("HideChat", "Błąd czyszczenia mediów: ${e.message}")
        }
    }

    private fun extensionFromMime(mime: String): String = when {
        mime.contains("jpeg") || mime.contains("jpg") -> "jpg"
        mime.contains("png") -> "png"
        mime.contains("gif") -> "gif"
        mime.contains("webm") -> "webm"
        mime.contains("3gp") -> "3gp"
        mime.contains("mkv") -> "mkv"
        mime.contains("mp4") -> "mp4"
        else -> "bin"
    }
}
