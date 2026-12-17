package com.wind.ggbond.classtime.ui.navigation

import android.Manifest
import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.MainActivity
import com.wind.ggbond.classtime.ui.screen.main.components.EmptyScheduleGuide
import com.wind.ggbond.classtime.ui.screen.scheduleimport.BatchCourseCreateScreen
import com.wind.ggbond.classtime.ui.screen.scheduleimport.ShiguangImportScreen
import com.wind.ggbond.classtime.ui.theme.CourseScheduleTheme
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalTestApi::class)
class ImportEntryNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private lateinit var nav: NavHostController
    private val dark = mutableStateOf(false)
    private val viewport = mutableStateOf(DpSize(375.dp, 720.dp))
    private val fontScale = mutableStateOf(1f)
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val sample = """{"schedule":{"name":"导入路径回归"},"courses":[{"name":"导航验证课程","weeks":[1,2],"slot":{"day":1,"startSection":1,"endSection":2}}]}"""

    private fun showGraph(start: String = BottomNavItem.Tools.route) {
        compose.runOnUiThread {
            compose.activity.setContent {
                DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(viewport.value)) {
                    DeviceConfigurationOverride(DeviceConfigurationOverride.FontScale(fontScale.value)) {
                        CourseScheduleTheme(darkTheme = dark.value) {
                            nav = rememberNavController()
                            SharedTransitionLayout {
                                NavGraph(nav, this, startDestination = start)
                            }
                        }
                    }
                }
            }
        }
    }

    @Test fun 工具JSON入口直达专页且返回工具页() {
        showGraph()
        compose.onNodeWithText("JSON / AI 导入").performClick()
        assertDestination(Screen.JsonImport.route, BottomNavItem.Tools.route)
        assertJsonPage()
        save("json-import-light.png")
        compose.onNodeWithContentDescription("返回").performClick()
        assertDestination(BottomNavItem.Tools.route)
        compose.onNodeWithText("面对面扫一扫").assertIsDisplayed()
    }

    @Test fun AI结果先预览取消保留输入且不触发其他入口() {
        showGraph(Screen.JsonImport.route)
        compose.onNodeWithText("粘贴 AI 解析结果").performClick()
        compose.onNodeWithText("预览").assertIsNotEnabled()
        compose.onNodeWithText("复制提示词到剪贴板").performClick()
        compose.onNodeWithText("JSON 结果").performTextInput(sample)
        compose.onNodeWithText("预览").performClick()
        waitForText("导入路径回归")
        compose.onNodeWithText("导航验证课程").assertIsDisplayed()
        compose.onNodeWithText("1 条课程").assertIsDisplayed()
        compose.onNodeWithText("导入").assertIsEnabled()
        save("ai-import-preview.png")
        compose.onNodeWithText("取消").performClick()
        assertJsonPage()
        compose.onNodeWithText("粘贴 AI 解析结果").performClick()
        compose.onNodeWithText("JSON 结果").assertTextContains(sample)
        compose.onNodeWithText("取消").performClick()
        assertDestination(Screen.JsonImport.route)
    }

    @Test fun 无效AI结果显示校验错误并可以修正重试() {
        showGraph(Screen.JsonImport.route)
        compose.onNodeWithText("粘贴 AI 解析结果").performClick()
        compose.onNodeWithText("JSON 结果").performTextInput("{\"courses\":[]}")
        compose.onNodeWithText("预览").performClick()
        waitForText("课程列表需包含 1 至 4000 条课程")
        compose.onNodeWithText("导入").assertDoesNotExist()
        compose.onNodeWithText("粘贴 AI 解析结果").performClick()
        compose.onNodeWithText("JSON 结果").performTextReplacement(sample)
        compose.onNodeWithText("预览").performClick()
        waitForText("导入路径回归")
        compose.onNodeWithText("取消").performClick()
        assertJsonPage()
    }

    @Test fun JSON文件选择取消和返回文件均停留专页() {
        showGraph(Screen.JsonImport.route)
        val response = AtomicReference(Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null))
        val requests = CopyOnWriteArrayList<Intent>()
        val monitor = object : Instrumentation.ActivityMonitor() {
            override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? {
                if (intent.action != Intent.ACTION_OPEN_DOCUMENT) return null
                requests += intent
                return response.get()
            }
        }
        instrumentation.addMonitor(monitor)
        val context = instrumentation.targetContext
        val file = File(context.cacheDir, "import-entry-test.json")
        try {
            compose.onNodeWithText("JSON 文件").performClick()
            compose.waitForIdle()
            assertEquals(1, requests.size)
            assertEquals("*/*", requests.single().type)
            assertTrue(requests.single().hasCategory(Intent.CATEGORY_OPENABLE))
            assertArrayEquals(arrayOf("application/json", "text/*", "application/octet-stream"),
                requests.single().getStringArrayExtra(Intent.EXTRA_MIME_TYPES))
            assertJsonPage()
            file.writeText(sample)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            response.set(Instrumentation.ActivityResult(Activity.RESULT_OK, Intent().setData(uri)))
            compose.onNodeWithText("JSON 文件").performClick()
            waitForText("导入路径回归")
            compose.onNodeWithText("导航验证课程").assertIsDisplayed()
            compose.onNodeWithText("取消").performClick()
            assertDestination(Screen.JsonImport.route)
            assertJsonPage()
        } finally {
            instrumentation.removeMonitor(monitor)
            file.delete()
        }
    }

    @Test fun 工具教务批量及面对面入口分别进入自身流程() {
        instrumentation.uiAutomation.grantRuntimePermission(instrumentation.targetContext.packageName, Manifest.permission.CAMERA)
        showGraph()
        val entries = listOf(
            "教务导入" to Screen.SchoolSelection,
            "批量添加" to Screen.BatchCourseCreate,
            "面对面互传" to Screen.ScheduleQr,
            "面对面扫一扫" to Screen.ScheduleQrScan,
        )
        entries.forEach { (label, screen) ->
            compose.onNodeWithText(label).performClick()
            assertDestination(screen.route, BottomNavItem.Tools.route)
            compose.onNodeWithText("JSON 文件").assertDoesNotExist()
            compose.onNodeWithText("粘贴 AI 解析结果").assertDoesNotExist()
            if (screen == Screen.SchoolSelection) compose.onNodeWithText("搜索学校").assertIsDisplayed()
            if (screen == Screen.ScheduleQrScan) compose.onNodeWithText("面对面扫一扫").assertIsDisplayed()
            if (screen == Screen.ScheduleQr) {
                compose.onNodeWithText("面对面互传").assertIsDisplayed()
                compose.onNodeWithText("扫一扫").performClick()
                assertDestination(Screen.ScheduleQrScan.route, Screen.ScheduleQr.route)
                compose.onNodeWithContentDescription("返回").performClick()
                assertDestination(Screen.ScheduleQr.route, BottomNavItem.Tools.route)
            }
            compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
            assertDestination(BottomNavItem.Tools.route)
        }
    }

    @Test fun 通用导入保留各方式且JSON专页返回原菜单() {
        instrumentation.uiAutomation.grantRuntimePermission(instrumentation.targetContext.packageName, Manifest.permission.CAMERA)
        showGraph(Screen.ImportSchedule.route)
        listOf("教务导入", "批量添加课程", "面对面扫一扫").forEach {
            compose.onNodeWithText(it).assertIsDisplayed()
        }
        compose.onNodeWithText("JSON / AI 导入").performClick()
        assertDestination(Screen.JsonImport.route, Screen.ImportSchedule.route)
        assertJsonPage()
        compose.onNodeWithContentDescription("返回").performClick()
        assertDestination(Screen.ImportSchedule.route)
        listOf(
            "教务导入" to Screen.SchoolSelection,
            "批量添加课程" to Screen.BatchCourseCreate,
            "面对面扫一扫" to Screen.ScheduleQrScan,
        ).forEach { (label, screen) ->
            compose.onNodeWithText(label).performClick()
            assertDestination(screen.route, Screen.ImportSchedule.route)
            compose.onNodeWithText("JSON 文件").assertDoesNotExist()
            compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
            assertDestination(Screen.ImportSchedule.route)
        }
    }

    @Test fun 空课表教务按钮直接选择学校且手动按钮直达批量添加() {
        compose.runOnUiThread {
            compose.activity.setContent {
                CourseScheduleTheme {
                    nav = rememberNavController()
                    NavHost(nav, startDestination = "empty-import-test") {
                        composable("empty-import-test") { EmptyScheduleGuide(nav) }
                        composable(Screen.SchoolSelection.route) { ShiguangImportScreen(nav) }
                        composable(Screen.BatchCourseCreate.route) { BatchCourseCreateScreen(nav) }
                    }
                }
            }
        }
        compose.onNodeWithText("从教务系统导入").performClick()
        assertDestination(Screen.SchoolSelection.route, "empty-import-test")
        compose.onNodeWithText("搜索学校").assertIsDisplayed()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithText("手动创建课表").performClick()
        assertDestination(Screen.BatchCourseCreate.route, "empty-import-test")
    }

    @Test fun 专页与AI输入在深色横屏及大字体下仍可操作() {
        showGraph(Screen.JsonImport.route)
        compose.runOnIdle { dark.value = true }
        assertJsonPage()
        save("json-import-dark.png")
        compose.runOnIdle { viewport.value = DpSize(720.dp, 320.dp) }
        assertJsonPage()
        compose.onNodeWithText("粘贴 AI 解析结果").performClick()
        compose.onNodeWithText("JSON 结果").performScrollTo().performTextInput(sample)
        compose.onNodeWithText("取消").performClick()
        compose.runOnIdle { viewport.value = DpSize(375.dp, 720.dp); fontScale.value = 2f }
        compose.onNodeWithText("粘贴 AI 解析结果").performScrollTo().performClick()
        compose.onNodeWithText("JSON 结果").performScrollTo().assertTextContains(sample)
        compose.onNodeWithText("取消").assertIsDisplayed().performClick()
        compose.onNodeWithText("JSON 文件").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        save("json-import-large-text.png")
    }

    private fun assertJsonPage() {
        compose.onNodeWithText("JSON / AI 导入").assertIsDisplayed()
        compose.onNodeWithText("JSON 文件").assertIsDisplayed()
        compose.onNodeWithText("粘贴 AI 解析结果").assertIsDisplayed()
        listOf("导入课表", "教务系统", "教务导入", "批量添加课程", "面对面扫一扫", "扫一扫").forEach {
            compose.onNodeWithText(it).assertDoesNotExist()
        }
    }

    private fun assertDestination(route: String, previous: String? = null) {
        compose.runOnIdle {
            assertEquals(route, nav.currentDestination?.route)
            if (previous != null) assertEquals(previous, nav.previousBackStackEntry?.destination?.route)
        }
    }

    private fun waitForText(text: String) {
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text).assertIsDisplayed()
    }

    private fun save(name: String) {
        compose.waitForIdle()
        val directory = File(instrumentation.targetContext.filesDir, "import-entry-review").apply { mkdirs() }
        File(directory, name).outputStream().use {
            instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
