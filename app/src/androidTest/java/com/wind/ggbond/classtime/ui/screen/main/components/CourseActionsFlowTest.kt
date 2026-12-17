package com.wind.ggbond.classtime.ui.screen.main.components

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.MainActivity
import com.wind.ggbond.classtime.BuildConfig
import com.wind.ggbond.classtime.data.datastore.DataStoreManager
import com.wind.ggbond.classtime.data.datastore.DataStoreManager.SettingsKeys as Keys
import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.data.repository.CourseCardStyleRepository
import com.wind.ggbond.classtime.data.model.CourseCardWidth
import androidx.compose.ui.geometry.Offset
import com.wind.ggbond.classtime.ui.theme.ThemeMode
import com.wind.ggbond.classtime.widget.data.WidgetDatabaseProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

class CourseActionsFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private var displayedWeek = 1

    @Test fun 长按菜单复制跨周粘贴及显式调课完整流程() = runBlocking<Unit> {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = DataStoreManager.getSettingsDataStore(context)
        val timeStore = DataStoreManager.getClassTimeDataStore(context)
        val before = store.data.first()
        val modeKey = intPreferencesKey("timetable_view_mode")
        val previousMode = timeStore.data.first()[modeKey]
        val database = WidgetDatabaseProvider.getDatabase(context)
        val previousSchedule = database.scheduleDao().getCurrentSchedule()
        val config = "course-actions-review"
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
                it[Keys.LAST_READ_ANNOUNCEMENT_VERSION_KEY] = BuildConfig.VERSION_NAME
            }
            timeStore.edit { it[modeKey] = 0 }
            val monday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            id = database.scheduleDao().insertSchedule(Schedule(name = "长按交互检查", startDate = monday,
                endDate = monday.plusWeeks(20), classTimeConfigName = config))
            database.classTimeDao().insertClassTimes((1..12).map { ClassTime(sectionNumber = it,
                startTime = LocalTime.of(8, 0).plusMinutes((it - 1) * 50L),
                endTime = LocalTime.of(8, 40).plusMinutes((it - 1) * 50L), configName = config) })
            val original = Course(courseName = "长按交互课程", teacher = "测试教师", classroom = "A301",
                dayOfWeek = 1, startSection = 1, sectionCount = 2, weeks = listOf(1), scheduleId = id,
                color = "#DDB5EA", reminderEnabled = false)
            database.courseDao().insertCourse(original)
            database.scheduleDao().switchCurrentSchedule(id)
            compose.runOnUiThread {
                androidx.lifecycle.ViewModelProvider(compose.activity)[com.wind.ggbond.classtime.ui.viewmodel.MainViewModel::class.java].markOnboardingComplete()
            }
            compose.activityRule.scenario.recreate()
            awaitCourse()
            courseNode().performTouchInput { down(center); advanceEventTime(650); moveTo(center) }
            compose.onNodeWithText("继续按住以拖动").assertIsDisplayed()
            save("app-holding-actions.png")
            courseNode().performTouchInput { up() }
            compose.onNodeWithText("复制").assertIsDisplayed()
            compose.onNodeWithText("临时调课").assertDoesNotExist()
            compose.onNodeWithText("复制").performClick()
            compose.onNodeWithContentDescription("周三，第5节，空闲", substring = true).performTouchInput {
                down(center); advanceEventTime(650); up()
            }
            compose.onNodeWithText("粘贴").assertIsDisplayed()
            save("app-paste-actions.png")
            compose.onNodeWithText("粘贴").performClick()
            compose.waitUntil(10000) {
                runBlocking { database.courseDao().getAllCoursesBySchedule(id).first().size == 2 }
            }
            val pasted = database.courseDao().getAllCoursesBySchedule(id).first().single { it.dayOfWeek == 3 }
            assertEquals(listOf(1), pasted.weeks)
            assertEquals(5, pasted.startSection)
            assertEquals(2, pasted.sectionCount)
            assertEquals(original.teacher, pasted.teacher)
            assertEquals(original.classroom, pasted.classroom)
            compose.waitUntil(10000) { compose.onAllNodes(courseMatcher()).fetchSemanticsNodes().size == 2 }
            save("app-pasted-course.png")

            compose.onAllNodes(isRoot()).onFirst().performTouchInput { swipeLeft() }
            compose.onNodeWithText("第 2 周").assertIsDisplayed()
            displayedWeek = 2
            compose.onNode(hasContentDescription("周五，第3节，空闲", substring = true) and
                hasAnyAncestor(hasTestTag("timetable-week-2"))).performTouchInput {
                down(center); advanceEventTime(650); up()
            }
            compose.onNodeWithText("粘贴").performClick()
            compose.waitUntil(10000) {
                runBlocking { database.courseDao().getAllCoursesBySchedule(id).first().size == 3 }
            }
            val crossWeek = database.courseDao().getAllCoursesBySchedule(id).first().single { it.dayOfWeek == 5 }
            assertEquals(listOf(2), crossWeek.weeks)
            assertEquals(3, crossWeek.startSection)
            awaitCourse()
            courseNode().performTouchInput { down(center); advanceEventTime(1500); up() }
            compose.onNodeWithText("临时调课").assertDoesNotExist()
            assertTrue(database.courseAdjustmentDao().getAdjustmentsByScheduleSync(id).isEmpty())
            courseNode().performTouchInput { down(center); advanceEventTime(650); up() }
            compose.onNodeWithText("调课").performClick()
            compose.waitUntil(10000) { compose.onAllNodesWithText("临时调课").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("临时调课").assertIsDisplayed()
            compose.onNodeWithText("取消").performClick()

            // 使用真实主界面的控制点，验证松手写入调课、宽度持久化和直接删除。
            courseNode().performTouchInput { down(center); advanceEventTime(650); up() }
            compose.onNodeWithText("删除").assertIsDisplayed()
            save("app-resize-handles-light.png")
            val bottom = compose.onNodeWithTag("course-resize-BottomRight").fetchSemanticsNode().boundsInRoot.center
            val lastSection = compose.onNode(hasContentDescription("周五，第7节，空闲", substring = true) and
                hasAnyAncestor(hasTestTag("timetable-week-2"))).fetchSemanticsNode().boundsInRoot
            compose.onAllNodes(isRoot()).onFirst().performTouchInput {
                down(bottom); moveTo(Offset(bottom.x, lastSection.bottom), 250)
            }
            compose.onNodeWithText("第3–7节").assertExists()
            save("app-resizing-light.png")
            compose.onAllNodes(isRoot()).onFirst().performTouchInput { up() }
            compose.waitUntil(10000) {
                runBlocking { database.courseAdjustmentDao().getAdjustmentsByScheduleSync(id).any {
                    it.originalCourseId == crossWeek.id && it.newStartSection == 3 && it.newSectionCount == 5
                } }
            }
            compose.waitUntil(10000) { compose.onAllNodesWithTag("course-resize-BottomRight").fetchSemanticsNodes().isEmpty() }
            awaitCourse()
            courseNode().performTouchInput { down(center); advanceEventTime(650); up() }
            val topLeft = compose.onNodeWithTag("course-resize-TopLeft").fetchSemanticsNode().boundsInRoot.center
            val topRight = compose.onNodeWithTag("course-resize-TopRight").fetchSemanticsNode().boundsInRoot.center
            compose.onAllNodes(isRoot()).onFirst().performTouchInput {
                down(topLeft); moveTo(topLeft + Offset((topRight.x - topLeft.x) * .2f, 0f), 250); up()
            }
            val styles = CourseCardStyleRepository(context)
            compose.waitUntil(10000) { runBlocking { styles.widths.first()[crossWeek.id] != null } }
            assertEquals(.8f, styles.widths.first().getValue(crossWeek.id).fraction, .04f)
            store.edit { it[Keys.MANUAL_DARK_THEME_KEY] = true }
            compose.activityRule.scenario.recreate()
            compose.waitUntil(10000) {
                compose.onAllNodesWithText("第 1 周").fetchSemanticsNodes().isNotEmpty() ||
                    compose.onAllNodesWithText("第 2 周").fetchSemanticsNodes().isNotEmpty()
            }
            if (compose.onAllNodesWithText("第 1 周").fetchSemanticsNodes().isNotEmpty()) {
                compose.onAllNodes(isRoot()).onFirst().performTouchInput { swipeLeft() }
            }
            displayedWeek = 2
            awaitCourse()
            courseNode().performTouchInput { down(center); advanceEventTime(650); up() }
            save("app-resize-handles-dark.png")
            assertEquals(.8f, styles.widths.first().getValue(crossWeek.id).fraction, .04f)
            compose.onNodeWithText("删除").performClick()
            compose.onNodeWithText("删除「长按交互课程」的全部周次安排及关联提醒？此操作无法撤销。").assertIsDisplayed()
            save("app-delete-confirm.png", captureWindows = true)
            compose.onNodeWithText("取消").performClick()
            assertNotNull(database.courseDao().getCourseById(crossWeek.id))
            courseNode().performTouchInput { down(center); advanceEventTime(650); up() }
            compose.onNodeWithText("删除").performClick()
            compose.onNodeWithText("删除").performClick()
            compose.waitUntil(10000) { runBlocking { database.courseDao().getCourseById(crossWeek.id) == null } }
            assertTrue(database.courseAdjustmentDao().getAdjustmentsByScheduleSync(id).none { it.originalCourseId == crossWeek.id })
            assertNotNull(database.courseDao().getCourseById(pasted.id))
        } catch (error: Throwable) {
            runCatching { save("app-actions-failure.png") }
            throw error
        } finally {
            if (id != 0L) {
                val styles = CourseCardStyleRepository(context)
                database.courseDao().getAllCoursesBySchedule(id).first().forEach { styles.saveWidth(it.id, CourseCardWidth.Full) }
                database.scheduleDao().getScheduleById(id)?.let { database.scheduleDao().deleteSchedule(it) }
            }
            database.classTimeDao().deleteAllByConfig(config)
            previousSchedule?.let { database.scheduleDao().switchCurrentSchedule(it.id) }
            val owned = setOf(Keys.DISCLAIMER_ACCEPTED_KEY.name, Keys.ONBOARDING_COMPLETED_KEY.name,
                Keys.THEME_MODE_KEY.name, Keys.MANUAL_DARK_THEME_KEY.name, Keys.USE_DYNAMIC_THEME_KEY.name,
                Keys.COMPACT_MODE_ENABLED_KEY.name, Keys.SHOW_WEEKEND_KEY.name, Keys.LAST_READ_ANNOUNCEMENT_VERSION_KEY.name)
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

    private fun courseMatcher() = hasContentDescription("长按交互课程", substring = true) and
        hasAnyAncestor(hasTestTag("timetable-week-$displayedWeek"))
    private fun courseNode() = compose.onNode(courseMatcher())
    private fun awaitCourse() = compose.waitUntil(10000) {
        compose.onAllNodes(courseMatcher()).fetchSemanticsNodes().isNotEmpty()
    }
    private fun save(name: String, captureWindows: Boolean = false) {
        compose.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val directory = File(instrumentation.targetContext.filesDir, "drag-review").apply { mkdirs() }
        // Dialog 使用独立窗口，截取完整窗口画面；拖动预览继续直接捕获 Compose 当前帧。
        val bitmap = if (captureWindows) {
            instrumentation.waitForIdleSync()
            checkNotNull(instrumentation.uiAutomation.takeScreenshot()) { "无法截取确认框画面" }
        } else {
            compose.onAllNodes(isRoot()).onLast().captureToImage().asAndroidBitmap()
        }
        File(directory, name).outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) { "无法保存截图：$name" }
        }
    }
}
