package com.wind.ggbond.classtime.ui.refinement

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.datastore.preferences.core.*
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.MainActivity
import com.wind.ggbond.classtime.data.datastore.DataStoreManager
import com.wind.ggbond.classtime.data.datastore.DataStoreManager.SettingsKeys as Keys
import com.wind.ggbond.classtime.data.local.entity.*
import com.wind.ggbond.classtime.data.repository.AppearanceRepository
import com.wind.ggbond.classtime.ui.theme.ThemeMode
import com.wind.ggbond.classtime.widget.data.WidgetDatabaseProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.*
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

class TimetableRefinementFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun 视图菜单聚焦切周配色保存和设置页面完整流程() = runBlocking<Unit> {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = DataStoreManager.getSettingsDataStore(context)
        val timeStore = DataStoreManager.getClassTimeDataStore(context)
        val before = store.data.first()
        val modeKey = intPreferencesKey("timetable_view_mode")
        val previousMode = timeStore.data.first()[modeKey]
        val database = WidgetDatabaseProvider.getDatabase(context)
        val previousSchedule = database.scheduleDao().getCurrentSchedule()
        val config = "ui-refinement-review"
        var id = 0L
        try {
            store.edit {
                it[Keys.DISCLAIMER_ACCEPTED_KEY] = true
                it[Keys.ONBOARDING_COMPLETED_KEY] = true
                it[Keys.THEME_MODE_KEY] = ThemeMode.MANUAL.name
                it[Keys.MANUAL_DARK_THEME_KEY] = false
                it[Keys.USE_DYNAMIC_THEME_KEY] = false
                it[Keys.COMPACT_MODE_ENABLED_KEY] = false
                it[Keys.SHOW_WEEKEND_KEY] = true
            }
            timeStore.edit { it[modeKey] = 0 }
            val monday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            id = database.scheduleDao().insertSchedule(Schedule(name = "2026–2027 学年第一学期", startDate = monday, endDate = monday.plusWeeks(20), classTimeConfigName = config))
            val starts = listOf("08:30", "09:20", "10:20", "11:10", "13:00", "13:50", "14:40", "15:30", "16:20", "17:10", "19:00", "19:50")
            database.classTimeDao().insertClassTimes(starts.mapIndexed { index, text -> ClassTime(sectionNumber = index + 1, startTime = LocalTime.parse(text), endTime = LocalTime.parse(text).plusMinutes(40), configName = config) })
            val base = Course(courseName = "嵌入式技术及应用", classroom = "电子产品开发综合实训室1", teacher = "徐老师", dayOfWeek = 1, startSection = 1, sectionCount = 2, weeks = (1..20).toList(), scheduleId = id, color = "#DDB5EA", reminderEnabled = false)
            database.courseDao().insertCourses(listOf(base, base.copy(courseName = "EDA技术与应用", startSection = 7, sectionCount = 4, color = "#AECE8D"),
                base.copy(courseName = "PCB设计及应用", dayOfWeek = 2, startSection = 3, color = "#F2C473"),
                base.copy(courseName = "MATLAB应用", dayOfWeek = 2, startSection = 7, color = "#99CDCE"),
                base.copy(dayOfWeek = 3), base.copy(courseName = "自动识别技术", dayOfWeek = 4, sectionCount = 4, color = "#F3AAAA"),
                base.copy(courseName = "无线传输技术", dayOfWeek = 5, startSection = 3, color = "#A2C3ED")))
            database.scheduleDao().switchCurrentSchedule(id)
            compose.runOnUiThread { androidx.lifecycle.ViewModelProvider(compose.activity)[com.wind.ggbond.classtime.ui.viewmodel.MainViewModel::class.java].markOnboardingComplete() }
            compose.activityRule.scenario.recreate()
            awaitDescription("课表视图")
            compose.waitUntil(10000) { compose.onAllNodes(hasContentDescription("嵌入式技术及应用", substring = true)).fetchSemanticsNodes().isNotEmpty() }
            save("app-grid-light.png")
            compose.onNodeWithContentDescription("课表视图").performClick()
            save("app-view-menu.png")
            compose.onNodeWithText("课程聚焦").performClick()
            pressSystemBack()
            compose.waitUntil(5000) { compose.onAllNodesWithText("课程聚焦").fetchSemanticsNodes().isEmpty() }
            save("app-focus-light.png")
            save("course-card-focus-light.png", compose.onNodeWithContentDescription("EDA技术与应用", substring = true))
            repeat(3) {
                compose.onNodeWithContentDescription("课表视图").performClick()
                awaitText("课程聚焦")
                compose.onNodeWithText("课程聚焦").performClick()
                pressSystemBack()
                compose.waitUntil(5000) { compose.onAllNodesWithText("课程聚焦").fetchSemanticsNodes().isEmpty() }
            }
            compose.onRoot().performTouchInput { swipeLeft() }
            compose.onNodeWithText("第 2 周").assertIsDisplayed()
            compose.onRoot().performTouchInput { swipeRight() }
            compose.onNodeWithText("第 1 周").assertIsDisplayed()
            choose("列表")
            save("app-list-light.png")
            choose("今日课表")
            save("app-today-light.png")
            compose.activityRule.scenario.recreate()
            awaitDescription("课表视图")
            compose.onNodeWithText("今日课表").assertIsDisplayed()
            AppearanceRepository(context).selectManualTheme(true)
            save("app-today-dark.png")
            choose("周课表")
            save("app-grid-dark.png")
            compose.onNodeWithText("我的").performClick()
            compose.onNodeWithText("课表管理").performClick()
            awaitText("当前课表")
            save("app-management-dark.png")
            compose.onNodeWithText("编辑").performClick()
            compose.onNodeWithText("编辑课表").assertIsDisplayed()
            compose.onNodeWithText("取消").performClick()
            compose.onNodeWithText("删除").performClick()
            compose.onNodeWithText("取消").performClick()
            compose.onNodeWithContentDescription("返回").performClick()
            compose.onNodeWithText("上下课时间").performClick()
            awaitText("上午")
            compose.waitUntil(5000) { compose.onAllNodesWithText("10:20-11:00").fetchSemanticsNodes().isNotEmpty() }
            assertEquals("设置页面必须读取当前课表作息", starts, database.classTimeDao().getClassTimesByConfigSync(config).map { it.startTime.toString() })
            save("app-times-morning.png")
            assertTrue(compose.onAllNodesWithText("晚上").fetchSemanticsNodes().isEmpty())
            compose.onNodeWithText("下午").performClick()
            compose.onNodeWithText("第11节").performScrollTo().assertIsDisplayed()
            save("app-times-afternoon.png")
            compose.onNodeWithText("第11节").performClick()
            save("app-time-editor.png")
            pressSystemBack()
            compose.onNodeWithContentDescription("关闭").performClick()
            compose.onNodeWithText("课程颜色").performScrollTo().performClick()
            awaitText("手动选色")
            save("app-color-settings.png")
            compose.onNodeWithText("手动选色").performClick()
            awaitText("嵌入式技术及应用")
            save("app-color-courses.png")
            compose.onNodeWithText("嵌入式技术及应用").performClick()
            awaitText("颜色代码")
            save("app-color-picker-dark.png")
            compose.onNodeWithText("颜色代码").performTextReplacement("FFD666")
            androidx.test.espresso.Espresso.closeSoftKeyboard()
            compose.onNodeWithText("保存").performClick()
            compose.waitUntil(5000) { runBlocking { compose.activity.backgroundThemeManager.observeCourseTheme(id).first().manualColors[base.courseName] == "#FFD666" } }
            AppearanceRepository(context).selectManualTheme(false)
            save("app-color-picker-light.png")
            compose.onNodeWithContentDescription("返回").performClick()
            compose.onNodeWithContentDescription("返回").performClick()
            compose.onNodeWithContentDescription("返回").performClick()
            compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("关于时课"))
            compose.onNodeWithText("关于时课").performClick()
            awaitText("时课")
            compose.onNodeWithText("构建时间").assertIsDisplayed()
            compose.onNodeWithText("开源致谢").assertIsDisplayed()
            save("app-about-light.png")
            compose.onNodeWithText("开源致谢").performClick()
            compose.onNodeWithText("拾光课表适配仓库").assertIsDisplayed()
            save("app-acknowledgements.png")
            pressSystemBack()
            AppearanceRepository(context).selectManualTheme(true)
            save("app-about-dark.png")
        } catch (error: Throwable) {
            runCatching { save("failure.png") }
            throw error
        } finally {
            if (id != 0L) {
                compose.activity.backgroundThemeManager.setManualCourseColors(id, mapOf("嵌入式技术及应用" to null))
                database.scheduleDao().getScheduleById(id)?.let { database.scheduleDao().deleteSchedule(it) }
            }
            database.classTimeDao().deleteAllByConfig(config)
            previousSchedule?.let { database.scheduleDao().switchCurrentSchedule(it.id) }
            val owned = setOf(Keys.DISCLAIMER_ACCEPTED_KEY.name, Keys.ONBOARDING_COMPLETED_KEY.name,
                Keys.THEME_MODE_KEY.name, Keys.MANUAL_DARK_THEME_KEY.name, Keys.USE_DYNAMIC_THEME_KEY.name,
                Keys.COMPACT_MODE_ENABLED_KEY.name, Keys.SHOW_WEEKEND_KEY.name)
            store.edit { prefs ->
                prefs.asMap().keys.filter { it.name in owned }.forEach { prefs.remove(it) }
                before.asMap().filterKeys { it.name in owned }.forEach { (key, value) ->
                    @Suppress("UNCHECKED_CAST")
                    prefs[key as Preferences.Key<Any>] = value
                }
            }
            timeStore.edit { if (previousMode == null) it.remove(modeKey) else it[modeKey] = previousMode }
        }
    }
    private fun choose(label: String) {
        compose.onNodeWithContentDescription("课表视图").performClick()
        compose.onNodeWithText(label).performClick()
    }
    private fun awaitText(text: String) = compose.waitUntil(10000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    private fun awaitDescription(text: String) = compose.waitUntil(10000) { compose.onAllNodesWithContentDescription(text).fetchSemanticsNodes().isNotEmpty() }
    private fun pressSystemBack() {
        compose.waitForIdle()
        // 经系统输入通道发送返回键，覆盖弹窗窗口的实际返回行为。
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.filesDir, "ui-refinement").apply { mkdirs() }
        File(directory, "menu-window-before-back.txt").writeText(
            android.os.ParcelFileDescriptor.AutoCloseInputStream(
                automation.executeShellCommand("dumpsys window displays")
            ).bufferedReader().use { it.readText() }
        )
        android.os.ParcelFileDescriptor.AutoCloseInputStream(
            automation.executeShellCommand("input keyevent KEYCODE_BACK")
        ).use { it.readBytes() }
        compose.waitForIdle()
    }
    private fun save(name: String, node: SemanticsNodeInteraction? = null) {
        compose.waitForIdle()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.filesDir, "ui-refinement").apply { mkdirs() }
        File(directory, name).outputStream().use {
            val image = node?.captureToImage()?.asAndroidBitmap()
                ?: InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            image.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
