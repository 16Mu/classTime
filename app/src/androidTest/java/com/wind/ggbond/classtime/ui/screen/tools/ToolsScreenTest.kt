package com.wind.ggbond.classtime.ui.screen.tools

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.ui.navigation.Screen
import com.wind.ggbond.classtime.ui.theme.LocalWallpaperEnabled
import com.wind.ggbond.classtime.ui.theme.SeedTheme
import com.wind.ggbond.classtime.widget.WidgetPinHelper.WidgetType
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class ToolsScreenTest {
    @get:Rule val compose = createComposeRule()
    private var dark by mutableStateOf(false)
    private var wallpaper by mutableStateOf(false)
    private var viewport by mutableStateOf(DpSize(360.dp, 720.dp))
    private var fontScale by mutableStateOf(1f)
    private val actions = mutableListOf<String>()
    private val palette = SeedTheme(0xFF228FC0.toInt())
    private val backdrop = Color(0xFF263D3C)

    private fun showTools() {
        compose.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(viewport)) {
                DeviceConfigurationOverride(DeviceConfigurationOverride.FontScale(fontScale)) {
                    MaterialTheme(colorScheme = if (dark) palette.dark else palette.light) {
                        CompositionLocalProvider(LocalWallpaperEnabled provides wallpaper) {
                            Box(Modifier.fillMaxSize().background(if (wallpaper) backdrop else MaterialTheme.colorScheme.background)) {
                                ToolsContent(
                                    onOpen = { actions += it.route },
                                    onExport = { actions += it.name },
                                    onShare = { actions += "分享" },
                                    onPinWidget = { actions += it.name },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    @Test fun 所有入口和小组件类型保持对应() {
        showTools()
        val expected = listOf(
            "教务导入" to Screen.SchoolSelection.route,
            "批量添加" to Screen.BatchCourseCreate.route,
            "JSON / AI 导入" to Screen.JsonImport.route,
            "面对面扫一扫" to Screen.ScheduleQrScan.route,
            "分享课表" to "分享",
            "面对面互传" to Screen.ScheduleQr.route,
            "ICS 导出" to "ICS",
            "JSON 导出" to "JSON",
            "所有课程" to Screen.CourseInfoList.route,
            "调课记录" to Screen.AdjustmentManagement.route,
            "周课表" to WidgetType.WEEK_GRID.name,
            "日课表" to WidgetType.TODAY_COURSE.name,
            "下节课" to WidgetType.NEXT_CLASS.name,
        )
        expected.forEach { (title, _) ->
            compose.onNodeWithTag("tools-list").performScrollToNode(hasText(title))
            compose.onNodeWithText(title).assertIsDisplayed().performClick()
        }
        assertEquals(expected.map { it.second }, actions)
        save("tools-widgets.png")
    }

    @Test fun 双列入口完整且窄屏和大字体自动改为单列() {
        showTools()
        fun bounds(title: String) = compose.onNodeWithText(title).fetchSemanticsNode().boundsInRoot
        fun assertColumns() {
            val imports = bounds("导入")
            val exports = bounds("导出")
            assertEquals("两列标题应顶端对齐", imports.top, exports.top, 1f)
            assertTrue("导出应位于导入右侧", exports.left > imports.right)
        }
        fun assertStacked() {
            compose.onNodeWithTag("tools-list").performScrollToIndex(0)
            assertEquals("单列标题应左对齐", bounds("导入").left, bounds("导出").left, 1f)
            assertTrue("导出应排在导入之后", bounds("导出").top > bounds("面对面扫一扫").bottom)
        }
        assertColumns()
        listOf("教务导入", "批量添加", "JSON / AI 导入", "面对面扫一扫",
            "分享课表", "面对面互传", "ICS 导出", "JSON 导出").forEach {
            compose.onNodeWithText(it).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        }
        compose.onNodeWithText("导出课表").assertDoesNotExist()
        compose.runOnIdle { viewport = DpSize(320.dp, 720.dp) }
        assertStacked()
        save("tools-narrow.png")
        compose.runOnIdle { viewport = DpSize(360.dp, 720.dp); fontScale = 2f }
        assertStacked()
        compose.onNodeWithText("JSON / AI 导入").assertIsDisplayed()
        compose.onNodeWithTag("tools-list").performScrollToNode(hasText("JSON 导出"))
        compose.onNodeWithText("JSON 导出").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        save("tools-large-text.png")
        compose.runOnIdle { viewport = DpSize(720.dp, 320.dp); fontScale = 1f }
        compose.onNodeWithTag("tools-list").performScrollToIndex(0)
        assertColumns()
        compose.onNodeWithText("JSON 导出").assertIsDisplayed()
        save("tools-landscape.png")
    }

    @Test fun 列表使用主题颜色且壁纸下透明() {
        showTools()
        compose.onNodeWithText("教务导入").assertIsDisplayed()
        val light = save("tools-light.png")
        assertEquals(palette.light.background.toArgb(), light.getPixel(1, light.height / 2))
        compose.runOnIdle { dark = true }
        val night = save("tools-dark.png")
        assertEquals(palette.dark.background.toArgb(), night.getPixel(1, night.height / 2))
        assertFalse("深浅主题应更新整页色彩", light.sameAs(night))
        compose.runOnIdle { wallpaper = true }
        val immersive = save("tools-wallpaper.png")
        assertEquals(backdrop.toArgb(), immersive.getPixel(1, immersive.height / 2))
        // 行背景也应透出壁纸，而非残留卡片底板。
        val bounds = compose.onNodeWithText("教务导入").fetchSemanticsNode().boundsInRoot
        assertEquals(backdrop.toArgb(), immersive.getPixel((bounds.right - 2).toInt(), bounds.center.y.toInt()))
    }

    private fun save(name: String): Bitmap {
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        val directory = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "tools-review").apply { mkdirs() }
        File(directory, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bitmap
    }
}
