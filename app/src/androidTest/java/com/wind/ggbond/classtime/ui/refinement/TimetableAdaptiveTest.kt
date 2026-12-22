package com.wind.ggbond.classtime.ui.refinement

import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.data.local.entity.*
import com.wind.ggbond.classtime.ui.screen.coursecolor.CourseColorEditor
import com.wind.ggbond.classtime.ui.screen.main.components.*
import com.wind.ggbond.classtime.ui.theme.CourseScheduleTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.LocalTime

class TimetableAdaptiveTest {
    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test fun 窄屏大字连续调色与十六进制输入一致() {
        var selected by mutableStateOf("#5B9BD5")
        var valid = true
        compose.setContent {
            CourseScheduleTheme(darkTheme = false) {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, 1.5f)) {
                    Surface(Modifier.width(320.dp).fillMaxHeight().testTag("screen")) {
                        CourseColorEditor("电子产品开发综合实训与嵌入式技术及应用", selected, "#5B9BD5", { selected = it }, onValidityChange = { valid = it })
                    }
                }
            }
        }
        compose.onNodeWithText("颜色代码").performScrollTo().performTextReplacement("00FF00")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        compose.onNodeWithContentDescription("选择色相").performScrollTo().performTouchInput {
            click(androidx.compose.ui.geometry.Offset(width * 2f / 3f, height * .5f))
        }
        compose.onNodeWithContentDescription("饱和度与明度").performScrollTo().performTouchInput {
            click(androidx.compose.ui.geometry.Offset(width * .5f, height * .5f))
        }
        compose.runOnIdle {
            val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(android.graphics.Color.parseColor(selected), it) }
            assertEquals(240f, hsv[0], 2f)
            assertEquals(.5f, hsv[1], .02f)
            assertEquals(.5f, hsv[2], .02f)
        }
        save("color-editor-large-font.png")
        compose.onNodeWithText("颜色代码").performScrollTo().performTextReplacement("FF")
        compose.runOnIdle { assertFalse(valid) }
        compose.onNodeWithText("颜色代码").performTextReplacement("FFFFFF")
        compose.runOnIdle { assertTrue(valid); assertEquals("#FFFFFF", selected) }
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        compose.onNodeWithText("恢复原色").performScrollTo().performClick()
        compose.runOnIdle { assertEquals("#5B9BD5", selected) }
    }

    @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
    @Test fun 聚焦中断反向与横向滑动保持课程位置() {
        var focus by mutableStateOf(false)
        var largeText by mutableStateOf(false)
        lateinit var pager: PagerState
        val times = (1..12).map { ClassTime(sectionNumber = it, startTime = LocalTime.of(8,0).plusMinutes((it - 1)*50L), endTime = LocalTime.of(8,40).plusMinutes((it-1)*50L)) }
        val course = Course(id = 99, courseName = "嵌入式技术及应用", classroom = "电子产品开发综合实训室1", dayOfWeek = 1, startSection = 1, sectionCount = 2, weeks = listOf(1,2))
        compose.setContent {
            CourseScheduleTheme(darkTheme = true) {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, if (largeText) 1.5f else 1f)) {
                    Surface(if (largeText) Modifier.width(320.dp).fillMaxHeight() else Modifier.fillMaxSize()) {
                        pager = rememberPagerState { 2 }
                        HorizontalPager(pager, Modifier.fillMaxSize().testTag("pager")) {
                            GridWeekView(it + 1, mapOf(1 to listOf(course)), times, compactModeEnabled = focus, onCourseClick = {})
                        }
                    }
                }
            }
        }
        val initial = compose.onNodeWithContentDescription("嵌入式技术及应用", substring = true).fetchSemanticsNode().boundsInRoot
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { focus = true }
        compose.mainClock.advanceTimeBy(96)
        compose.runOnUiThread { focus = false }
        compose.mainClock.advanceTimeBy(300)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        val restored = compose.onNodeWithContentDescription("嵌入式技术及应用", substring = true).fetchSemanticsNode().boundsInRoot
        assertEquals(initial.left, restored.left, 1f)
        assertEquals(initial.width, restored.width, 1f)
        assertEquals(initial.height, restored.height, 1f)
        compose.onNodeWithTag("pager").performTouchInput { swipeLeft() }
        compose.runOnIdle { assertEquals(1, pager.settledPage) }
        compose.onNodeWithTag("pager").performTouchInput { swipeRight() }
        compose.runOnIdle { assertEquals(0, pager.settledPage) }
        save("grid-dark.png", "pager")
        compose.runOnIdle { largeText = true }
        save("grid-narrow-large-font.png", "pager")
        val titleLayouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        compose.onNodeWithText(course.courseName, useUnmergedTree = true)
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { it(titleLayouts) }
        assertTrue("窄屏大字号仍应显示课程名文字，不能只剩省略号", titleLayouts.single().lineCount >= 2 && !titleLayouts.single().isLineEllipsized(0))
        compose.runOnIdle { focus = true }
        save("grid-focus-large-font.png", "pager")
    }

    @Test fun 横屏可滚动完成选色并保留完整课程名称() {
        compose.runOnUiThread { compose.activity.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        compose.waitUntil(5000) { compose.activity.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE }
        var selected by mutableStateOf("#5B9BD5")
        compose.setContent {
            CourseScheduleTheme(darkTheme = true) {
                Surface(Modifier.fillMaxSize().testTag("screen")) {
                    CourseColorEditor("嵌入式技术及应用", selected, "#5B9BD5", { selected = it })
                }
            }
        }
        compose.onNodeWithText("颜色代码").performScrollTo().performTextReplacement("FFD666")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        compose.runOnIdle { assertEquals("#FFD666", selected) }
        save("color-editor-landscape.png")
        compose.onNodeWithText("恢复原色").performScrollTo().performClick()
        compose.runOnIdle { assertEquals("#5B9BD5", selected) }
        compose.runOnUiThread { compose.activity.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }

    private fun save(name: String, tag: String = "screen") {
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "ui-refinement").apply { mkdirs() }
        File(dir, name).outputStream().use { compose.onNodeWithTag(tag).captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
