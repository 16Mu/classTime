package com.wind.ggbond.classtime.ui.theme

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.BitmapImage
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** 保留旧版 0–100 对应 0–10 dp 的强度。遮罩和前景都在模糊后的图片之上绘制。 */
@Composable
internal fun WallpaperLayer(scheme: BackgroundScheme) {
    val radius = (scheme.blurRadius / 10f).dp
    val dark = LocalAppDarkTheme.current
    val visibility = if (dark) scheme.darkScrimTransparency else scheme.lightScrimTransparency
    Box(Modifier.fillMaxSize()) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AsyncImage(scheme.uri, null, Modifier.fillMaxSize().blur(radius), contentScale = ContentScale.Crop)
        } else key(scheme.uri) {
            LegacyWallpaper(scheme.uri, with(LocalDensity.current) { radius.toPx() })
        }
        Box(Modifier.matchParentSize().background(wallpaperScrim(MaterialTheme.colorScheme.surface, dark, visibility)))
    }
}

/** Android 8–11 只解码一次，滑动时在后台处理缩小的副本，不修改 Coil 缓存的原图。 */
@Composable
private fun LegacyWallpaper(uri: String, radiusPx: Float) {
    val context = LocalContext.current
    val request = remember(uri, context) { ImageRequest.Builder(context).data(uri).allowHardware(false).build() }
    var original by remember { mutableStateOf<Bitmap?>(null) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var blurred by remember { mutableStateOf<Bitmap?>(null) }
    val source = original
    LaunchedEffect(source, size, radiusPx) {
        if (source == null || radiusPx <= 0f || size == IntSize.Zero) {
            blurred = null
            return@LaunchedEffect
        }
        blurred = withContext(Dispatchers.Default) {
            val cropScale = maxOf(size.width.toFloat() / source.width, size.height.toFloat() / source.height)
            val scale = minOf(1f, 960f / maxOf(source.width, source.height), 10f * cropScale / radiusPx)
            val width = (source.width * scale).roundToInt().coerceAtLeast(1)
            val height = (source.height * scale).roundToInt().coerceAtLeast(1)
            val input = Bitmap.createScaledBitmap(source, width, height, true)
            val radius = (radiusPx * scale / cropScale).roundToInt().coerceAtLeast(1)
            blurBitmap(input, radius)
        }
    }
    val result = blurred
    if (result != null && radiusPx > 0f) {
        Image(result.asImageBitmap(), null, Modifier.fillMaxSize().onSizeChanged { size = it }, contentScale = ContentScale.Crop)
    } else {
        AsyncImage(request, null, Modifier.fillMaxSize().onSizeChanged { size = it }, contentScale = ContentScale.Crop,
            onSuccess = { original = (it.result.image as? BitmapImage)?.bitmap })
    }
}

/** 两次可分离均值滤波近似高斯模糊。滑动窗口让每个像素的成本与半径无关。 */
private suspend fun blurBitmap(input: Bitmap, radius: Int): Bitmap {
    val width = input.width
    val height = input.height
    val pixels = IntArray(width * height)
    val scratch = IntArray(pixels.size)
    input.getPixels(pixels, 0, width, 0, 0, width, height)
    repeat(2) {
        blurRows(pixels, scratch, width, height, radius)
        blurRows(scratch, pixels, height, width, radius)
    }
    return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
}

private suspend fun blurRows(src: IntArray, dst: IntArray, width: Int, height: Int, radius: Int) {
    val count = 2 * radius + 1
    for (y in 0 until height) {
        if (y % 32 == 0) kotlinx.coroutines.yield()
        val start = y * width
        var a = 0
        var r = 0
        var g = 0
        var b = 0
        for (x in -radius..radius) {
            val pixel = src[start + x.coerceIn(0, width - 1)]
            a += pixel ushr 24
            r += pixel ushr 16 and 255
            g += pixel ushr 8 and 255
            b += pixel and 255
        }
        for (x in 0 until width) {
            dst[x * height + y] = (a / count shl 24) or (r / count shl 16) or (g / count shl 8) or (b / count)
            val left = src[start + (x - radius).coerceAtLeast(0)]
            val right = src[start + (x + radius + 1).coerceAtMost(width - 1)]
            a += (right ushr 24) - (left ushr 24)
            r += (right ushr 16 and 255) - (left ushr 16 and 255)
            g += (right ushr 8 and 255) - (left ushr 8 and 255)
            b += (right and 255) - (left and 255)
        }
    }
}
