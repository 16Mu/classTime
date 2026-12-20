package com.wind.ggbond.classtime.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

internal class WallpaperImageStore(private val context: Context) {
    private val directory get() = File(context.filesDir, "backgrounds").apply { mkdirs() }

    suspend fun read(uri: Uri, maxDimension: Int = 2560): Bitmap = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "无法读取这张图片" }
        require(bounds.outMimeType in setOf("image/jpeg", "image/png", "image/webp", "image/heif", "image/heic", "image/bmp", "image/avif")) { "请选择静态图片" }
        if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                require(!info.isAnimated) { "请选择静态图片" }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val ratio = maxDimension.toFloat() / maxOf(info.size.width, info.size.height)
                if (ratio < 1f) decoder.setTargetSize((info.size.width * ratio).toInt().coerceAtLeast(1), (info.size.height * ratio).toInt().coerceAtLeast(1))
            }
        } else {
            if (bounds.outMimeType == "image/webp") resolver.openInputStream(uri)?.use {
                val header = ByteArray(21)
                val count = it.read(header)
                require(count < 21 || header.copyOfRange(12, 16).decodeToString() != "VP8X" || header[20].toInt() and 2 == 0) { "请选择静态图片" }
            }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxDimension) sample *= 2
            val bitmap = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: error("无法读取这张图片")
            val orientation = if (bounds.outMimeType == "image/jpeg") resolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } else ExifInterface.ORIENTATION_NORMAL
            val matrix = Matrix().apply {
                when (orientation) {
                    2 -> setScale(-1f, 1f)
                    3 -> setRotate(180f)
                    4 -> setScale(1f, -1f)
                    5 -> { setRotate(90f); postScale(-1f, 1f) }
                    6 -> setRotate(90f)
                    7 -> { setRotate(270f); postScale(-1f, 1f) }
                    8 -> setRotate(270f)
                }
            }
            if (matrix.isIdentity) bitmap else Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also { bitmap.recycle() }
        }
    }

    @Suppress("DEPRECATION")
    suspend fun save(uri: Uri): Uri = withContext(Dispatchers.IO) {
        val bitmap = read(uri)
        val file = File(directory, "${UUID.randomUUID()}.webp")
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            Bitmap.CompressFormat.WEBP
        }
        try {
            file.outputStream().use { check(bitmap.compress(format, 92, it)) { "图片保存失败" } }
            Uri.fromFile(file)
        } catch (e: Exception) {
            file.delete()
            throw e
        } finally { bitmap.recycle() }
    }

    suspend fun delete(uri: String) = withContext(Dispatchers.IO) {
        val file = Uri.parse(uri).path?.let(::File) ?: return@withContext
        if (file.canonicalFile.parentFile == directory.canonicalFile) file.delete()
    }
}
