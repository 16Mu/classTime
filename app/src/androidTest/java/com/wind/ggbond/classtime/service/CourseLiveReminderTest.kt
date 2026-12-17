package com.wind.ggbond.classtime.service

import android.accessibilityservice.AccessibilityService
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.datastore.preferences.core.edit
import androidx.navigation.compose.rememberNavController
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.data.datastore.DataStoreManager
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.Reminder
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.data.repository.CourseRepository
import com.wind.ggbond.classtime.data.repository.ReminderRepository
import com.wind.ggbond.classtime.data.repository.ScheduleRepository
import com.wind.ggbond.classtime.data.repository.SettingsRepositoryImpl
import com.wind.ggbond.classtime.di.DebugReminderAccess
import com.wind.ggbond.classtime.domain.usecase.CourseLiveTimeline
import com.wind.ggbond.classtime.domain.usecase.CourseReminderTimeline.Kind
import com.wind.ggbond.classtime.domain.usecase.ReminderUseCase
import com.wind.ggbond.classtime.ui.screen.reminder.ReminderSettingsScreen
import com.wind.ggbond.classtime.ui.screen.reminder.ReminderSettingsViewModel
import com.wind.ggbond.classtime.ui.theme.CourseScheduleTheme
import com.wind.ggbond.classtime.widget.data.WidgetDatabaseProvider
import dagger.hilt.android.EntryPointAccessors
import java.io.File
import java.io.FileInputStream
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@SdkSuppress(minSdkVersion = 36)
class CourseLiveReminderTest {
    @get:Rule val compose = createComposeRule()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val manager get() = context.getSystemService(NotificationManager::class.java)
    private val db get() = WidgetDatabaseProvider.getDatabase(context)
    private val scheduler get() = EntryPointAccessors.fromApplication(context, DebugReminderAccess::class.java).reminderScheduler()
    private val settings get() = SettingsRepositoryImpl(context)
    private var previousSchedule: Schedule? = null
    private var fixture: Schedule? = null
    private var previousReminder = false
    private var previousHeadsUp = false
    private var previousLive = false

    @Before fun 准备独立验收课表() = runBlocking {
        previousSchedule = db.scheduleDao().getCurrentSchedule()
        previousReminder = settings.isReminderEnabled()
        previousHeadsUp = settings.isHeadsUpNotificationEnabled()
        previousLive = CourseReminderNotifications.prefersLive(context)
        shell("pm grant ${context.packageName} android.permission.POST_NOTIFICATIONS")
        shell("appops set ${context.packageName} POST_PROMOTED_NOTIFICATIONS allow")
        assertTrue("设备必须允许实时通知以验证实际发送", CourseReminderNotifications.canPromote(context))
        settings.setReminderEnabled(true)
        settings.setHeadsUpNotificationEnabled(true)
        CourseReminderNotifications.changeLive(context, false)
        clearCourseNotifications()
    }

    @After fun 还原验收环境() = runBlocking {
        shell("cmd statusbar collapse")
        shell("appops set ${context.packageName} POST_PROMOTED_NOTIFICATIONS allow")
        settings.setReminderEnabled(false)
        scheduler.cancelAllReminders()
        fixture?.let { db.scheduleDao().deleteSchedule(it) }
        previousSchedule?.let { db.scheduleDao().switchCurrentSchedule(it.id) }
        CourseReminderNotifications.changeLive(context, previousLive)
        settings.setHeadsUpNotificationEnabled(previousHeadsUp)
        settings.setReminderEnabled(previousReminder)
        clearCourseNotifications()
        scheduler.rescheduleAllReminders()
    }

    @Test fun 实时模式替换普通通知且更新时只保留课程地点和倒计时() {
        val now = System.currentTimeMillis()
        val course = Course(id = 999_901, courseName = "高等数学", classroom = "教学楼 A101", dayOfWeek = 1,
            startSection = 1, sectionCount = 2, weeks = listOf(1))
        val row = Reminder(courseId = course.id, weekNumber = 1, dayOfWeek = 1, triggerTime = now, workRequestId = "test")
        CourseReminderNotifications.post(context, course, row, Kind.START, true)
        await("普通提醒先正常发送") { courseNotifications().size == 1 }
        CourseReminderNotifications.changeLive(context, true)
        val entry = CourseLiveTimeline.Entry(course, now + 120_000, now + 600_000)
        CourseReminderNotifications.refreshLive(context, entry, now)
        await("普通通知被单条实时通知替换") { courseNotifications().singleOrNull()?.tag == "course:live" }
        await("系统实际提升为实时通知") {
            (courseNotifications().singleOrNull()?.notification?.flags?.and(Notification.FLAG_PROMOTED_ONGOING) ?: 0) != 0
        }
        var notification = courseNotifications().single().notification
        assertEquals(course.courseName, notification.extras.getString(Notification.EXTRA_TITLE))
        assertTrue(notification.extras.getString(Notification.EXTRA_TEXT)!!.contains(course.classroom))
        assertTrue(notification.hasPromotableCharacteristics())
        assertTrue(notification.extras.getBoolean("android.requestPromotedOngoing"))
        assertTrue(notification.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertEquals(entry.start, notification.`when`)
        assertNull("没有额外大图标", notification.getLargeIcon())
        assertNull("使用标准系统通知布局", notification.contentView)
        CourseReminderNotifications.post(context, course, row, Kind.NEXT, true)
        CourseReminderNotifications.post(context, course, row, Kind.END, true)
        assertEquals(1, courseNotifications().size)
        CourseReminderNotifications.refreshLive(context, entry, entry.start)
        await("更新后倒计时指向下课时间") { courseNotifications().singleOrNull()?.notification?.`when` == entry.end }
        notification = courseNotifications().single().notification
        assertTrue(notification.extras.getString(Notification.EXTRA_TEXT)!!.contains("上课中"))
        assertEquals(1, courseNotifications().size)
        CourseReminderNotifications.dismissLive(context, entry.key)
        CourseReminderNotifications.refreshLive(context, entry, entry.start + 1)
        await("划掉后不重新弹出") { courseNotifications().isEmpty() }
        CourseReminderNotifications.changeLive(context, false)
        CourseReminderNotifications.post(context, course, row, Kind.START, true)
        await("切回普通模式仍可发送") { courseNotifications().singleOrNull()?.notification?.channelId == "course_reminder" }
    }

    @Test fun 真实闹钟跨上课和下课边界自动更新同一条通知() = runBlocking {
        val now = LocalDateTime.now().withNano(0)
        val start = now.plusSeconds(12)
        val end = now.plusSeconds(30)
        seedCourse(start, end)
        CourseReminderNotifications.changeLive(context, true)
        scheduler.rescheduleAllReminders()
        await("开启后立即显示课前提醒") { courseNotifications().singleOrNull()?.notification?.extras?.getString(Notification.EXTRA_TEXT)?.contains("距上课") == true }
        val originalKey = courseNotifications().single().key
        assertEquals(start.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
            context.getSharedPreferences("reminder_timeline", Context.MODE_PRIVATE).getLong("due", 0))
        await("广播接收器在上课边界切换状态", 22_000) {
            courseNotifications().singleOrNull()?.notification?.extras?.getString(Notification.EXTRA_TEXT)?.contains("上课中") == true
        }
        assertEquals(originalKey, courseNotifications().single().key)
        await("下课后自动移除", 25_000) { courseNotifications().isEmpty() }
    }

    @Test fun 点击实时开关立即生效且与普通横幅双向互斥() = runBlocking {
        val now = LocalDateTime.now()
        seedCourse(now.minusMinutes(1), now.plusMinutes(40))
        val viewModel = showSettings()
        compose.onNodeWithContentDescription("实时通知").performClick()
        compose.waitUntil(10_000) { viewModel.liveEnabled.value && !viewModel.headsUpNotificationEnabled.value }
        await("开启时立即显示正在上的课程") { courseNotifications().singleOrNull()?.tag == "course:live" }
        screenshot("settings-live-light.png")
        compose.onNodeWithContentDescription("普通横幅通知").performClick()
        compose.waitUntil(10_000) { !viewModel.liveEnabled.value && viewModel.headsUpNotificationEnabled.value }
        await("切回普通横幅立即移除实时通知") { courseNotifications().none { it.tag == "course:live" } }
        compose.onNodeWithContentDescription("实时通知").performClick()
        await("重新开启实时通知立即恢复") { courseNotifications().singleOrNull()?.tag == "course:live" }
        compose.onNodeWithContentDescription("课程提醒总开关").performClick()
        await("关闭总开关立即移除实时通知") { !viewModel.reminderEnabled.value && courseNotifications().isEmpty() }
        compose.onNodeWithContentDescription("课程提醒总开关").performClick()
        try {
            await("重新开启总开关恢复当前课程") { viewModel.reminderEnabled.value && courseNotifications().singleOrNull()?.tag == "course:live" }
        } catch (error: AssertionError) {
            screenshot("master-switch-failure.png")
            val courses = db.courseDao().getAllCoursesBySchedule(fixture!!.id).first()
            throw AssertionError("${error.message}；界面总开关=${viewModel.reminderEnabled.value}，设置总开关=${settings.isReminderEnabled()}，" +
                "实时模式=${CourseReminderNotifications.usesLive(context)}，课次=${courses.map { Triple(it.id, it.reminderEnabled, it.reminderMinutes) }}，" +
                "提醒数=${db.reminderDao().getAllReminders().size}，通知数=${courseNotifications().size}", error)
        }
    }

    @Test fun 通知栏实际显示课程名称地点和剩余时间() = runBlocking {
        val now = LocalDateTime.now()
        seedCourse(now.minusMinutes(1), now.plusMinutes(40))
        CourseReminderNotifications.changeLive(context, true)
        scheduler.rescheduleAllReminders()
        await("当前课程实时通知已发送") { courseNotifications().singleOrNull()?.tag == "course:live" }
        compose.waitForIdle()
        val automation = instrumentation.uiAutomation
        try {
            assertTrue("系统必须成功展开通知栏", automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS))
            await("截图前确认系统通知栏展示课程和地点") {
                val root = automation.rootInActiveWindow
                root?.packageName == "com.android.systemui" &&
                    root.findAccessibilityNodeInfosByText("高等数学").isNotEmpty() &&
                    root.findAccessibilityNodeInfosByText("教学楼 A101").isNotEmpty()
            }
            // 通知栏属于 SystemUI；此时不等待 Compose，防止测试框架切回应用窗口。
            saveScreenshot("course-live-notification.png")
        } finally {
            automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        }
    }

    @Test fun 缺少专项权限时展示设置入口且授权返回后恢复通知() = runBlocking {
        val now = LocalDateTime.now()
        seedCourse(now.minusMinutes(1), now.plusMinutes(40))
        shell("appops set ${context.packageName} POST_PROMOTED_NOTIFICATIONS ignore")
        assertFalse(CourseReminderNotifications.canPromote(context))
        val viewModel = showSettings()
        compose.onNodeWithContentDescription("实时通知").performClick()
        compose.waitUntil(10_000) { viewModel.showLivePermissionDialog.value }
        compose.onNodeWithText("设置实时通知权限").assertExists()
        compose.onNodeWithText("设置权限").assertExists()
        screenshot("permission-required.png")
        compose.onNodeWithText("稍后").performClick()
        assertTrue("缺少权限时不能改发普通横幅", courseNotifications().isEmpty())
        assertEquals(context.packageName, CourseReminderNotifications.promotionSettings(context)
            .getStringExtra(android.provider.Settings.EXTRA_APP_PACKAGE))
        shell("appops set ${context.packageName} POST_PROMOTED_NOTIFICATIONS allow")
        compose.runOnIdle { viewModel.onResume() }
        await("从系统设置返回后立即刷新") { courseNotifications().singleOrNull()?.tag == "course:live" }
    }

    @Test fun 深色大字体下可操作实时开关并查看专项权限() = runBlocking {
        val now = LocalDateTime.now()
        seedCourse(now.minusMinutes(1), now.plusMinutes(40))
        showSettings(darkTheme = true, fontScale = 1.5f)
        compose.onNodeWithContentDescription("实时通知").performClick()
        await("大字体界面开启后立即发送") { courseNotifications().singleOrNull()?.tag == "course:live" }
        screenshot("settings-live-dark-large.png")
        compose.onNodeWithText("实时通知横幅权限").performScrollTo().assertIsDisplayed()
        screenshot("permissions-dark-large.png")
    }

    @Test fun 清理已触发提醒保留当前实时通知且单次暂停删除立即生效() = runBlocking {
        val now = LocalDateTime.now()
        seedCourse(now.minusMinutes(1), now.plusMinutes(40))
        CourseReminderNotifications.changeLive(context, true)
        scheduler.rescheduleAllReminders()
        await("当前课程显示") { courseNotifications().singleOrNull()?.tag == "course:live" }
        scheduler.cleanExpiredReminders()
        assertEquals("清理不能删除尚未下课课次的控制记录", 1, courseNotifications().size)
        val start = db.reminderDao().getAllReminders().single { Kind.START == com.wind.ggbond.classtime.domain.usecase.CourseReminderTimeline.kind(it) }
        scheduler.toggleSingleReminder(start, false)
        await("单次暂停立即移除通知") { courseNotifications().isEmpty() }
        scheduler.cleanExpiredReminders()
        scheduler.rescheduleAllReminders()
        assertTrue("清理和重排后保持单次暂停", courseNotifications().isEmpty())
        val paused = db.reminderDao().getAllReminders().single { Kind.START == com.wind.ggbond.classtime.domain.usecase.CourseReminderTimeline.kind(it) }
        scheduler.toggleSingleReminder(paused, true)
        await("重新开启单次提醒恢复通知") { courseNotifications().singleOrNull()?.tag == "course:live" }
        scheduler.deleteSingleReminder(paused)
        await("单次删除立即移除通知") { courseNotifications().isEmpty() }
    }

    private suspend fun seedCourse(start: LocalDateTime, end: LocalDateTime) {
        val monday = start.toLocalDate().minusDays(start.dayOfWeek.value - 1L)
        val schedule = Schedule(name = "实时通知验收", startDate = monday, endDate = monday.plusWeeks(2), totalWeeks = 2)
        val id = db.scheduleDao().insertSchedule(schedule)
        fixture = schedule.copy(id = id)
        db.courseDao().insertCourses(listOf(Course(scheduleId = id, courseName = "高等数学", classroom = "教学楼 A101",
            dayOfWeek = start.dayOfWeek.value, startSection = 1, sectionCount = 2, weeks = listOf(1), reminderEnabled = true,
            reminderMinutes = 10, customStartTime = start.toLocalTime(), customEndTime = end.toLocalTime())))
        db.scheduleDao().switchCurrentSchedule(id)
    }

    private fun showSettings(darkTheme: Boolean = false, fontScale: Float = 1f): ReminderSettingsViewModel {
        lateinit var viewModel: ReminderSettingsViewModel
        compose.runOnIdle {
            viewModel = ReminderSettingsViewModel(context, CourseRepository(context, db.courseDao()),
                ScheduleRepository(db.scheduleDao()), scheduler, ReminderUseCase(ReminderRepository(db.reminderDao())))
        }
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
                CourseScheduleTheme(darkTheme = darkTheme) { ReminderSettingsScreen(rememberNavController(), viewModel) }
            }
        }
        compose.waitUntil(10_000) { viewModel.reminderEnabled.value }
        compose.waitForIdle()
        return viewModel
    }

    private fun courseNotifications() = manager.activeNotifications.filter { it.tag?.startsWith("course:") == true }
    private fun clearCourseNotifications() { courseNotifications().forEach { manager.cancel(it.tag, it.id) } }
    private fun await(message: String, timeout: Long = 5_000, predicate: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + timeout
        while (!predicate() && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(100)
        assertTrue(message, predicate())
    }
    private fun shell(command: String): String = instrumentation.uiAutomation.executeShellCommand(command).use {
        FileInputStream(it.fileDescriptor).bufferedReader().readText()
    }
    private fun screenshot(name: String) {
        compose.waitForIdle()
        saveScreenshot(name)
    }
    private fun saveScreenshot(name: String) {
        val file = File(context.filesDir, "live-reminder-review/$name").apply { parentFile!!.mkdirs() }
        file.outputStream().use { instrumentation.uiAutomation.takeScreenshot()!!.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
