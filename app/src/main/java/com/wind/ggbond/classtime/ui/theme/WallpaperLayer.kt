package com.wind.ggbond.classtime.ui.theme

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import kotlin.math.roundToInt

/**
 * 保留旧版 0–100 对应 0–10 dp 的模糊强度。
 * - 常规展示 (`livePreview = false`)：使用视口级离线预烘焙缓存 + ColorFilter.colorMatrix 融合遮罩，
 *   消除滑动期间逐帧 GPU RenderEffect 高斯模糊与全屏半透明遮罩过绘。
 * - 设置滑块实时预览 (`livePreview = true`)：在 API 31+ 预览卡片使用硬件实时模糊（0 dp 不挂载 blur）
 *   配合 ColorFilter.colorMatrix 融合遮罩，保证拖动滑块跟手顺滑。
 */
@Composable
internal fun WallpaperLayer(
    scheme: BackgroundScheme,
    livePreview: Boolean = false,
) {
    val radius = (scheme.blurRadius / 10f).dp
    val dark = LocalAppDarkTheme.current
    val visibility = if (dark) scheme.darkScrimTransparency else scheme.lightScrimTransparency
    val surface = MaterialTheme.colorScheme.surface
    val scrim = remember(surface, dark, visibility) { wallpaperScrim(surface, dark, visibility) }
    val scrimFilter = remember(scrim) { scrimColorFilter(scrim) }

    if (livePreview && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val context = LocalContext.current
        val request = remember(scheme.uri, context) {
            ImageRequest.Builder(context).data(scheme.uri).build()
        }
        val imageModifier = if (radius > 0.dp) {
            Modifier.fillMaxSize().blur(radius)
        } else {
            Modifier.fillMaxSize()
        }
        AsyncImage(
            model = request,
            contentDescription = null,
            modifier = imageModifier,
            contentScale = ContentScale.Crop,
            colorFilter = scrimFilter,
        )
        return
    }

    val context = LocalContext.current
    val radiusPx = with(LocalDensity.current) { radius.toPx() }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    val bakeKey = if (viewportSize.width > 0 && viewportSize.height > 0) {
        WallpaperBakeKey(
            uri = scheme.uri,
            width = viewportSize.width,
            height = viewportSize.height,
            radiusTenthPx = (radiusPx.coerceAtLeast(0f) * 10f).roundToInt(),
        )
    } else null

    val cached = bakeKey?.let { WallpaperSurfaceCache.get(it) }
    var baked by remember(scheme.uri) {
        mutableStateOf<ImageBitmap?>(cached ?: WallpaperSurfaceCache.getLatestForUri(scheme.uri))
    }

    LaunchedEffect(bakeKey) {
        val key = bakeKey ?: return@LaunchedEffect
        val hit = WallpaperSurfaceCache.get(key)
        if (hit != null) {
            baked = hit
            return@LaunchedEffect
        }
        val generated = WallpaperSurfaceCache.getOrBake(
            context = context,
            uri = scheme.uri,
            width = key.width,
            height = key.height,
            radiusPx = radiusPx,
        )
        if (generated != null) {
            baked = generated
        }
    }

    val display = cached ?: baked
    if (display != null) {
        Image(
            bitmap = display,
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { if (it != viewportSize) viewportSize = it },
            contentScale = ContentScale.Crop,
            colorFilter = scrimFilter,
        )
    } else {
        val fallbackColor = remember(scrim, scheme.seedColor) {
            scrim.compositeOver(Color(scheme.seedColor or (0xFF shl 24)))
        }
        Box(
            Modifier
                .fillMaxSize()
                .onSizeChanged { if (it != viewportSize) viewportSize = it }
                .background(fallbackColor)
        )
    }
}
