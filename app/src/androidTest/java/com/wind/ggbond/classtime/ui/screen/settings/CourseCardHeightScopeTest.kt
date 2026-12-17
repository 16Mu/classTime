package com.wind.ggbond.classtime.ui.screen.settings

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.data.model.CourseCardHeightMode
import com.wind.ggbond.classtime.data.model.CourseCardMode
import com.wind.ggbond.classtime.data.model.TimetableCardStyles
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class CourseCardHeightScopeTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun 切换显示模式时只开放当前模式的设置() {
        var mode by mutableStateOf(CourseCardMode.GRID)
        var overview by mutableStateOf(true)
        var styles by mutableStateOf(TimetableCardStyles.Default)
        compose.setContent {
            com.wind.ggbond.classtime.ui.theme.CourseScheduleTheme(darkTheme = false) {
                Surface {
                    androidx.compose.runtime.key(mode, overview) {
                        CourseCardStyleEditor(
                            mode = mode,
                            style = styles.forMode(mode),
                            onStyleChange = { next, _ -> styles = styles.withStyle(mode, next) },
                            onCommit = {},
                            previewContent = { m, s, modifier -> StyleSample(m, s, modifier, overview) },
                            overview = overview,
                        )
                    }
                }
            }
        }
        val list = compose.onNodeWithTag("card-style-settings-list")
        // 总览模式：滚动专属项置灰锁定，点击准确说明当前为总览模式
        compose.onNodeWithTag("locked-setting-自动适配高度").assertIsDisplayed()
        compose.onNodeWithTag("locked-setting-格子高度").performClick()
        compose.onNodeWithText("当前处于总览模式，无法调整「格子高度」，如需调整请切换到滚动模式").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(TimetableCardStyles.Default, styles)
            mode = CourseCardMode.GRID_SCROLL
            overview = false
        }
        // 滚动模式：开启自动适配高度时锁定格子高度；关闭后解锁；开启时间轴时锁定自动适配高度
        compose.onNodeWithText("滚动").assertIsDisplayed()
        compose.onNodeWithTag("locked-setting-格子高度").performClick()
        compose.onNodeWithText("当前已开启自动适配高度，无法调整「格子高度」，如需调整请关闭自动适配高度").assertIsDisplayed()
        compose.onNodeWithContentDescription("自动适配高度").performClick()
        compose.onNodeWithTag("style-格子高度").assertIsDisplayed()
        compose.onNodeWithContentDescription("24 小时时间轴").performClick()
        compose.onNodeWithTag("locked-setting-自动适配高度").performClick()
        compose.onNodeWithText("当前已开启 24 小时时间轴，无法调整「自动适配高度」，如需调整请关闭 24 小时时间轴").assertIsDisplayed()
        compose.onNodeWithContentDescription("24 小时时间轴").performClick()
        compose.runOnIdle {
            assertEquals(70f, styles.scrollingGrid.cellDp)
            mode = CourseCardMode.FOCUS
            overview = true
        }
        // 课程聚焦（总览）：仅聚焦项可调，其余全部锁住且提示关闭课程聚焦而非误报未处于总览
        compose.onNodeWithText("课程聚焦 · 总览").assertIsDisplayed()
        compose.onNodeWithText("显示教室").assertIsDisplayed()
        compose.onNodeWithContentDescription("显示教室").performClick()
        save("focus-overview.png")
        list.performScrollToNode(hasTestTag("locked-setting-侧边栏宽度"))
        compose.onNodeWithTag("locked-setting-侧边栏宽度").performClick()
        compose.onNodeWithText("当前处于课程聚焦（总览）模式，无法调整「侧边栏宽度」，如需调整请关闭课程聚焦").assertIsDisplayed()
        save("focus-overview-notice.png")
        list.performScrollToNode(hasTestTag("locked-setting-格子高度"))
        compose.onNodeWithTag("locked-setting-格子高度").performClick()
        compose.onNodeWithText("当前处于课程聚焦（总览）模式，无法调整「格子高度」，如需调整请关闭课程聚焦并切换到滚动模式").assertIsDisplayed()
        list.performScrollToNode(hasTestTag("locked-setting-圆角"))
        compose.onNodeWithTag("locked-setting-圆角").assertIsDisplayed()
        // 课程聚焦（滚动）：已在滚动模式下，提示只需关闭课程聚焦
        compose.runOnIdle { overview = false }
        compose.onNodeWithText("课程聚焦 · 滚动").assertIsDisplayed()
        list.performScrollToNode(hasTestTag("locked-setting-格子高度"))
        compose.onNodeWithTag("locked-setting-格子高度").performClick()
        compose.onNodeWithText("当前处于课程聚焦（滚动）模式，无法调整「格子高度」，如需调整请关闭课程聚焦").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(TimetableCardStyles.Default.grid, styles.grid)
            assertEquals(70f, styles.scrollingGrid.cellDp)
            assertEquals(false, styles.focus.fieldStyles.getValue(com.wind.ggbond.classtime.data.model.CourseCardField.CLASSROOM).visible)
        }
    }

    private fun save(name: String) {
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "mode-review").apply { mkdirs() }
        File(dir, name).outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun 高度设置仅出现在列表且切换样式不会丢失原值() {
        var mode by mutableStateOf(CourseCardMode.GRID)
        var styles by mutableStateOf(TimetableCardStyles.Default.let {
            it.copy(scroll = it.scroll.copy(heightMode = CourseCardHeightMode.FIXED, heightDp = 216f))
        })
        compose.setContent {
            MaterialTheme {
                Surface {
                    CourseCardStyleEditor(
                        mode = mode, style = styles.forMode(mode),
                        onStyleChange = { style, _ -> styles = styles.withStyle(mode, style) }, onCommit = {},
                        previewContent = { previewMode, previewStyle, previewModifier ->
                            TestTimetablePreview(previewMode, previewStyle, previewModifier)
                        },
                    )
                }
            }
        }
        compose.onNodeWithText("总览").assertIsDisplayed()
        compose.onNodeWithText("列表／今日").assertDoesNotExist()
        val list = compose.onNodeWithTag("card-style-settings-list")
        list.performScrollToNode(hasTestTag("card-style-corner-radius"))
        compose.onNodeWithTag("card-height-mode-fixed").assertDoesNotExist()
        compose.onNodeWithTag("card-style-height").assertDoesNotExist()
        compose.onNodeWithTag("card-style-mode-scroll").assertDoesNotExist()
        compose.runOnIdle { mode = CourseCardMode.SCROLL }
        list.performScrollToNode(hasTestTag("card-style-height"))
        compose.onNodeWithTag("card-style-height").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(CourseCardHeightMode.FIXED, styles.scroll.heightMode)
            assertEquals(216f, styles.scroll.heightDp)
        }
        compose.onNodeWithTag("card-style-mode-grid").assertDoesNotExist()
        compose.runOnIdle { mode = CourseCardMode.GRID }
        list.performScrollToNode(hasTestTag("card-style-corner-radius"))
        compose.onNodeWithTag("card-style-height").assertDoesNotExist()
        compose.runOnIdle { assertEquals(216f, styles.scroll.heightDp) }
    }
}
