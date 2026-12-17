package com.wind.ggbond.classtime.ui.refinement

import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.datastore.preferences.core.*
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.MainActivity
import com.wind.ggbond.classtime.data.datastore.DataStoreManager
import com.wind.ggbond.classtime.data.datastore.DataStoreManager.SettingsKeys as Keys
import com.wind.ggbond.classtime.data.local.entity.*
import com.wind.ggbond.classtime.ui.theme.*
import com.wind.ggbond.classtime.widget.data.WidgetDatabaseProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.*

class DecemberRefinementTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun 新增返回原周次以及壁纸弹层和三个小部件入口() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val settings = DataStoreManager.getSettingsDataStore(context)
        val display = DataStoreManager.getClassTimeDataStore(context)
        val before = settings.data.first()
        val beforeDisplay = display.data.first()
        val db = WidgetDatabaseProvider.getDatabase(context)
        val previous = db.scheduleDao().getCurrentSchedule()
        val today = LocalDate.now()
        val monday = today.minusDays(today.dayOfWeek.value - 1L)
        val config = "december-ui-test"
        val id = db.scheduleDao().insertSchedule(Schedule(name = "界面验收", startDate = monday, endDate = monday.plusWeeks(20), classTimeConfigName = config))
        val image = File(context.filesDir, "december-wallpaper.png")
        val ownedSettings = setOf(Keys.DISCLAIMER_ACCEPTED_KEY.name, Keys.ONBOARDING_COMPLETED_KEY.name,
            Keys.THEME_MODE_KEY.name, Keys.MANUAL_DARK_THEME_KEY.name, Keys.USE_DYNAMIC_THEME_KEY.name,
            Keys.COMPACT_MODE_ENABLED_KEY.name, Keys.SHOW_WEEKEND_KEY.name, Keys.BACKGROUNDS_JSON_KEY.name, "active_background_id")
        try {
            settings.edit {
                it[Keys.DISCLAIMER_ACCEPTED_KEY] = true
                it[Keys.ONBOARDING_COMPLETED_KEY] = true
                it[Keys.THEME_MODE_KEY] = ThemeMode.MANUAL.name
                it[Keys.MANUAL_DARK_THEME_KEY] = false
                it[Keys.COMPACT_MODE_ENABLED_KEY] = false
                it[Keys.SHOW_WEEKEND_KEY] = true
                it[Keys.USE_DYNAMIC_THEME_KEY] = false
            }
            display.edit { it[intPreferencesKey("timetable_view_mode")] = 0 }
            db.classTimeDao().insertClassTimes((1..12).map { ClassTime(configName = config, sectionNumber = it,
                startTime = LocalTime.of(8, 0).plusMinutes((it - 1) * 50L), endTime = LocalTime.of(8, 40).plusMinutes((it - 1) * 50L)) })
            db.courseDao().insertCourse(Course(scheduleId = id, courseName = "嵌入式技术及应用", classroom = "电子产品开发综合实训室1",
                dayOfWeek = 1, startSection = 1, sectionCount = 2, weeks = (1..20).toList(), reminderEnabled = false))
            db.scheduleDao().switchCurrentSchedule(id)
            compose.runOnUiThread { androidx.lifecycle.ViewModelProvider(compose.activity)[com.wind.ggbond.classtime.ui.viewmodel.MainViewModel::class.java].markOnboardingComplete() }
            compose.activityRule.scenario.recreate()
            await("第 1 周")
            compose.onRoot().performTouchInput { swipeLeft() }
            await("第 2 周")
            compose.onNodeWithContentDescription("添加课程").assertDoesNotExist()
            val slots = compose.onAllNodes(hasContentDescription("周五，第7节，空闲", substring = true))
            val displayed = slots.fetchSemanticsNodes().indices.first { slots[it].isDisplayed() }
            slots[displayed].performClick()
            await("新增课程")
            compose.onNodeWithText("课程名称").performTextInput("新建验收课程")
            androidx.test.espresso.Espresso.closeSoftKeyboard()
            save("course-editor-light.png")
            compose.onNodeWithText("保存").performClick()
            // 立即返回不应等待 Snackbar 的完整显示时长。
            compose.waitUntil(2500) { compose.onAllNodesWithText("新增课程").fetchSemanticsNodes().isEmpty() }
            await("第 2 周")
            assertEquals(1, db.courseDao().getAllCoursesBySchedule(id).first().count { it.courseName == "新建验收课程" })
            compose.waitUntil(8000) { compose.onAllNodesWithText("课程添加成功").fetchSemanticsNodes().isEmpty() }

            val bitmap = Bitmap.createBitmap(400, 800, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bitmap)
            val paint = android.graphics.Paint().apply { shader = android.graphics.LinearGradient(0f, 0f, 400f, 800f,
                intArrayOf(0xFF387B93.toInt(), 0xFFD6BC93.toInt(), 0xFF47384E.toInt()), null, android.graphics.Shader.TileMode.CLAMP) }
            canvas.drawRect(0f, 0f, 400f, 800f, paint)
            image.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
            val themes = compose.activity.backgroundThemeManager
            val wallpaper = BackgroundScheme(id = "december-ui-wallpaper", uri = android.net.Uri.fromFile(image).toString(), lightScrimTransparency = .65f)
            settings.edit { it[Keys.BACKGROUNDS_JSON_KEY] = BackgroundScheme.toJsonArray(listOf(wallpaper)); it[stringPreferencesKey("active_background_id")] = wallpaper.id; it[Keys.USE_DYNAMIC_THEME_KEY] = true }
            save("wallpaper-controls-light.png")
            compose.onNodeWithContentDescription("选择周次").performClick()
            await("选择周次")
            save("week-picker-light.png")
            // 使用弹层实际提供的关闭操作；Android Back 回退行为由课表交互测试单独验收。
            compose.onNodeWithText("取消").performClick()
            compose.onNodeWithText("选择周次").assertDoesNotExist()
            compose.onNodeWithContentDescription("课表视图").performClick()
            save("view-menu-light.png")
            compose.onNodeWithText("周课表").performClick()
            compose.onNodeWithContentDescription("课表视图").assert(
                androidx.compose.ui.test.SemanticsMatcher.expectValue(
                    androidx.compose.ui.semantics.SemanticsProperties.StateDescription, "已收起"
                )
            )
            compose.onNodeWithText("选择周次").assertDoesNotExist()
            compose.waitForIdle()
            compose.onNode(hasContentDescription("编辑课表") and hasClickAction()).assertIsDisplayed().performClick()
            compose.waitForIdle()
            save("schedule-editor-after-click.png")
            await("学期总周数")
            save("schedule-editor-light.png")
            val label = compose.onNodeWithText("学期总周数").fetchSemanticsNode().boundsInRoot
            val increment = compose.onNodeWithContentDescription("增加一周").fetchSemanticsNode().boundsInRoot
            assertTrue("周数步进按钮应与标签同行", kotlin.math.abs(label.center.y - increment.center.y) < 20)
            compose.onNodeWithText("取消").performClick()
            com.wind.ggbond.classtime.data.repository.AppearanceRepository(context).selectManualTheme(true)
            save("wallpaper-controls-dark.png")
            compose.onNodeWithText("工具").performClick()
            compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("日课表"))
            compose.onNodeWithText("日课表").assertIsDisplayed()
            compose.onNodeWithText("下节课").assertIsDisplayed()
            compose.onNodeWithText("周课表").assertIsDisplayed()
            compose.onNodeWithText("智能课表").assertDoesNotExist()
            compose.onNodeWithText("紧凑列表").assertDoesNotExist()
            save("widget-entries.png")
            themes.previewTransparency(wallpaper.id, false, .9f)
            themes.savePreview()
            assertEquals(.9f, themes.wallpapers.first().active!!.lightScrimTransparency)
        } finally {
            db.scheduleDao().getScheduleById(id)?.let { db.scheduleDao().deleteSchedule(it) }
            db.classTimeDao().deleteAllByConfig(config)
            previous?.let { db.scheduleDao().switchCurrentSchedule(it.id) }
            settings.edit { prefs ->
                prefs.asMap().keys.filter { it.name in ownedSettings }.forEach { prefs.remove(it) }
                before.asMap().filterKeys { it.name in ownedSettings }.forEach { (key, value) ->
                    @Suppress("UNCHECKED_CAST") prefs[key as Preferences.Key<Any>] = value
                }
            }
            display.edit { prefs ->
                val key = intPreferencesKey("timetable_view_mode")
                val old = beforeDisplay[key]
                if (old == null) prefs.remove(key) else prefs[key] = old
            }
            image.delete()
        }
    }

    private fun await(text: String) {
        try { compose.waitUntil(10000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() } }
        catch (e: Throwable) {
            save("app-flow-failure.png")
            val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "refinement-review")
            val semantics = compose.onAllNodes(isRoot()).fetchSemanticsNodes().indices.joinToString("\n") {
                compose.onAllNodes(isRoot())[it].printToString()
            }
            File(dir, "app-flow-semantics.txt").writeText(semantics)
            semantics.chunked(3000).forEachIndexed { index, chunk -> android.util.Log.e("DecemberRefinement", "$index:$chunk") }
            throw e
        }
    }
    private fun save(name: String) {
        compose.waitForIdle()
        Thread.sleep(350)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val dir = File(instrumentation.targetContext.filesDir, "refinement-review").apply { mkdirs() }
        File(dir, name).outputStream().use { instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
