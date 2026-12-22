package com.wind.ggbond.classtime.ui.screen.settings

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TimetableDisplayModeSelectorTest {
    @get:Rule val compose = createComposeRule()

    private fun showSelector() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                Surface {
                    Column(Modifier.width(360.dp).padding(16.dp)) {
                        Text("课程表显示模式", style = MaterialTheme.typography.titleMedium)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("课程聚焦", Modifier.weight(1f))
                            Switch(focus, { focus = it }, Modifier.testTag("focus-switch"))
                        }
                        TimetableDisplayModeSelector(adaptive, { adaptive = it }, Modifier.padding(top = 12.dp), focus = focus)
                    }
                }
            }
        }
        compose.mainClock.advanceTimeByFrame()
    }

    private var adaptive by mutableStateOf(true)
    private var focus by mutableStateOf(false)
    private var dark by mutableStateOf(true)

    @Test fun tappingEitherPreviewSelectsItsMode() {
        showSelector()
        compose.onNodeWithTag("display-mode-overview").assertIsSelected()
        compose.onNodeWithTag("scroll-animation", useUnmergedTree = true).performTouchInput { click() }
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithTag("display-mode-scroll").assertIsSelected()
        compose.onNodeWithTag("display-mode-overview").assertIsNotSelected()
        compose.onNodeWithTag("overview-animation", useUnmergedTree = true).performTouchInput { click() }
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithTag("display-mode-overview").assertIsSelected()
    }

    @Test fun 总览保持完整布局且滚动往返时课程逐格一致() {
        showSelector()
        val overviewStart = image("overview-animation")
        val scrollingStart = image("scroll-animation")
        assertMatchingCells(overviewStart, scrollingStart, 0..6, atBottom = false)
        save("modes-dark-start.png")
        compose.mainClock.advanceTimeBy(3400)
        assertTrue("总览和课程颜色应保持稳定，便于比较", overviewStart.sameAs(image("overview-animation")))
        assertFalse("未选中的滚动预览也应持续播放", scrollingStart.sameAs(image("scroll-animation")))
        assertMatchingCells(image("overview-animation"), image("scroll-animation"), 5..11, atBottom = true)
        save("modes-dark-expanded-and-scrolled.png")
        compose.mainClock.advanceTimeBy(3200)
        assertTrue("滚动动画应循环回到顶部", scrollingStart.sameAs(image("scroll-animation")))
        compose.runOnIdle { dark = false }
        compose.mainClock.advanceTimeByFrame()
        save("modes-light.png")
        compose.runOnIdle { focus = true }
        compose.mainClock.advanceTimeBy(320)
        save("modes-focus.png")
    }

    @Test fun 页面刚打开时聚焦立即响应且保持目标布局() {
        showSelector()
        val overviewStart = image("overview-animation")
        val scrollStart = image("scroll-animation")
        val original = firstCourseSize(overviewStart)
        val originalScroll = firstCourseSize(scrollStart)
        save("focus-off.png")
        toggleFocus()
        compose.mainClock.advanceTimeBy(64)
        val early = firstCourseSize(image("overview-animation"))
        assertTrue("开启后第一小段动画就应放大课程", early.second > original.second)
        save("focus-on-64ms.png")
        compose.mainClock.advanceTimeBy(256)
        val focused = image("overview-animation")
        val focusedScroll = image("scroll-animation")
        val expanded = firstCourseSize(focused)
        val expandedScroll = firstCourseSize(focusedScroll)
        assertTrue("聚焦应清楚地腾出空行空间", expanded.second > original.second * 1.2f)
        assertTrue("两边都应收窄空列并扩宽课程", expanded.first > original.first && expandedScroll.first > originalScroll.first)
        assertEquals("滚动模式课程行高保持不变", originalScroll.second.toDouble(), expandedScroll.second.toDouble(), 1.0)
        save("focus-on-settled.png")
        compose.mainClock.advanceTimeBy(400)
        assertTrue("聚焦结束后应停留在开启布局", focused.sameAs(image("overview-animation")))
        assertTrue("开关切换后应暂停自动滚动以便比较", focusedScroll.sameAs(image("scroll-animation")))
        compose.mainClock.advanceTimeBy(4000)
        assertTrue("聚焦不能随着循环动画自行展开", focused.sameAs(image("overview-animation")))
        toggleFocus()
        compose.mainClock.advanceTimeBy(320)
        assertTrue("关闭后应恢复完整布局", overviewStart.sameAs(image("overview-animation")))
    }

    @Test fun 快速开关从当前布局反向且最终状态正确() {
        showSelector()
        val original = image("overview-animation")
        val originalHeight = firstCourseSize(original).second
        toggleFocus()
        compose.mainClock.advanceTimeBy(80)
        val firstHeight = firstCourseSize(image("overview-animation")).second
        toggleFocus()
        compose.mainClock.advanceTimeBy(80)
        val reverseHeight = firstCourseSize(image("overview-animation")).second
        assertTrue("中途关闭应立即转向展开", reverseHeight < firstHeight && reverseHeight > originalHeight)
        save("focus-rapid-reverse.png")
        toggleFocus()
        compose.mainClock.advanceTimeBy(80)
        assertTrue("再次开启应从当前位置继续收拢", firstCourseSize(image("overview-animation")).second > reverseHeight)
        compose.mainClock.advanceTimeBy(320)
        val focused = image("overview-animation")
        repeat(4) { toggleFocus(); compose.mainClock.advanceTimeBy(48) }
        compose.mainClock.advanceTimeBy(320)
        assertTrue("连续快速开关后应落到最后的开启状态", focused.sameAs(image("overview-animation")))
        toggleFocus()
        compose.mainClock.advanceTimeBy(320)
        assertTrue("最终关闭状态应准确复原", original.sameAs(image("overview-animation")))
        save("focus-rapid-final-off.png")
    }

    private fun toggleFocus() = compose.onNodeWithTag("focus-switch").performClick()

    private fun firstCourseSize(bitmap: Bitmap): Pair<Int, Int> {
        val density = bitmap.height / 224f
        val x = (26 * density).toInt()
        val y = (30 * density).toInt()
        val color = bitmap.getPixel(x, y)
        val left = (x downTo 0).first { bitmap.getPixel(it, y) != color }
        val right = (x until bitmap.width).first { bitmap.getPixel(it, y) != color }
        val top = (y downTo 0).first { bitmap.getPixel(x, it) != color }
        val bottom = (y until bitmap.height).first { bitmap.getPixel(x, it) != color }
        return (right - left - 1) to (bottom - top - 1)
    }

    private fun image(tag: String): Bitmap = compose.onNodeWithTag(tag, useUnmergedTree = true)
        .captureToImage().asAndroidBitmap()

    private fun assertMatchingCells(overview: Bitmap, scrolling: Bitmap, sections: IntRange, atBottom: Boolean) {
        val density = overview.height / 224f
        val top = 24f * density
        val viewport = 196f * density
        val scroll = if (atBottom) 12 * 26f * density - viewport else 0f
        for (day in 0..4) for (section in sections) {
            val x = (20f * density + (day + .5f) * (overview.width - 28f * density) / 5).toInt()
            val overviewY = (top + (section + .5f) * viewport / 12).toInt()
            val scrollingY = (top + (section + .5f) * 26f * density - scroll).toInt()
            assertEquals("周${day + 1}第${section + 1}节的课程占用和颜色应一致",
                overview.getPixel(x, overviewY), scrolling.getPixel(x, scrollingY))
        }
    }

    private fun save(name: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.filesDir, "display-mode-review").apply { mkdirs() }
        File(directory, name).outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
