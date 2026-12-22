package com.wind.ggbond.classtime.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.HardwareRenderer
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.hardware.HardwareBuffer
import android.media.ExifInterface
import android.media.ImageReader
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 数学等价于在完全不透明的壁纸上执行 `SrcOver(scrim, wallpaper)` 混合的色彩矩阵：
 * `C_out = (1 - a) * C_in + a * S_rgb`。
 * 将遮罩融合进壁纸单次纹理采样着色器，消除独立全屏半透明遮罩层过绘。
 */
internal fun scrimColorFilter(scrim: Color): ColorFilter {
    val a = scrim.alpha.coerceIn(0f, 1f)
    val inv = 1f - a
    return ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                inv, 0f, 0f, 0f, a * scrim.red * 255f,
                0f, inv, 0f, 0f, a * scrim.green * 255f,
                0f, 0f, inv, 0f, a * scrim.blue * 255f,
                0f, 0f, 0f, 1f, 0f,
            )
        )
    )
}

internal data class WallpaperBakeKey(
    val uri: String,
    val width: Int,
    val height: Int,
    val radiusTenthPx: Int,
)

/**
 * 视口级离线壁纸烘焙缓存：
 * - 将原图按精确视口尺寸 CenterCrop 解码裁剪，避免高分辨率横图上传冗余纹理像素；
 * - 当存在模糊度时，在离屏一次性烘焙（API 31+ 优先单次 GPU RenderEffect 离屏烘焙，
 *   失败或 API 26-30 回退为 3-pass 分离滑动窗口均值滤波），输出常驻显存的 HARDWARE ImageBitmap；
 * - 左右滑动课表时只需绘制单层不透明纹理 + ColorFilter，0 逐帧 RenderEffect / saveLayer 开销。
 */
internal object WallpaperSurfaceCache {
    private const val MAX_ENTRIES = 3

    private val lock = Any()
    private val cache = object : LruCache<WallpaperBakeKey, ImageBitmap>(MAX_ENTRIES) {}

    fun get(key: WallpaperBakeKey): ImageBitmap? = synchronized(lock) { cache.get(key) }

    fun getLatestForUri(uri: String): ImageBitmap? = synchronized(lock) {
        var matched: ImageBitmap? = null
        for ((k, v) in cache.snapshot()) {
            if (k.uri == uri) matched = v
        }
        matched
    }

    fun evictUri(uri: String) {
        synchronized(lock) {
            for (k in cache.snapshot().keys) {
                if (k.uri == uri) cache.remove(k)
            }
        }
    }

    fun clear() {
        synchronized(lock) { cache.evictAll() }
    }

    suspend fun getOrBake(
        context: Context,
        uri: String,
        width: Int,
        height: Int,
        radiusPx: Float,
    ): ImageBitmap? {
        if (uri.isBlank() || width <= 0 || height <= 0) return null
        val clampedRadius = radiusPx.coerceAtLeast(0f)
        val key = WallpaperBakeKey(
            uri = uri,
            width = width,
            height = height,
            radiusTenthPx = (clampedRadius * 10f).roundToInt(),
        )
        get(key)?.let { return it }

        val baked = withContext(Dispatchers.Default) {
            bakeBitmap(context.applicationContext, uri, width, height, clampedRadius)
        } ?: return null

        val imageBitmap = baked.asImageBitmap()
        synchronized(lock) {
            cache.put(key, imageBitmap)
        }
        return imageBitmap
    }

    private suspend fun bakeBitmap(
        context: Context,
        uriString: String,
        targetWidth: Int,
        targetHeight: Int,
        radiusPx: Float,
    ): Bitmap? {
        val cropped = decodeCenterCropped(context, uriString, targetWidth, targetHeight) ?: return null
        if (radiusPx <= 0.5f) {
            return promoteToHardwareOrKeep(cropped)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val gpuBlurred = runCatching {
                bakeBlurWithHardwareRenderer(cropped, targetWidth, targetHeight, radiusPx)
            }.getOrNull()
            if (gpuBlurred != null) {
                cropped.recycle()
                return gpuBlurred
            }
        }

        val cpuBlurred = runCatching {
            bakeBlurOnCpu(cropped, targetWidth, targetHeight, radiusPx)
        }.getOrNull()
        cropped.recycle()
        return cpuBlurred?.let { promoteToHardwareOrKeep(it) }
    }

    private fun promoteToHardwareOrKeep(software: Bitmap): Bitmap {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && software.config != Bitmap.Config.HARDWARE) {
            val hw = runCatching { software.copy(Bitmap.Config.HARDWARE, false) }.getOrNull()
            if (hw != null) {
                software.recycle()
                return hw
            }
        }
        return software
    }

    private fun decodeCenterCropped(
        context: Context,
        uriString: String,
        targetWidth: Int,
        targetHeight: Int,
    ): Bitmap? {
        val parsedUri = Uri.parse(uriString)
        val decoded = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                decodeWithImageDecoder(context, parsedUri, uriString, targetWidth, targetHeight)
            } else {
                decodeWithBitmapFactory(context, parsedUri, uriString, targetWidth, targetHeight)
            }
        }.getOrNull() ?: return null

        val out = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val scale = max(targetWidth.toFloat() / decoded.width, targetHeight.toFloat() / decoded.height)
        val srcCropW = targetWidth / scale
        val srcCropH = targetHeight / scale
        val srcLeft = ((decoded.width - srcCropW) / 2f).roundToInt().coerceIn(0, decoded.width - 1)
        val srcTop = ((decoded.height - srcCropH) / 2f).roundToInt().coerceIn(0, decoded.height - 1)
        val srcRight = (srcLeft + srcCropW).roundToInt().coerceIn(srcLeft + 1, decoded.width)
        val srcBottom = (srcTop + srcCropH).roundToInt().coerceIn(srcTop + 1, decoded.height)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        canvas.drawBitmap(
            decoded,
            Rect(srcLeft, srcTop, srcRight, srcBottom),
            Rect(0, 0, targetWidth, targetHeight),
            paint,
        )
        decoded.recycle()
        return out
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun decodeWithImageDecoder(
        context: Context,
        uri: Uri,
        raw: String,
        targetWidth: Int,
        targetHeight: Int,
    ): Bitmap {
        val source = when {
            uri.scheme == "file" -> ImageDecoder.createSource(File(requireNotNull(uri.path)))
            uri.scheme.isNullOrEmpty() -> ImageDecoder.createSource(File(raw))
            else -> ImageDecoder.createSource(context.contentResolver, uri)
        }
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val srcW = info.size.width.coerceAtLeast(1)
            val srcH = info.size.height.coerceAtLeast(1)
            val cropScale = max(targetWidth.toFloat() / srcW, targetHeight.toFloat() / srcH)
            if (cropScale < 1f) {
                decoder.setTargetSize(
                    (srcW * cropScale).roundToInt().coerceAtLeast(targetWidth),
                    (srcH * cropScale).roundToInt().coerceAtLeast(targetHeight),
                )
            }
        }
    }

    private fun decodeWithBitmapFactory(
        context: Context,
        uri: Uri,
        raw: String,
        targetWidth: Int,
        targetHeight: Int,
    ): Bitmap? {
        fun openStream() = when {
            uri.scheme == "file" -> File(requireNotNull(uri.path)).inputStream()
            uri.scheme.isNullOrEmpty() -> File(raw).inputStream()
            else -> context.contentResolver.openInputStream(uri)
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openStream()?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val srcW = bounds.outWidth
        val srcH = bounds.outHeight
        if (srcW <= 0 || srcH <= 0) return null

        var sample = 1
        while (srcW / (sample * 2) >= targetWidth && srcH / (sample * 2) >= targetHeight) {
            sample *= 2
        }
        val bitmap = openStream()?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            })
        } ?: return null

        val orientation = runCatching {
            openStream()?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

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
        return if (matrix.isIdentity) {
            bitmap
        } else {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                .also { bitmap.recycle() }
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun bakeBlurWithHardwareRenderer(
        source: Bitmap,
        width: Int,
        height: Int,
        radiusPx: Float,
    ): Bitmap? {
        val usage = HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or HardwareBuffer.USAGE_GPU_COLOR_OUTPUT
        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 1, usage)
        val renderer = HardwareRenderer()
        try {
            val node = RenderNode("wallpaper-blur-bake").apply {
                setPosition(0, 0, width, height)
                setRenderEffect(RenderEffect.createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP))
            }
            val recordingCanvas = node.beginRecording(width, height)
            recordingCanvas.drawBitmap(source, 0f, 0f, null)
            node.endRecording()

            renderer.setSurface(reader.surface)
            renderer.setContentRoot(node)
            renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw()

            val image = reader.acquireNextImage() ?: return null
            try {
                val buffer = image.hardwareBuffer ?: return null
                try {
                    val wrapped = Bitmap.wrapHardwareBuffer(buffer, null) ?: return null
                    return try {
                        wrapped.copy(Bitmap.Config.HARDWARE, false)
                    } finally {
                        wrapped.recycle()
                    }
                } finally {
                    buffer.close()
                }
            } finally {
                image.close()
            }
        } finally {
            renderer.destroy()
            reader.close()
        }
    }

    /**
     * 3-pass 分离滑动窗口均值滤波（近似高斯模糊，误差 < 1%），
     * 按半径自适应降采样保持计算复杂度 O(1)/像素，并在最后缩放回目标视口尺寸。
     */
    internal suspend fun bakeBlurOnCpu(
        source: Bitmap,
        targetWidth: Int,
        targetHeight: Int,
        radiusPx: Float,
    ): Bitmap {
        val scale = min(1f, min(960f / max(source.width, source.height), 12f / radiusPx.coerceAtLeast(1f)))
        val workW = (source.width * scale).roundToInt().coerceAtLeast(1)
        val workH = (source.height * scale).roundToInt().coerceAtLeast(1)
        val input = if (workW == source.width && workH == source.height) {
            source
        } else {
            Bitmap.createScaledBitmap(source, workW, workH, true)
        }
        val boxRadius = (radiusPx * scale).roundToInt().coerceAtLeast(1)
        val blurredSmall = try {
            threePassBoxBlur(input, boxRadius)
        } finally {
            if (input !== source) input.recycle()
        }
        if (blurredSmall.width == targetWidth && blurredSmall.height == targetHeight) {
            return blurredSmall
        }
        return Bitmap.createScaledBitmap(blurredSmall, targetWidth, targetHeight, true)
            .also { blurredSmall.recycle() }
    }

    internal suspend fun threePassBoxBlur(input: Bitmap, radius: Int): Bitmap {
        val width = input.width
        val height = input.height
        val pixels = IntArray(width * height)
        val scratch = IntArray(pixels.size)
        input.getPixels(pixels, 0, width, 0, 0, width, height)
        repeat(3) {
            blurRowsTransposed(pixels, scratch, width, height, radius)
            blurRowsTransposed(scratch, pixels, height, width, radius)
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    private suspend fun blurRowsTransposed(
        src: IntArray,
        dst: IntArray,
        width: Int,
        height: Int,
        radius: Int,
    ) {
        val count = 2 * radius + 1
        for (y in 0 until height) {
            if (y and 31 == 0) yield()
            val start = y * width
            var a = 0
            var r = 0
            var g = 0
            var b = 0
            for (x in -radius..radius) {
                val pixel = src[start + x.coerceIn(0, width - 1)]
                a += pixel ushr 24
                r += (pixel ushr 16) and 255
                g += (pixel ushr 8) and 255
                b += pixel and 255
            }
            for (x in 0 until width) {
                dst[x * height + y] = ((a / count) shl 24) or
                    ((r / count) shl 16) or
                    ((g / count) shl 8) or
                    (b / count)
                val left = src[start + (x - radius).coerceAtLeast(0)]
                val right = src[start + (x + radius + 1).coerceAtMost(width - 1)]
                a += (right ushr 24) - (left ushr 24)
                r += ((right ushr 16) and 255) - ((left ushr 16) and 255)
                g += ((right ushr 8) and 255) - ((left ushr 8) and 255)
                b += (right and 255) - (left and 255)
            }
        }
    }
}
