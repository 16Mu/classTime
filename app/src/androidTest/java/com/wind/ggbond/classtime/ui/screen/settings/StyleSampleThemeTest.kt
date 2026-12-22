package com.wind.ggbond.classtime.ui.screen.settings

import android.graphics.Bitmap
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.model.CourseCardMode
import com.wind.ggbond.classtime.data.model.CourseCardStyleDefaults
import com.wind.ggbond.classtime.ui.theme.*
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class StyleSampleThemeTest {
    @get:Rule val compose = createComposeRule()

    @Test fun 切换壁纸色和明暗后固定预览与课程配色一致() {
        val courses = listOf("信号分析", "数字电路").mapIndexed { i, name ->
            Course(id = i + 1L, courseName = name, scheduleId = 37, dayOfWeek = 7, startSection = 9)
        }
        var seed by mutableStateOf(0xffc45b16.toInt())
        var dark by mutableStateOf(false)
        var mode by mutableStateOf(CourseCardMode.GRID)
        val manual = "#51BD99"
        val directory = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "theme-review").apply { mkdirs() }
        compose.setContent {
            val scheme = remember(seed) { SeedTheme(seed) }
            val wallpaper = BackgroundScheme(id = "preview", uri = "", seedColor = seed,
                courseColors = mapOf("37:信号分析" to manual, "99:信号分析" to "#FFFFFF"))
            val library = WallpaperLibrary(listOf(wallpaper), wallpaper.id, true)
            val colors = WallpaperCoursePalette.colors(courses, library.courseTheme(37))
            CourseScheduleTheme(darkTheme = dark, customDynamicColorScheme = if (dark) scheme.dark else scheme.light) {
                CompositionLocalProvider(LocalWallpaperLibrary provides library, LocalWallpaperEnabled provides true,
                    LocalPaletteCourses provides courses, LocalCourseColors provides colors) {
                    Surface {
                        CourseCardStyleEditor(mode, CourseCardStyleDefaults.forMode(mode), Modifier.fillMaxSize(),
                            onStyleChange = { _, _ -> }, onCommit = {},
                            previewContent = { m, s, modifier -> StyleSample(m, s, modifier) })
                    }
                }
            }
        }
        fun save(name: String) {
            File(directory, "$name.png").outputStream().use {
                compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
        fun card(name: String) = compose.onNodeWithContentDescription(name, substring = true).captureToImage().asAndroidBitmap()
        fun fill(name: String): Int = card(name).let { it.getPixel(it.width / 2, it.height - 13) }
        val fixed = android.graphics.Color.parseColor(manual)
        assertEquals(fixed, fill("信号分析"))
        val actual = fill("数字电路")
        val sample = fill("高等数学")
        save("warm")
        compose.runOnIdle { seed = 0xff1565c0.toInt() }
        assertNotEquals(actual, fill("数字电路"))
        assertNotEquals(sample, fill("高等数学"))
        assertEquals(fixed, fill("信号分析"))
        save("cool")
        compose.runOnIdle { dark = true }
        val handle = compose.onNodeWithContentDescription("调整预览高度")
        val before = handle.fetchSemanticsNode().boundsInRoot.top
        handle.performTouchInput { down(center); moveBy(Offset(0f, -160f), 160) }
        compose.waitForIdle()
        save("drag")
        handle.performTouchInput { up() }
        assertTrue(handle.fetchSemanticsNode().boundsInRoot.top < before - 50f)
        compose.runOnIdle { mode = CourseCardMode.SCROLL }
        val first = card("信号分析")
        assertEquals(fixed, first.getPixel(4, first.height / 2))
        save("list")
    }
}
