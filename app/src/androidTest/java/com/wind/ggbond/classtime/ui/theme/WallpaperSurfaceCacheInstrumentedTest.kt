package com.wind.ggbond.classtime.ui.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID

class WallpaperSurfaceCacheInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    private fun createStripeWallpaper(): File {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.cacheDir, "stripe-${UUID.randomUUID()}.png")
        val bitmap = Bitmap.createBitmap(600, 800, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint()
        for (x in 0 until 600 step 14) {
            paint.color = if (x % 28 == 0) 0xFF336F99.toInt() else 0xFFF4BC71.toInt()
            canvas.drawRect(x.toFloat(), 0f, x + 14f, 800f, paint)
        }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return file
    }

    private fun edgeDetail(bitmap: Bitmap): Int {
        val y = bitmap.height / 2
        return (bitmap.width / 5 until bitmap.width * 4 / 5 step 3).sumOf { x ->
            kotlin.math.abs(
                android.graphics.Color.red(bitmap.getPixel(x, y)) -
                    android.graphics.Color.red(bitmap.getPixel(x - 3, y))
            )
        }
    }

    @Test
    fun 离线预烘焙支持零模糊与高模糊并命中缓存且视觉梯度一致() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = createStripeWallpaper()
        val uri = Uri.fromFile(file).toString()
        WallpaperSurfaceCache.clear()
        try {
            val sharp1 = WallpaperSurfaceCache.getOrBake(context, uri, 300, 400, 0f)
            val sharp2 = WallpaperSurfaceCache.getOrBake(context, uri, 300, 400, 0f)
            assertNotNull("0 模糊离线烘焙应返回有效 ImageBitmap", sharp1)
            assertSame("相同参数二次读取必须直接命中缓存", sharp1, sharp2)

            val blurred = WallpaperSurfaceCache.getOrBake(context, uri, 300, 400, 30f)
            assertNotNull("高模糊离线烘焙应返回有效 ImageBitmap", blurred)

            var blurRadius by mutableIntStateOf(0)
            compose.setContent {
                CourseScheduleTheme(darkTheme = false) {
                    Box(Modifier.size(200.dp, 260.dp).testTag("wallpaper-baked-host")) {
                        WallpaperLayer(
                            scheme = BackgroundScheme(uri = uri, blurRadius = blurRadius),
                            livePreview = false,
                        )
                    }
                }
            }
            compose.waitUntil(8000) {
                val bmp = compose.onNodeWithTag("wallpaper-baked-host").captureToImage().asAndroidBitmap()
                edgeDetail(bmp) > 500
            }
            val sharpDetail = edgeDetail(
                compose.onNodeWithTag("wallpaper-baked-host").captureToImage().asAndroidBitmap()
            )

            compose.runOnIdle { blurRadius = 100 }
            compose.waitUntil(8000) {
                val bmp = compose.onNodeWithTag("wallpaper-baked-host").captureToImage().asAndroidBitmap()
                edgeDetail(bmp) < sharpDetail / 2
            }
            val blurredDetail = edgeDetail(
                compose.onNodeWithTag("wallpaper-baked-host").captureToImage().asAndroidBitmap()
            )
            assertTrue(
                "高模糊离线烘焙后边缘锐度应显著下降 (sharp=$sharpDetail, blurred=$blurredDetail)",
                blurredDetail < sharpDetail / 2,
            )

            compose.runOnIdle { blurRadius = 0 }
            compose.waitUntil(8000) {
                val bmp = compose.onNodeWithTag("wallpaper-baked-host").captureToImage().asAndroidBitmap()
                edgeDetail(bmp) >= (sharpDetail * 0.9f).toInt()
            }
        } finally {
            WallpaperSurfaceCache.evictUri(uri)
            file.delete()
        }
    }
}
