package com.wind.ggbond.classtime.ui.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.datastore.preferences.core.edit
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.MainActivity
import com.wind.ggbond.classtime.data.datastore.DataStoreManager
import com.wind.ggbond.classtime.data.datastore.DataStoreManager.SettingsKeys as Keys
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.ui.viewmodel.MainViewModel
import com.wind.ggbond.classtime.util.WallpaperImageStore
import androidx.lifecycle.ViewModelProvider
import com.wind.ggbond.classtime.widget.data.WidgetDatabaseProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.time.DayOfWeek

class WallpaperAppFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun 壁纸切换与重建和全局范围及取色完整流程() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dataStore = DataStoreManager.getSettingsDataStore(context)
        val before = dataStore.data.first()
        val themes = compose.activity.backgroundThemeManager
        val database = WidgetDatabaseProvider.getDatabase(context)
        val previousSchedule = database.scheduleDao().getCurrentSchedule()
        val images = WallpaperImageStore(context)
        val files = mutableListOf<String>()
        var scheduleId = 0L
        try {
            dataStore.edit {
                it[Keys.DISCLAIMER_ACCEPTED_KEY] = true
                it[Keys.ONBOARDING_COMPLETED_KEY] = true
                it[DataStoreManager.SettingsKeys.COMPACT_MODE_ENABLED_KEY] = false
                it[DataStoreManager.SettingsKeys.SHOW_WEEKEND_KEY] = true
            }
            compose.runOnUiThread {
                ViewModelProvider(compose.activity)[MainViewModel::class.java].markOnboardingComplete()
            }
            compose.activityRule.scenario.recreate()
            compose.waitUntil(10_000) {
                compose.onAllNodesWithText("课表").fetchSemanticsNodes().isNotEmpty()
            }
            val monday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            scheduleId = database.scheduleDao().insertSchedule(Schedule(name = "壁纸验收课表", startDate = monday, endDate = monday.plusWeeks(20)))
            database.courseDao().insertCourses(listOf(
                Course(courseName = "嵌入式技术及应用", teacher = "徐老师", classroom = "电子产品开发综合实训室", dayOfWeek = 1, startSection = 1, sectionCount = 2, weeks = (1..20).toList(), scheduleId = scheduleId, reminderEnabled = false),
                Course(courseName = "PCB设计及应用", teacher = "郑老师", classroom = "电子实训室", dayOfWeek = 2, startSection = 3, sectionCount = 2, weeks = (1..20).toList(), scheduleId = scheduleId, reminderEnabled = false),
                Course(courseName = "无线传输技术", teacher = "陈老师", classroom = "综合实训室", dayOfWeek = 7, startSection = 7, sectionCount = 4, weeks = (1..20).toList(), scheduleId = scheduleId, reminderEnabled = false)
            ))
            database.scheduleDao().switchCurrentSchedule(scheduleId)
            val source = File(context.cacheDir, "wallpaper-review-source.png")
            val bitmap = Bitmap.createBitmap(600, 1000, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val paint = Paint().apply { shader = LinearGradient(0f, 0f, 600f, 1000f, intArrayOf(0xFFFFFFFF.toInt(), 0xFFF2A45D.toInt(), 0xFF27B8AD.toInt(), 0xFF182853.toInt()), null, Shader.TileMode.CLAMP) }
            canvas.drawRect(0f, 0f, 600f, 1000f, paint)
            paint.shader = null
            paint.color = 0x88FFFFFF.toInt()
            repeat(15) { canvas.drawCircle((it * 137 % 600).toFloat(), (it * 211 % 1000).toFloat(), 48f, paint) }
            source.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
            val firstUri = images.save(Uri.fromFile(source)).toString().also(files::add)
            val secondUri = images.save(Uri.fromFile(source)).toString().also(files::add)
            source.delete()
            val warm = BackgroundScheme(name = "暖色壁纸", uri = firstUri, seedColor = 0xFFE58D39.toInt())
            val cool = BackgroundScheme(name = "青色壁纸", uri = secondUri, seedColor = 0xFF228FC0.toInt())
            assertTrue(themes.addWallpaper(warm))
            assertTrue(themes.addWallpaper(cool))
            val rows = database.courseDao().getAllCoursesBySchedule(scheduleId).first()
            fun expectedCardColor(seed: Int): Int = android.graphics.Color.parseColor(
                WallpaperCoursePalette.colors(rows, WallpaperCourseTheme(seed, emptyMap(), true)).getValue("嵌入式技术及应用"))
            themes.selectWallpaper(warm.id)
            awaitCourse()
            awaitCardColor(expectedCardColor(warm.seedColor))
            save("app-global-warm.png")
            themes.selectWallpaper(cool.id)
            assertNotEquals(expectedCardColor(warm.seedColor), expectedCardColor(cool.seedColor))
            awaitCardColor(expectedCardColor(cool.seedColor))
            save("app-global-cool.png")
            compose.activityRule.scenario.recreate()
            awaitCourse()
            assertEquals(cool.id, themes.wallpapers.first().active?.id)
            awaitCardColor(expectedCardColor(cool.seedColor))
            save("app-recreated.png")
            compose.onNodeWithText("我的").performClick()
            compose.onNodeWithText("背景与主题").assertIsDisplayed()
            save("app-profile.png")
            compose.onNodeWithText("背景与主题").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithTag("bg-tab-wallpaper").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("bg-tab-wallpaper").performClick()
            compose.onNodeWithTag("appearance-settings").performScrollToNode(hasText("整个应用"))
            compose.onNodeWithText("整个应用").assertIsDisplayed()
            save("app-background-settings.png")
            compose.onNodeWithTag("appearance-settings").performScrollToNode(hasContentDescription("从壁纸重新取色"))
            compose.onNodeWithContentDescription("从壁纸重新取色").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("自动取色").fetchSemanticsNodes().isNotEmpty() }
            save("app-color-picker-auto.png")
            val hex = hasText("#", substring = true)
            val initial = compose.onNode(hex).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Text].first().text
            compose.onNodeWithTag("theme-palette-preview").assertExists()
            val beforePreview = compose.onNodeWithTag("theme-palette-preview").captureToImage().asAndroidBitmap()
            compose.onNodeWithContentDescription("吸色笔，点按或拖动选取主题色").performTouchInput {
                swipe(androidx.compose.ui.geometry.Offset(width * .1f, height * .1f), androidx.compose.ui.geometry.Offset(width * .8f, height * .85f), 400)
            }
            val picked = compose.onNode(hex).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Text].first().text
            assertNotEquals(initial, picked)
            assertFalse("拖动吸管应立即更新整套配色预览", beforePreview.sameAs(
                compose.onNodeWithTag("theme-palette-preview").captureToImage().asAndroidBitmap()))
            assertEquals("应用前不应改动当前主题", cool.seedColor, themes.wallpapers.first().active!!.seedColor)
            save("app-color-picker-drag.png")
            compose.onNodeWithText("自动取色").performClick()
            compose.onNodeWithText(initial).assertExists()
            compose.onNodeWithText("应用", useUnmergedTree = true).performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("自动取色").fetchSemanticsNodes().isEmpty() }
            assertEquals(android.graphics.Color.parseColor(initial), themes.wallpapers.first().active!!.seedColor)
            compose.onNodeWithText("应用范围").performScrollTo().performClick()
            compose.onNodeWithText("仅课表").performClick()
            compose.waitUntil(5000) { runBlocking { themes.wallpapers.first().active!!.timetableOnly } }
            save("app-timetable-only-settings.png")
            compose.onNodeWithContentDescription("返回").performClick()
            save("app-timetable-only-profile.png")
            compose.onNodeWithText("课表").performClick()
            awaitCourse()
            save("app-timetable-only-grid.png")
            themes.updateWallpaper(cool.id) { it.copy(timetableOnly = false) }
            compose.onNodeWithText("工具").performClick()
            save("app-tools.png")
            compose.onNodeWithText("我的").performClick()
            compose.onNodeWithText("课表设置").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithTag("display-mode-overview").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("课程聚焦").performScrollTo().assertIsDisplayed()
            compose.onNodeWithTag("display-mode-overview").assertIsDisplayed()
            compose.onNodeWithTag("display-mode-scroll").assertIsDisplayed()
            save("app-timetable-settings.png")
            compose.onNodeWithContentDescription("返回").performClick()
            compose.onNodeWithText("课程颜色").performScrollTo().assertIsDisplayed().performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("主题色调").fetchSemanticsNodes().isNotEmpty() }
            compose.waitUntil(5000) { compose.onAllNodesWithText("当前配色").fetchSemanticsNodes().isNotEmpty() }
            save("app-course-color-menu.png")
            compose.onNodeWithText("手动选色").performClick()
            compose.onNodeWithText("手动选色").assertIsDisplayed()
            compose.onNodeWithContentDescription("返回").performClick()
            compose.onNodeWithText("随机生成").performClick()
            compose.waitUntil(5000) { compose.onAllNodes(hasText("随机换色") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("应用课程配色").assertIsNotEnabled()
            compose.onNodeWithText("随机换色").performClick()
            compose.onNodeWithText("嵌入式技术及应用").assertIsDisplayed()
            save("app-random-course-palette.png")
            compose.onNodeWithText("应用课程配色").assertIsEnabled().performClick()
            compose.waitUntil(5000) { runBlocking {
                themes.observeCourseTheme(scheduleId).first().manualColors.keys == rows.map { it.courseName }.toSet()
            } }
            compose.onNodeWithContentDescription("返回").performClick()
            compose.onNodeWithText("主题色调").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("极光紫").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("极光紫").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("嵌入式技术及应用").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("嵌入式技术及应用").performScrollTo().assertIsDisplayed()
            save("app-course-palette.png")
            val expected = WallpaperCoursePalette.colors(rows, WallpaperCourseTheme(0xFF8B5CF6.toInt(), emptyMap(), true))
            compose.onNodeWithText("应用课程配色").performClick()
            compose.waitUntil(5000) { runBlocking { themes.observeCourseTheme(scheduleId).first().manualColors == expected } }
            compose.onNodeWithText("自定义").performScrollTo().performClick()
            compose.onNodeWithText("颜色代码").performTextReplacement("00FF00")
            androidx.test.espresso.Espresso.closeSoftKeyboard()
            compose.onNodeWithContentDescription("选择色相").performScrollTo().performTouchInput {
                click(androidx.compose.ui.geometry.Offset(width * 2f / 3f, height * .5f))
            }
            compose.onNodeWithContentDescription("饱和度与明度").performScrollTo().performTouchInput {
                click(androidx.compose.ui.geometry.Offset(width * .5f, height * .5f))
            }
            val editedHex = compose.onNodeWithText("颜色代码").fetchSemanticsNode()
                .config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text
            val edited = android.graphics.Color.parseColor("#$editedHex")
            val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(edited, it) }
            assertEquals("饱和度调整必须沿用刚选的蓝色色相", 240f, hsv[0], 2f)
            assertEquals(.5f, hsv[1], .02f)
            assertEquals(.5f, hsv[2], .02f)
            save("app-custom-course-palette.png")
            compose.onNode(hasText("应用课程配色") and hasAnyAncestor(isDialog())).performClick()
            val customExpected = WallpaperCoursePalette.colors(rows, WallpaperCourseTheme(edited, emptyMap(), true))
            compose.waitUntil(5000) { runBlocking { themes.observeCourseTheme(scheduleId).first().manualColors == customExpected } }
            compose.onNodeWithContentDescription("返回").performClick()
            compose.onNodeWithContentDescription("返回").performClick()
            compose.onNodeWithText("课表").performClick()
            awaitCourse()
            awaitCardColor(android.graphics.Color.parseColor(customExpected.getValue("嵌入式技术及应用")))
            save("app-custom-course-grid.png")
            compose.onNodeWithText("我的").performClick()
            themes.setWallpaperEnabled(false)
            compose.waitForIdle()
            save("app-wallpaper-disabled.png")
        } catch (failure: Throwable) {
            save("app-flow-failure.png")
            runCatching { android.util.Log.e("WallpaperFlow", compose.onRoot(useUnmergedTree = true).printToString()) }
            throw failure
        } finally {
            if (scheduleId != 0L) {
                database.courseDao().deleteAllCoursesBySchedule(scheduleId)
                database.scheduleDao().getScheduleById(scheduleId)?.let { database.scheduleDao().deleteSchedule(it) }
            }
            previousSchedule?.let { database.scheduleDao().switchCurrentSchedule(it.id) }
            val owned = setOf(
                Keys.DISCLAIMER_ACCEPTED_KEY.name,
                Keys.ONBOARDING_COMPLETED_KEY.name,
                "backgrounds_json", "active_background_id", "use_dynamic_theme",
                "compact_mode_enabled", "show_weekend",
            )
            dataStore.edit { prefs ->
                prefs.asMap().keys.filter { it.name in owned }.forEach { prefs.remove(it) }
                before.asMap().filterKeys { it.name in owned }.forEach { (key, value) ->
                    @Suppress("UNCHECKED_CAST")
                    prefs[key as androidx.datastore.preferences.core.Preferences.Key<Any>] = value
                }
            }
            files.forEach { images.delete(it) }
        }
    }

    private fun awaitCourse() = compose.waitUntil(8000) { compose.onAllNodes(hasContentDescription("嵌入式技术及应用", substring = true)).fetchSemanticsNodes().isNotEmpty() }
    private fun cardImage(): Bitmap = compose.onAllNodes(hasContentDescription("嵌入式技术及应用", substring = true)).onFirst().captureToImage().asAndroidBitmap()
    private fun awaitCardColor(expected: Int) = compose.waitUntil(5000) {
        // 验证实际填充色，避免把异步壁纸加载或布局过渡中的整张截图当作目标色。
        val bitmap = cardImage()
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        pixels.asIterable().groupingBy { it }.eachCount().maxByOrNull { it.value }?.key == expected
    }
    private fun save(name: String) {
        compose.waitForIdle()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.filesDir, "wallpaper-review").apply { mkdirs() }
        File(directory, name).outputStream().use { InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
